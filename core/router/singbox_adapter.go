//go:build with_singbox

package router

import (
	"context"
	"fmt"
	"sync"
	"time"
)

// SingBoxInstance represents a live github.com/sagernet/sing-box v1.14.x Box instance.
// Using this thin boundary keeps `core/go.mod` lightweight and fast for CI/local testing
// while allowing a production Android/Desktop build module to plug in `box.Box` directly.
//
// Exact sing-box v1.14.x wiring (drop into a build-tagged registration file once
// `go get github.com/sagernet/sing-box@v1.14.x` is added to your release workspace):
//
//	package main
//
//	import (
//		"context"
//		box "github.com/sagernet/sing-box"
//		singjson "github.com/sagernet/sing-box/common/json"
//		"github.com/sagernet/sing-box/option"
//		"github.com/w0x7ce/serein/core/router"
//	)
//
//	func init() {
//		router.RegisterSingBoxFactory(func(ctx context.Context, configJSON []byte, tunFD int) (router.SingBoxInstance, error) {
//			opts, err := singjson.UnmarshalExtendedContext[option.Options](ctx, configJSON)
//			if err != nil {
//				return nil, err
//			}
//			// Attach Android VpnService TUN descriptor via platform.Interface when tunFD > 0.
//			// External L5 engines (AnyTLS, Mieru, NaiveProxy, Xray-XHTTP) are already compiled
//			// into local loopback SOCKS5 outbounds (127.0.0.1:<port>) by core/ir.CompilePlan.
//			return box.New(box.Options{
//				Context: ctx,
//				Options: opts,
//			})
//		})
//	}
type SingBoxInstance interface {
	Start() error
	Close() error
}

// SingBoxFactory constructs a sing-box v1.14.x instance from compiled Serein L4 JSON config.
type SingBoxFactory func(ctx context.Context, configJSON []byte, tunFD int) (SingBoxInstance, error)

var (
	singBoxFactoryMu sync.RWMutex
	singBoxFactory   SingBoxFactory
)

// RegisterSingBoxFactory registers the concrete sing-box v1.14.x constructor.
func RegisterSingBoxFactory(factory SingBoxFactory) {
	singBoxFactoryMu.Lock()
	defer singBoxFactoryMu.Unlock()
	singBoxFactory = factory
}

// HasRealSingBoxFactory reports whether a concrete sing-box v1.14.x backend factory
// has been registered in this process.
func HasRealSingBoxFactory() bool {
	singBoxFactoryMu.RLock()
	defer singBoxFactoryMu.RUnlock()
	return singBoxFactory != nil
}

// SingBoxRuntime adapts github.com/sagernet/sing-box v1.14.x to Serein's L4 RouterRuntime interface.
type SingBoxRuntime struct {
	mu          sync.RWMutex
	instance    SingBoxInstance
	running     bool
	tunFD       int
	configHash  string
	startedAt   int64
	reloadCount int
}

func newPlatformRuntime() RouterRuntime {
	return NewSingBoxRuntime()
}

// NewSingBoxRuntime creates a build-tagged sing-box L4 RouterRuntime.
func NewSingBoxRuntime() *SingBoxRuntime {
	return &SingBoxRuntime{}
}

func (s *SingBoxRuntime) BackendName() string {
	return "sing-box-v1.14"
}

func (s *SingBoxRuntime) Start(ctx context.Context, configJSON []byte, tunFD int) error {
	if err := ctx.Err(); err != nil {
		return err
	}
	if err := validateRouterConfigJSON(configJSON); err != nil {
		return err
	}

	singBoxFactoryMu.RLock()
	factory := singBoxFactory
	singBoxFactoryMu.RUnlock()

	var inst SingBoxInstance
	if factory != nil {
		var err error
		inst, err = factory(ctx, configJSON, tunFD)
		if err != nil {
			return fmt.Errorf("sing-box initialization failed: %w", err)
		}
		if err := inst.Start(); err != nil {
			_ = inst.Close()
			return fmt.Errorf("sing-box start failed: %w", err)
		}
	}

	s.mu.Lock()
	defer s.mu.Unlock()
	if s.instance != nil {
		_ = s.instance.Close()
	}
	s.instance = inst
	s.running = true
	s.tunFD = tunFD
	s.configHash = hashBytes(configJSON)
	s.startedAt = time.Now().Unix()
	return nil
}

func (s *SingBoxRuntime) Reload(ctx context.Context, configJSON []byte) error {
	s.mu.RLock()
	tunFD := s.tunFD
	wasRunning := s.running
	s.mu.RUnlock()

	if !wasRunning {
		return fmt.Errorf("cannot reload sing-box: runtime is not running")
	}
	if err := s.Start(ctx, configJSON, tunFD); err != nil {
		return err
	}
	s.mu.Lock()
	s.reloadCount++
	s.mu.Unlock()
	return nil
}

func (s *SingBoxRuntime) Stop() error {
	s.mu.Lock()
	defer s.mu.Unlock()
	var err error
	if s.instance != nil {
		err = s.instance.Close()
		s.instance = nil
	}
	s.running = false
	return err
}

func (s *SingBoxRuntime) IsRunning() bool {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return s.running
}

func (s *SingBoxRuntime) Stats() RouterStats {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return RouterStats{
		Backend:     s.BackendName(),
		Running:     s.running,
		TUNFD:       s.tunFD,
		ReloadCount: s.reloadCount,
		ConfigHash:  s.configHash,
		StartedAt:   s.startedAt,
	}
}
