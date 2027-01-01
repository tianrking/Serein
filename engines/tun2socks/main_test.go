package main

import (
	"net"
	"net/netip"
	"os"
	"path/filepath"
	"testing"
	"time"

	M "github.com/sagernet/sing/common/metadata"
	"golang.org/x/sys/unix"
)

func TestReceiveTunFDViaSCMRights(t *testing.T) {
	sockPath := filepath.Join(t.TempDir(), "tun.sock")

	type recvResult struct {
		fd   int
		conn *net.UnixConn
		err  error
	}
	resCh := make(chan recvResult, 1)
	go func() {
		fd, conn, err := receiveTunFD(sockPath)
		resCh <- recvResult{fd: fd, conn: conn, err: err}
	}()

	// Wait briefly for listener socket creation.
	deadline := time.Now().Add(2 * time.Second)
	for time.Now().Before(deadline) {
		if _, err := os.Stat(sockPath); err == nil {
			break
		}
		time.Sleep(15 * time.Millisecond)
	}

	// Create a local pipe to simulate an Android TUN file descriptor.
	var pipeFDs [2]int
	if err := unix.Pipe(pipeFDs[:]); err != nil {
		t.Fatalf("unix.Pipe failed: %v", err)
	}
	defer unix.Close(pipeFDs[0])
	defer unix.Close(pipeFDs[1])

	client, err := net.DialUnix("unix", nil, &net.UnixAddr{Name: sockPath, Net: "unix"})
	if err != nil {
		t.Fatalf("DialUnix failed: %v", err)
	}
	defer client.Close()

	rawConn, err := client.SyscallConn()
	if err != nil {
		t.Fatalf("SyscallConn failed: %v", err)
	}
	rights := unix.UnixRights(pipeFDs[0])
	var sendErr error
	if err := rawConn.Write(func(fd uintptr) bool {
		sendErr = unix.Sendmsg(int(fd), []byte{1}, rights, nil, 0)
		return true
	}); err != nil {
		t.Fatalf("rawConn.Write failed: %v", err)
	}
	if sendErr != nil {
		t.Fatalf("unix.Sendmsg failed: %v", sendErr)
	}

	res := <-resCh
	if res.err != nil {
		t.Fatalf("receiveTunFD failed: %v", res.err)
	}
	defer res.conn.Close()
	defer unix.Close(res.fd)

	// Confirm the transferred FD reads the exact bytes written to the pipe's write end.
	if _, err := unix.Write(pipeFDs[1], []byte("ok")); err != nil {
		t.Fatalf("pipe write failed: %v", err)
	}
	buf := make([]byte, 2)
	n, err := unix.Read(res.fd, buf)
	if err != nil || n != 2 || string(buf) != "ok" {
		t.Fatalf("expected 'ok' from received fd, got n=%d data=%q err=%v", n, string(buf[:n]), err)
	}

	// Confirm ACK channel works.
	if _, err := res.conn.Write([]byte{'K'}); err != nil {
		t.Fatalf("ACK write failed: %v", err)
	}
	ack := make([]byte, 1)
	if _, err := client.Read(ack); err != nil || ack[0] != 'K' {
		t.Fatalf("expected ACK 'K', got %q err=%v", ack, err)
	}
}

func TestFlowRegistryLifecycle(t *testing.T) {
	reg := newFlowRegistry()
	src := M.SocksaddrFrom(netip.MustParseAddr("172.19.0.1"), 54321)
	dst := M.SocksaddrFrom(netip.MustParseAddr("142.250.1.1"), 443)

	reg.register(41000, 6, src, dst)
	snap1 := reg.snapshot(1000)
	meta, ok := snap1["41000"]
	if !ok {
		t.Fatalf("expected loopback port 41000 in snapshot")
	}
	if meta.Proto != 6 || meta.SrcPort != 54321 || meta.DstPort != 443 || meta.DstAddr != "142.250.1.1" {
		t.Fatalf("unexpected meta: %+v", meta)
	}

	// Closing keeps entry during the 15s grace period.
	reg.markClosed(41000, 2000)
	snap2 := reg.snapshot(10000)
	if _, ok := snap2["41000"]; !ok {
		t.Fatalf("expected closed entry to remain during grace period")
	}

	// After 15s grace period, entry is pruned.
	snap3 := reg.snapshot(18000)
	if _, ok := snap3["41000"]; ok {
		t.Fatalf("expected closed entry to be pruned after grace period")
	}
}
