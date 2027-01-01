package main

import (
	"context"
	"flag"
	"fmt"
	"log"
	"net"
	"net/netip"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/sagernet/sing-tun"
	"github.com/sagernet/sing/common/bufio"
	"github.com/sagernet/sing/common/logger"
	M "github.com/sagernet/sing/common/metadata"
	N "github.com/sagernet/sing/common/network"
	"github.com/sagernet/sing/protocol/socks"
	"golang.org/x/sys/unix"
)

const appVersion = "serein-tun2socks/0.1.0 (sing-tun + gVisor)"

func main() {
	showVersion := flag.Bool("version", false, "Print version and exit")
	sockPath := flag.String("sock", "", "Unix domain socket path for SCM_RIGHTS tunFd handoff")
	proxyAddr := flag.String("proxy", "127.0.0.1:10808", "Upstream SOCKS5 proxy address")
	mtu := flag.Uint("mtu", 1500, "TUN MTU")
	ipv4CIDR := flag.String("ipv4", "172.19.0.1/30", "TUN IPv4 CIDR")
	ipv6CIDR := flag.String("ipv6", "", "Optional TUN IPv6 CIDR")
	flag.Parse()

	if *showVersion {
		fmt.Println(appVersion)
		return
	}

	if *sockPath == "" {
		log.Fatalf("missing required --sock argument")
	}

	tunFD, ctrlConn, err := receiveTunFD(*sockPath)
	if err != nil {
		log.Fatalf("receive tunFd failed: %v", err)
	}
	defer func() {
		if ctrlConn != nil {
			_ = ctrlConn.Close()
		}
	}()

	failAndExit := func(format string, args ...any) {
		msg := fmt.Sprintf(format, args...)
		_, _ = ctrlConn.Write(append([]byte{'E'}, []byte(msg)...))
		_ = ctrlConn.Close()
		_ = unix.Close(tunFD)
		log.Fatalf("%s", msg)
	}

	v4Prefix, err := netip.ParsePrefix(*ipv4CIDR)
	if err != nil {
		failAndExit("invalid --ipv4 CIDR %q: %v", *ipv4CIDR, err)
	}

	var v6Prefixes []netip.Prefix
	if *ipv6CIDR != "" {
		v6Prefix, parseErr := netip.ParsePrefix(*ipv6CIDR)
		if parseErr != nil {
			failAndExit("invalid --ipv6 CIDR %q: %v", *ipv6CIDR, parseErr)
		}
		v6Prefixes = []netip.Prefix{v6Prefix}
	}

	ctx, cancel := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer cancel()

	tunOpts := tun.Options{
		FileDescriptor: tunFD,
		AutoRoute:      false,
		DNSMode:        tun.DNSModeDisabled,
		MTU:            uint32(*mtu),
		Inet4Address:   []netip.Prefix{v4Prefix},
		Inet6Address:   v6Prefixes,
		Logger:         logger.NOP(),
	}

	nativeTun, err := tun.New(tunOpts)
	if err != nil {
		log.Printf("tun.New failed (falling back to zero-ioctl rawFdGVisorTun): %v", err)
		nativeTun, err = newRawFdGVisorTun(tunFD, uint32(*mtu))
		if err != nil {
			failAndExit("rawFdGVisorTun init failed: %v", err)
		}
	}
	defer func() {
		_ = nativeTun.Close()
	}()

	handler := &socksTunHandler{
		socksClient: socks.NewClient(N.SystemDialer, M.ParseSocksaddr(*proxyAddr), socks.Version5, "", ""),
	}

	stack, err := tun.NewStack("gvisor", tun.StackOptions{
		Context:    ctx,
		Tun:        nativeTun,
		TunOptions: tunOpts,
		UDPTimeout: 5 * time.Minute,
		Handler:    handler,
		Logger:     logger.NOP(),
	})
	if err != nil {
		failAndExit("tun.NewStack(gvisor) failed: %v", err)
	}
	if err := stack.Start(); err != nil {
		_ = stack.Close()
		failAndExit("gVisor stack.Start failed: %v", err)
	}
	defer func() {
		_ = stack.Close()
	}()

	// Signal readiness to Android SereinVpnService after stack is live.
	_, _ = ctrlConn.Write([]byte{'K'})
	_ = ctrlConn.Close()
	ctrlConn = nil

	log.Printf("serein-tun2socks active: proxy=%s mtu=%d ipv4=%s ipv6=%s", *proxyAddr, *mtu, *ipv4CIDR, *ipv6CIDR)
	<-ctx.Done()
	log.Printf("serein-tun2socks shutting down cleanly")
}

// receiveTunFD binds a temporary Unix domain socket, accepts one connection from Android's
// LocalSocket, and extracts the transferred TUN file descriptor via SCM_RIGHTS.
func receiveTunFD(sockPath string) (int, *net.UnixConn, error) {
	_ = os.Remove(sockPath)
	addr := &net.UnixAddr{Name: sockPath, Net: "unix"}
	ln, err := net.ListenUnix("unix", addr)
	if err != nil {
		return -1, nil, fmt.Errorf("listen unix %s: %w", sockPath, err)
	}
	defer func() {
		_ = ln.Close()
		_ = os.Remove(sockPath)
	}()

	if err := os.Chmod(sockPath, 0o600); err != nil {
		return -1, nil, fmt.Errorf("chmod %s: %w", sockPath, err)
	}
	log.Printf("listening for tunFd handoff on %s", sockPath)

	_ = ln.SetDeadline(time.Now().Add(10 * time.Second))
	conn, err := ln.AcceptUnix()
	if err != nil {
		return -1, nil, fmt.Errorf("accept unix: %w", err)
	}
	log.Printf("accepted tunFd handoff connection")

	_ = conn.SetReadDeadline(time.Now().Add(5 * time.Second))
	rawConn, err := conn.SyscallConn()
	if err != nil {
		_ = conn.Close()
		return -1, nil, fmt.Errorf("syscall conn: %w", err)
	}

	var receivedFD = -1
	var recvErr error
	dataBuf := make([]byte, 16)
	oobBuf := make([]byte, unix.CmsgSpace(4*4))

	controlErr := rawConn.Read(func(fd uintptr) bool {
		_, oobn, _, _, rerr := unix.Recvmsg(int(fd), dataBuf, oobBuf, 0)
		if rerr == unix.EAGAIN || rerr == unix.EWOULDBLOCK {
			return false
		}
		if rerr != nil {
			recvErr = rerr
			return true
		}
		if oobn <= 0 {
			recvErr = fmt.Errorf("no ancillary control message received")
			return true
		}
		scms, parseErr := unix.ParseSocketControlMessage(oobBuf[:oobn])
		if parseErr != nil {
			recvErr = fmt.Errorf("parse scm: %w", parseErr)
			return true
		}
		for _, scm := range scms {
			fds, rightsErr := unix.ParseUnixRights(&scm)
			if rightsErr == nil && len(fds) > 0 {
				receivedFD = fds[0]
				for _, extra := range fds[1:] {
					_ = unix.Close(extra)
				}
				return true
			}
		}
		recvErr = fmt.Errorf("no SCM_RIGHTS file descriptor found")
		return true
	})

	if controlErr != nil {
		_ = conn.Close()
		return -1, nil, fmt.Errorf("read raw conn: %w", controlErr)
	}
	if recvErr != nil {
		_ = conn.Close()
		return -1, nil, recvErr
	}
	if receivedFD < 0 {
		_ = conn.Close()
		return -1, nil, fmt.Errorf("invalid received fd: %d", receivedFD)
	}
	_ = conn.SetReadDeadline(time.Time{})
	log.Printf("received tunFd=%d via SCM_RIGHTS", receivedFD)
	return receivedFD, conn, nil
}

type socksTunHandler struct {
	socksClient *socks.Client
}

func (h *socksTunHandler) JudgeFlow(network uint8, source netip.AddrPort, destination netip.AddrPort, firstPacket []byte) tun.FlowVerdict {
	return tun.FlowVerdict{Action: tun.ActionAccept}
}

func (h *socksTunHandler) NewDNSPacket(payload []byte, source M.Socksaddr, destination M.Socksaddr, writer N.PacketWriter) {
	// DNSModeDisabled sends DNS packets through NewPacketConnectionEx -> SOCKS5 -> sing-box hijack-dns.
}

func (h *socksTunHandler) NewConnectionEx(
	ctx context.Context,
	conn net.Conn,
	source M.Socksaddr,
	destination M.Socksaddr,
	onClose N.CloseHandlerFunc,
) {
	go func() {
		var err error
		defer func() {
			_ = conn.Close()
			if onClose != nil {
				onClose(err)
			}
		}()

		dialCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
		upstream, dialErr := h.socksClient.DialContext(dialCtx, N.NetworkTCP, destination)
		cancel()
		if dialErr != nil {
			err = dialErr
			return
		}
		defer func() {
			_ = upstream.Close()
		}()

		err = bufio.CopyConn(ctx, conn, upstream)
	}()
}

func (h *socksTunHandler) NewPacketConnectionEx(
	ctx context.Context,
	conn N.PacketConn,
	source M.Socksaddr,
	destination M.Socksaddr,
	onClose N.CloseHandlerFunc,
) {
	go func() {
		var err error
		defer func() {
			_ = conn.Close()
			if onClose != nil {
				onClose(err)
			}
		}()

		dialCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
		upstream, dialErr := h.socksClient.ListenPacket(dialCtx, destination)
		cancel()
		if dialErr != nil {
			err = dialErr
			return
		}
		defer func() {
			_ = upstream.Close()
		}()

		err = bufio.CopyPacketConn(ctx, conn, bufio.NewPacketConn(upstream))
	}()
}
