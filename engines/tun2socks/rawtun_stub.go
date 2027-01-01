//go:build !linux || !with_gvisor

package main

import (
	"fmt"

	"github.com/sagernet/sing-tun"
)

func newRawFdGVisorTun(fd int, mtu uint32) (tun.Tun, error) {
	return nil, fmt.Errorf("rawFdGVisorTun requires linux with_gvisor build")
}
