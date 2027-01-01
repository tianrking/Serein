//go:build linux && with_gvisor

package main

import (
	"testing"

	"github.com/sagernet/sing-tun"
	"golang.org/x/sys/unix"
)

func TestRawFdGVisorTunFallbackOnPipeFD(t *testing.T) {
	var pipeFDs [2]int
	if err := unix.Pipe(pipeFDs[:]); err != nil {
		t.Fatalf("unix.Pipe failed: %v", err)
	}
	defer unix.Close(pipeFDs[1])

	rawTun, err := newRawFdGVisorTun(pipeFDs[0], 1500)
	if err != nil {
		t.Fatalf("newRawFdGVisorTun failed: %v", err)
	}
	defer rawTun.Close()

	// Verify interface satisfaction for sing-tun gVisor stack.
	if _, ok := rawTun.(tun.GVisorTun); !ok {
		t.Fatalf("rawFdGVisorTun must implement tun.GVisorTun")
	}

	name, err := rawTun.Name()
	if err != nil || name != "tun0" {
		t.Fatalf("expected name tun0, got %q err=%v", name, err)
	}
	if err := rawTun.Start(); err != nil {
		t.Fatalf("Start failed: %v", err)
	}
	if err := rawTun.UpdateRouteOptions(tun.Options{}); err != nil {
		t.Fatalf("UpdateRouteOptions failed: %v", err)
	}

	// Verify Read operates directly on the raw FD without os.NewFile netpoller conflicts.
	if _, err := unix.Write(pipeFDs[1], []byte("hi")); err != nil {
		t.Fatalf("pipe write failed: %v", err)
	}
	buf := make([]byte, 4)
	n, err := rawTun.Read(buf)
	if err != nil || n != 2 || string(buf[:n]) != "hi" {
		t.Fatalf("expected 'hi', got n=%d data=%q err=%v", n, string(buf[:n]), err)
	}

	// Close is idempotent.
	if err := rawTun.Close(); err != nil {
		t.Fatalf("Close failed: %v", err)
	}
}
