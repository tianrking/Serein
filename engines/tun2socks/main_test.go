package main

import (
	"net"
	"os"
	"path/filepath"
	"testing"
	"time"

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
