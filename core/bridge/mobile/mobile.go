// Package mobile exposes Serein's gomobile-compatible cross-platform Go bridge
// for Android (Kotlin / VpnService) and future Apple platforms.
//
// All exported signatures strictly adhere to gomobile bind constraints
// (primitive types, strings, byte slices, structs, interfaces, and error).
package mobile

import (
	"context"
	"encoding/json"
	"fmt"
	"sync"
	"time"

	"github.com/w0x7ce/serein/core/ir"
	"github.com/w0x7ce/serein/core/orchestrator"
	"github.com/w0x7ce/serein/core/registry"
	"github.com/w0x7ce/serein/core/router"
)

const coreVersion = "serein-core/0.1.0"

var (
	staticRuntimeMu sync.Mutex
	staticRuntime   router.RouterRuntime
)

// Version returns the semantic identifier of the bound Go core bridge.
func Version() string {
	return coreVersion
}

// SupportsTUN reports whether a real in-process sing-box TUN backend is compiled and registered.
// Callers must check this before creating an Android VpnService TUN descriptor so traffic is never blackholed.
func SupportsTUN() bool {
	return router.HasRealSingBoxFactory()
}

// Start launches the registered in-process L4 TUN router directly with raw sing-box JSON config.
// Uses int64 for strict gomobile bind compatibility across Android/iOS targets.
func Start(tunFD int64, configJSON string) error {
	if !SupportsTUN() {
		return fmt.Errorf("in-process sing-box TUN backend is not registered in this build")
	}
	if configJSON == "" {
		return fmt.Errorf("configJSON must not be empty")
	}

	staticRuntimeMu.Lock()
	defer staticRuntimeMu.Unlock()

	if staticRuntime != nil {
		_ = staticRuntime.Stop()
	}
	rt := router.NewDefaultRuntime()
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	if err := rt.Start(ctx, []byte(configJSON), int(tunFD)); err != nil {
		return err
	}
	staticRuntime = rt
	return nil
}

// Stop stops the package-level in-process L4 TUN router started via Start.
func Stop() error {
	staticRuntimeMu.Lock()
	rt := staticRuntime
	staticRuntime = nil
	staticRuntimeMu.Unlock()

	if rt == nil {
		return nil
	}
	return rt.Stop()
}

// PlatformInterface is implemented by Android's SereinVpnService (or iOS NEPacketTunnelProvider)
// and passed into NewSereinCore so the Go core can request protected sockets, TUN descriptors,
// native library directories, and push lifecycle callbacks back to L1 UI.
type PlatformInterface interface {
	ProtectSocket(fd int32) bool
	OpenTUN(configJSON string) (int32, error)
	CloseTUN(fd int32) error
	OnStateChanged(state string, detail string)
	OnFallbackTriggered(fromNodeID string, toNodeID string, reason string)
	NativeLibDir() string
	WorkingDir() string
}

// StartPayload is the JSON contract accepted by SereinCore.Start and SereinCore.HotReload.
type StartPayload struct {
	Store   *ir.ProfileStore  `json:"store"`
	Options ir.CompileOptions `json:"options"`
	TunFD   int32             `json:"tun_fd,omitempty"`
}

// SereinCore is the single entry point bound via `gomobile bind` into libcore.aar.
type SereinCore struct {
	mu       sync.Mutex
	platform PlatformInterface
	orch     *orchestrator.Orchestrator
	tunFD    int32
}

// NewSereinCore constructs a new gomobile-ready SereinCore controller.
func NewSereinCore(platform PlatformInterface) *SereinCore {
	nativeDir := ""
	workDir := ""
	if platform != nil {
		nativeDir = platform.NativeLibDir()
		workDir = platform.WorkingDir()
	}

	core := &SereinCore{
		platform: platform,
		tunFD:    -1,
	}

	core.orch = orchestrator.NewOrchestrator(orchestrator.Config{
		Runner: &orchestrator.OSProcessRunner{
			NativeLibDir: nativeDir,
			WorkDir:      workDir,
		},
		WatchdogBackoff: 200 * time.Millisecond,
		AutoFallback: orchestrator.AutoFallbackConfig{
			Enabled:              true,
			UDPLossThreshold:     0.15,
			ConsecutiveThreshold: 2,
		},
		Callbacks: orchestrator.Callbacks{
			OnStateChanged: func(state orchestrator.TunnelState, detail string) {
				if platform != nil {
					platform.OnStateChanged(string(state), detail)
				}
			},
			OnFallbackTriggered: func(fromNodeID, toNodeID, reason string) {
				if platform != nil {
					platform.OnFallbackTriggered(fromNodeID, toNodeID, reason)
				}
			},
		},
	})
	return core
}

// Start compiles and starts the Serein tunnel from a JSON-encoded StartPayload.
func (c *SereinCore) Start(configJSON string) error {
	var payload StartPayload
	if err := json.Unmarshal([]byte(configJSON), &payload); err != nil {
		return fmt.Errorf("invalid start payload json: %w", err)
	}
	if payload.Store == nil {
		return fmt.Errorf("start payload missing store")
	}

	c.mu.Lock()
	tunFD := payload.TunFD
	if tunFD <= 0 && c.platform != nil {
		openedFD, err := c.platform.OpenTUN(configJSON)
		if err != nil {
			c.mu.Unlock()
			return fmt.Errorf("platform OpenTUN failed: %w", err)
		}
		tunFD = openedFD
	}
	c.tunFD = tunFD
	c.mu.Unlock()

	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	_, err := c.orch.Start(ctx, payload.Store, payload.Options, int(tunFD))
	return err
}

// HotReload seamlessly switches the active profile, Overlay, or node without dropping the VPN session.
func (c *SereinCore) HotReload(configJSON string) error {
	var payload StartPayload
	if err := json.Unmarshal([]byte(configJSON), &payload); err != nil {
		return fmt.Errorf("invalid hot-reload payload json: %w", err)
	}
	if payload.Store == nil {
		return fmt.Errorf("hot-reload payload missing store")
	}

	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	_, err := c.orch.HotSwap(ctx, payload.Store, payload.Options)
	return err
}

// Stop gracefully stops the L4 Router, tears down all L5 engines, and closes the TUN descriptor.
func (c *SereinCore) Stop() error {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	err := c.orch.Stop(ctx)

	c.mu.Lock()
	fd := c.tunFD
	c.tunFD = -1
	platform := c.platform
	c.mu.Unlock()

	if fd > 0 && platform != nil {
		if closeErr := platform.CloseTUN(fd); closeErr != nil && err == nil {
			err = closeErr
		}
	}
	return err
}

// GetState returns the current L3 tunnel state string.
func (c *SereinCore) GetState() string {
	return string(c.orch.State())
}

// ParseClashYAMLJSON parses a Clash / Mihomo YAML profile and returns its Canonical IR JSON.
func (c *SereinCore) ParseClashYAMLJSON(profileID, name, rawYAML string) (string, error) {
	prof, err := ir.ParseClashYAML(profileID, name, rawYAML)
	if err != nil {
		return "", err
	}
	b, err := json.Marshal(prof)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// ParseNodeURIJSON parses a proxy share URI (anytls://, mieru://, vless://, hy2://, ss://, trojan://, naive://)
// and returns its Canonical IR Node JSON.
func (c *SereinCore) ParseNodeURIJSON(rawURI string) (string, error) {
	node, err := ir.ParseNodeURI(rawURI)
	if err != nil {
		return "", err
	}
	b, err := json.Marshal(node)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// TestDomainRuleJSON evaluates a MatchRequest JSON against an optional YamlProfile, its isolated Overlay,
// and global rules, returning a MatchResult JSON for Serein's live Rule Sandbox.
func (c *SereinCore) TestDomainRuleJSON(profileJSON, overlayJSON, globalRulesJSON, requestJSON string) (string, error) {
	store := ir.NewProfileStore()
	profileID := "sandbox"

	if profileJSON != "" {
		var prof ir.YamlProfile
		if err := json.Unmarshal([]byte(profileJSON), &prof); err != nil {
			return "", fmt.Errorf("invalid profileJSON: %w", err)
		}
		if prof.ID != "" {
			profileID = prof.ID
		} else {
			prof.ID = profileID
		}
		store.UpsertProfile(&prof)
	}

	if overlayJSON != "" {
		var ov ir.Overlay
		if err := json.Unmarshal([]byte(overlayJSON), &ov); err != nil {
			return "", fmt.Errorf("invalid overlayJSON: %w", err)
		}
		if ov.ProfileID == "" {
			ov.ProfileID = profileID
		}
		store.Overlays[profileID] = &ov
	}

	if globalRulesJSON != "" {
		var globalRules []ir.RoutingRule
		if err := json.Unmarshal([]byte(globalRulesJSON), &globalRules); err != nil {
			return "", fmt.Errorf("invalid globalRulesJSON: %w", err)
		}
		store.GlobalRules = globalRules
	}

	var req ir.MatchRequest
	if err := json.Unmarshal([]byte(requestJSON), &req); err != nil {
		return "", fmt.Errorf("invalid requestJSON: %w", err)
	}

	eval, err := ir.NewStoreRuleEvaluator(store, profileID, "DIRECT")
	if err != nil {
		return "", err
	}
	res := eval.Evaluate(req)
	b, err := json.Marshal(res)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// ValidateRegexJSON validates a DOMAIN-REGEX pattern using Go RE2 and optionally tests a sample domain.
func (c *SereinCore) ValidateRegexJSON(pattern, sample string) string {
	res := ir.TestRegex(pattern, sample)
	b, _ := json.Marshal(res)
	return string(b)
}

// GetSchemasJSON returns the complete JSON Schema catalog + curated regex presets for L1 UI rendering.
func (c *SereinCore) GetSchemasJSON() string {
	raw, err := registry.CatalogJSON()
	if err != nil {
		return `{"error":"failed to serialize schema catalog"}`
	}
	return raw
}

// GetStatsJSON returns the current L3/L4/L5 OrchestratorStats serialized as JSON.
func (c *SereinCore) GetStatsJSON() string {
	b, _ := json.Marshal(c.orch.Stats())
	return string(b)
}

// GetLiveConnectionsJSON returns active tracked connections serialized as JSON.
func (c *SereinCore) GetLiveConnectionsJSON() string {
	b, _ := json.Marshal(c.orch.LiveConnections())
	return string(b)
}

// ProbeNodesJSON concurrently probes a JSON array of ir.Node endpoints via TCP handshake.
func (c *SereinCore) ProbeNodesJSON(nodesJSON string, timeoutMs int32) (string, error) {
	var nodes []ir.Node
	if err := json.Unmarshal([]byte(nodesJSON), &nodes); err != nil {
		return "", fmt.Errorf("invalid nodesJSON: %w", err)
	}
	timeout := time.Duration(timeoutMs) * time.Millisecond
	if timeout <= 0 {
		timeout = 3 * time.Second
	}
	results := orchestrator.ProbeBatch(context.Background(), nodes, 8, timeout)
	b, err := json.Marshal(results)
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// ReportNetworkMetrics feeds live UDP packet loss telemetry into the Auto-Fallback manager.
func (c *SereinCore) ReportNetworkMetrics(nodeID string, udpLossRate float64, rttMs int32) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	_, _, _ = c.orch.ReportNetworkMetrics(ctx, nodeID, udpLossRate, int(rttMs))
}
