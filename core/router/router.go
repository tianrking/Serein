package router

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"sync"
	"time"
)

// RouterStats reports live L4 Data Plane telemetry.
type RouterStats struct {
	Backend           string `json:"backend"`
	Running           bool   `json:"running"`
	TUNFD             int    `json:"tun_fd"`
	UplinkBytes       int64  `json:"uplink_bytes"`
	DownlinkBytes     int64  `json:"downlink_bytes"`
	ActiveConnections int    `json:"active_connections"`
	TotalConnections  int64  `json:"total_connections"`
	ReloadCount       int    `json:"reload_count"`
	ConfigHash        string `json:"config_hash,omitempty"`
	StartedAt         int64  `json:"started_at,omitempty"`
}

// DataPlane (also aliased as RouterRuntime) abstracts the L4 routing engine
// (TUN, FakeIP, DoH DNS, rule dispatch, and outbound dialing).
// Implementations include the lightweight DefaultRouterRuntime (for fast builds/tests)
// and the build-tagged sing-box adapter (`//go:build with_singbox`).
type DataPlane interface {
	Start(ctx context.Context, configJSON []byte, tunFD int) error
	Reload(ctx context.Context, configJSON []byte) error
	Stop() error
	IsRunning() bool
	Stats() RouterStats
	BackendName() string
}

// RouterRuntime is an alias for DataPlane for readability in L3 Orchestrator code.
type RouterRuntime = DataPlane

// DefaultRouterRuntime is a thread-safe, zero-CGO reference implementation of RouterRuntime
// that validates compiled sing-box JSON configurations and manages lifecycle state cleanly.
// Build with `-tags with_singbox` to wire the production sing-box v1.14.x adapter.
type DefaultRouterRuntime struct {
	mu           sync.RWMutex
	running      bool
	tunFD        int
	configJSON   []byte
	configHash   string
	startedAt    int64
	reloadCount  int
	uplink       int64
	downlink     int64
	activeConns  int
	totalConns   int64
}

// NewDefaultRuntime returns the active L4 RouterRuntime implementation for the current build tags.
func NewDefaultRuntime() RouterRuntime {
	return newPlatformRuntime()
}

// NewLightweightRuntime explicitly constructs the dependency-free DefaultRouterRuntime.
func NewLightweightRuntime() *DefaultRouterRuntime {
	return &DefaultRouterRuntime{}
}

func (r *DefaultRouterRuntime) BackendName() string {
	return "serein-default-router"
}

func (r *DefaultRouterRuntime) Start(ctx context.Context, configJSON []byte, tunFD int) error {
	if err := ctx.Err(); err != nil {
		return err
	}
	if err := validateRouterConfigJSON(configJSON); err != nil {
		return err
	}

	r.mu.Lock()
	defer r.mu.Unlock()

	r.running = true
	r.tunFD = tunFD
	r.configJSON = append([]byte(nil), configJSON...)
	r.configHash = hashBytes(configJSON)
	r.startedAt = time.Now().Unix()
	return nil
}

func (r *DefaultRouterRuntime) Reload(ctx context.Context, configJSON []byte) error {
	if err := ctx.Err(); err != nil {
		return err
	}
	if err := validateRouterConfigJSON(configJSON); err != nil {
		return err
	}

	r.mu.Lock()
	defer r.mu.Unlock()

	if !r.running {
		return fmt.Errorf("cannot reload router: runtime is not running")
	}
	r.configJSON = append([]byte(nil), configJSON...)
	r.configHash = hashBytes(configJSON)
	r.reloadCount++
	return nil
}

func (r *DefaultRouterRuntime) Stop() error {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.running = false
	r.activeConns = 0
	return nil
}

func (r *DefaultRouterRuntime) IsRunning() bool {
	r.mu.RLock()
	defer r.mu.RUnlock()
	return r.running
}

func (r *DefaultRouterRuntime) Stats() RouterStats {
	r.mu.RLock()
	defer r.mu.RUnlock()
	return RouterStats{
		Backend:           r.BackendName(),
		Running:           r.running,
		TUNFD:             r.tunFD,
		UplinkBytes:       r.uplink,
		DownlinkBytes:     r.downlink,
		ActiveConnections: r.activeConns,
		TotalConnections:  r.totalConns,
		ReloadCount:       r.reloadCount,
		ConfigHash:        r.configHash,
		StartedAt:         r.startedAt,
	}
}

// ConfigJSON returns a copy of the currently active router configuration JSON.
func (r *DefaultRouterRuntime) ConfigJSON() []byte {
	r.mu.RLock()
	defer r.mu.RUnlock()
	return append([]byte(nil), r.configJSON...)
}

func validateRouterConfigJSON(raw []byte) error {
	if len(raw) == 0 {
		return fmt.Errorf("router config json is empty")
	}
	var doc map[string]any
	if err := json.Unmarshal(raw, &doc); err != nil {
		return fmt.Errorf("invalid router config json: %w", err)
	}
	if _, ok := doc["outbounds"]; !ok {
		return fmt.Errorf("router config json missing required 'outbounds' section")
	}
	if _, ok := doc["route"]; !ok {
		return fmt.Errorf("router config json missing required 'route' section")
	}
	return nil
}

func hashBytes(b []byte) string {
	sum := sha256.Sum256(b)
	return hex.EncodeToString(sum[:8])
}
