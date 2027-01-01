//go:build linux && with_gvisor

package main

import (
	"fmt"
	"sync"

	"github.com/sagernet/gvisor/pkg/rawfile"
	"github.com/sagernet/gvisor/pkg/tcpip/link/fdbased"
	"github.com/sagernet/gvisor/pkg/tcpip/stack"
	"github.com/sagernet/sing-tun"
	"golang.org/x/sys/unix"
)

// rawFdGVisorTun wraps an Android VpnService TUN FD without issuing any TUNGETIFF/TUNSETOFFLOAD
// ioctls, which SELinux frequently denies for untrusted_app on Android 14/15.
type rawFdGVisorTun struct {
	fd        int
	mtu       uint32
	closeOnce sync.Once
	closeErr  error
}

var _ tun.GVisorTun = (*rawFdGVisorTun)(nil)

func newRawFdGVisorTun(fd int, mtu uint32) (tun.Tun, error) {
	if err := unix.SetNonblock(fd, true); err != nil {
		return nil, fmt.Errorf("set nonblock on fd %d: %w", fd, err)
	}
	return &rawFdGVisorTun{
		fd:  fd,
		mtu: mtu,
	}, nil
}

func (t *rawFdGVisorTun) Read(p []byte) (int, error) {
	return unix.Read(t.fd, p)
}

func (t *rawFdGVisorTun) Write(p []byte) (int, error) {
	return unix.Write(t.fd, p)
}

func (t *rawFdGVisorTun) Name() (string, error) {
	return "tun0", nil
}

func (t *rawFdGVisorTun) Start() error {
	return nil
}

func (t *rawFdGVisorTun) Close() error {
	t.closeOnce.Do(func() {
		t.closeErr = unix.Close(t.fd)
	})
	return t.closeErr
}

func (t *rawFdGVisorTun) UpdateRouteOptions(tunOptions tun.Options) error {
	return nil
}

func (t *rawFdGVisorTun) WritePacket(pkt *stack.PacketBuffer) (int, error) {
	var iovecsBuf [8]unix.Iovec
	iovecs := iovecsBuf[:0]
	var dataLen int
	for _, packetSlice := range pkt.AsSlices() {
		if len(packetSlice) == 0 {
			continue
		}
		dataLen += len(packetSlice)
		iovec := unix.Iovec{Base: &packetSlice[0]}
		iovec.SetLen(len(packetSlice))
		iovecs = append(iovecs, iovec)
	}
	if len(iovecs) == 0 {
		return 0, nil
	}
	errno := rawfile.NonBlockingWriteIovec(t.fd, iovecs)
	if errno == 0 {
		return dataLen, nil
	}
	return 0, errno
}

func (t *rawFdGVisorTun) NewEndpoint() (stack.LinkEndpoint, stack.NICOptions, error) {
	ep, err := fdbased.New(&fdbased.Options{
		FDs:                  []int{t.fd},
		MTU:                  t.mtu,
		ProcessorsPerChannel: 1,
		RXChecksumOffload:    true,
		TXChecksumOffload:    false,
	})
	if err != nil {
		return nil, stack.NICOptions{}, err
	}
	return ep, stack.NICOptions{}, nil
}
