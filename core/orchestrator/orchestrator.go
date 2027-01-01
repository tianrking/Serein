package orchestrator

import (
	"context"
	"errors"
	"fmt"
	"net"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"syscall"
	"time"

	"github.com/w0x7ce/serein/core/ir"
	"github.com/w0x7ce/serein/core/router"
)

// TunnelState describes the L3 connection lifecycle state machine.
type TunnelState string

const (
	StateIdle         TunnelState = "idle"
	StateStarting     TunnelState = "starting"
	StateRunning      TunnelState = "running"
	StateHotReloading TunnelState = "hot_reloading"
	StateDegraded     TunnelState = "degraded"
	StateStopping     TunnelState = "stopping"
	StateFailed       TunnelState = "failed"
)

// PortAllocator dynamically allocates unused ephemeral TCP loopback ports on 127.0.0.1.
type PortAllocator struct {
	mu     sync.Mutex
	leased map[int]struct{}
}

// NewPortAllocator creates a fresh ephemeral loopback port allocator.
func NewPortAllocator() *PortAllocator {
	return &PortAllocator{
		leased: make(map[int]struct{}),
	}
}

// Allocate binds 127.0.0.1:0 briefly to obtain a kernel-verified free ephemeral port.
func (a *PortAllocator) Allocate() (int, error) {
	a.mu.Lock()
	defer a.mu.Unlock()

	for attempt := 0; attempt < 32; attempt++ {
		ln, err := net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			return 0, fmt.Errorf("failed to allocate loopback port: %w", err)
		}
		port := ln.Addr().(*net.TCPAddr).Port
		_ = ln.Close()

		if _, used := a.leased[port]; !used {
			a.leased[port] = struct{}{}
			return port, nil
		}
	}
	return 0, fmt.Errorf("exhausted attempts to allocate unique loopback port")
}

// Release frees a previously allocated port.
func (a *PortAllocator) Release(port int) {
	a.mu.Lock()
	defer a.mu.Unlock()
	delete(a.leased, port)
}

// ReleaseAll clears all leased ports.
func (a *PortAllocator) ReleaseAll() {
	a.mu.Lock()
	defer a.mu.Unlock()
	clear(a.leased)
}

// EngineProcess represents a running out-of-process L5 protocol engine instance.
type EngineProcess interface {
	PID() int
	Spec() ir.EngineSpec
	Wait() <-chan error
	Stop(ctx context.Context) error
}

// EngineRunner spawns Track B out-of-process L5 protocol engines from compiled EngineSpecs.
type EngineRunner interface {
	Spawn(ctx context.Context, spec ir.EngineSpec) (EngineProcess, error)
}

// OSProcessRunner runs real L5 native engine binaries (e.g., libanytls.so, libmieru.so)
// using os/exec with isolated config files and graceful SIGTERM -> SIGKILL shutdown.
type OSProcessRunner struct {
	NativeLibDir string
	WorkDir      string
}

type osEngineProcess struct {
	spec       ir.EngineSpec
	cmd        *exec.Cmd
	configPath string
	doneCh     chan error
	stopOnce   sync.Once
}

func (r *OSProcessRunner) Spawn(ctx context.Context, spec ir.EngineSpec) (EngineProcess, error) {
	workDir := r.WorkDir
	if workDir == "" {
		workDir = os.TempDir()
	}
	runDir := filepath.Join(workDir, "serein-engines")
	if err := os.MkdirAll(runDir, 0o700); err != nil {
		return nil, fmt.Errorf("create engine run dir: %w", err)
	}

	cfgPath := filepath.Join(runDir, fmt.Sprintf("%s-%d.json", spec.ID, spec.ListenPort))
	if err := os.WriteFile(cfgPath, []byte(spec.ConfigJSON), 0o600); err != nil {
		return nil, fmt.Errorf("write engine config: %w", err)
	}

	binPath := spec.BinaryName
	if r.NativeLibDir != "" && !filepath.IsAbs(binPath) {
		binPath = filepath.Join(r.NativeLibDir, binPath)
	}

	args := make([]string, 0, len(spec.Args))
	for _, a := range spec.Args {
		args = append(args, strings.ReplaceAll(a, "{config_path}", cfgPath))
	}

	cmd := exec.Command(binPath, args...)
	cmd.Dir = runDir
	if len(spec.Env) > 0 {
		env := os.Environ()
		for k, v := range spec.Env {
			env = append(env, fmt.Sprintf("%s=%s", k, v))
		}
		cmd.Env = env
	}

	if err := cmd.Start(); err != nil {
		_ = os.Remove(cfgPath)
		return nil, fmt.Errorf("spawn engine %s (%s): %w", spec.NodeName, binPath, err)
	}

	proc := &osEngineProcess{
		spec:       spec,
		cmd:        cmd,
		configPath: cfgPath,
		doneCh:     make(chan error, 1),
	}

	go func() {
		err := cmd.Wait()
		_ = os.Remove(cfgPath)
		proc.doneCh <- err
		close(proc.doneCh)
	}()

	return proc, nil
}

func (p *osEngineProcess) PID() int {
	if p.cmd != nil && p.cmd.Process != nil {
		return p.cmd.Process.Pid
	}
	return 0
}

func (p *osEngineProcess) Spec() ir.EngineSpec {
	return p.spec
}

func (p *osEngineProcess) Wait() <-chan error {
	return p.doneCh
}

func (p *osEngineProcess) Stop(ctx context.Context) error {
	var stopErr error
	p.stopOnce.Do(func() {
		if p.cmd == nil || p.cmd.Process == nil {
			return
		}
		_ = p.cmd.Process.Signal(syscall.SIGTERM)
		select {
		case <-p.doneCh:
		case <-ctx.Done():
			_ = p.cmd.Process.Kill()
			<-p.doneCh
		case <-time.After(1500 * time.Millisecond):
			_ = p.cmd.Process.Kill()
			<-p.doneCh
		}
	})
	return stopErr
}

// AutoFallbackConfig controls automatic fallback when UDP packet loss spikes (e.g. QoS throttling on QUIC/Hysteria2).
type AutoFallbackConfig struct {
	Enabled              bool
	UDPLossThreshold     float64 // Default: 0.15 (15% packet loss)
	ConsecutiveThreshold int     // Default: 2 consecutive reports above threshold
}

// LiveConnection represents an active tracked tunnel flow for live observability.
type LiveConnection struct {
	ID            string `json:"id"`
	Domain        string `json:"domain,omitempty"`
	DestinationIP string `json:"destination_ip,omitempty"`
	Port          int    `json:"port"`
	Network       string `json:"network"`
	OutboundTag   string `json:"outbound_tag"`
	RuleMatched   string `json:"rule_matched,omitempty"`
	ProcessName   string `json:"process_name,omitempty"`
	UploadBytes   int64  `json:"upload_bytes"`
	DownloadBytes int64  `json:"download_bytes"`
	StartedAt     int64  `json:"started_at"`
}

// EngineStatusSnapshot reports the health of a currently running L5 engine process.
type EngineStatusSnapshot struct {
	SpecID       string          `json:"spec_id"`
	NodeID       string          `json:"node_id"`
	NodeName     string          `json:"node_name"`
	Protocol     ir.ProtocolType `json:"protocol"`
	BinaryName   string          `json:"binary_name"`
	ListenPort   int             `json:"listen_port"`
	PID          int             `json:"pid"`
	RestartCount int             `json:"restart_count"`
}

// OrchestratorStats provides a complete snapshot of L3/L4/L5 health and traffic.
type OrchestratorStats struct {
	State             TunnelState            `json:"state"`
	ActiveProfileID   string                 `json:"active_profile_id,omitempty"`
	ActiveNodeID      string                 `json:"active_node_id,omitempty"`
	UplinkBytes       int64                  `json:"uplink_bytes"`
	DownlinkBytes     int64                  `json:"downlink_bytes"`
	ActiveConnections int                    `json:"active_connections"`
	TotalConnections  int64                  `json:"total_connections"`
	RunningEngines    []EngineStatusSnapshot `json:"running_engines"`
	FallbackCount     int                    `json:"fallback_count"`
	Router            router.RouterStats     `json:"router"`
}

// Callbacks allows L1 / Android VpnService to observe state transitions and fallback switches.
type Callbacks struct {
	OnStateChanged      func(state TunnelState, detail string)
	OnEngineRestarted   func(spec ir.EngineSpec, restartCount int, err error)
	OnFallbackTriggered func(fromNodeID, toNodeID, reason string)
}

// Config configures the L3 Orchestrator.
type Config struct {
	Router          router.RouterRuntime
	Runner          EngineRunner
	WatchdogBackoff time.Duration
	MaxRestarts     int
	AutoFallback    AutoFallbackConfig
	Callbacks       Callbacks
}

type managedEngine struct {
	spec         ir.EngineSpec
	mu           sync.Mutex
	proc         EngineProcess
	restartCount int
	stopCh       chan struct{}
	stopOnce     sync.Once
	doneCh       chan struct{}
}

func (m *managedEngine) stop(ctx context.Context) {
	m.stopOnce.Do(func() {
		close(m.stopCh)
	})
	m.mu.Lock()
	proc := m.proc
	m.mu.Unlock()
	if proc != nil {
		_ = proc.Stop(ctx)
	}
	<-m.doneCh
}

// Orchestrator is Serein's L3 Control Plane: it coordinates L2 compilation,
// lazy L5 out-of-process engine spawning + 200ms Watchdog recovery, Auto-Fallback,
// L4 Router lifecycle, and live traffic/connection telemetry.
type Orchestrator struct {
	mu              sync.RWMutex
	opMu            sync.Mutex // Serializes Start / HotSwap / Stop transitions
	state           TunnelState
	rt              router.RouterRuntime
	runner          EngineRunner
	ports           *PortAllocator
	watchdogBackoff time.Duration
	maxRestarts     int
	fallbackCfg     AutoFallbackConfig
	callbacks       Callbacks

	store         *ir.ProfileStore
	lastOpts      ir.CompileOptions
	currentPlan   *ir.CompiledPlan
	tunFD         int
	engines       map[string]*managedEngine
	lossStreaks   map[string]int
	fallbackCount int

	trafficMu   sync.RWMutex
	uplink      int64
	downlink    int64
	totalConns  int64
	connections map[string]*LiveConnection
}

// NewOrchestrator creates a thread-safe L3 Control Plane Orchestrator.
// No L5 engines are spawned until Start() is invoked with a plan requiring them.
func NewOrchestrator(cfg Config) *Orchestrator {
	rt := cfg.Router
	if rt == nil {
		rt = router.NewDefaultRuntime()
	}
	runner := cfg.Runner
	if runner == nil {
		runner = &OSProcessRunner{}
	}
	backoff := cfg.WatchdogBackoff
	if backoff <= 0 {
		backoff = 200 * time.Millisecond
	}
	maxRestarts := cfg.MaxRestarts
	if maxRestarts <= 0 {
		maxRestarts = 20
	}
	fb := cfg.AutoFallback
	if fb.UDPLossThreshold <= 0 {
		fb.UDPLossThreshold = 0.15
	}
	if fb.ConsecutiveThreshold <= 0 {
		fb.ConsecutiveThreshold = 2
	}

	return &Orchestrator{
		state:           StateIdle,
		rt:              rt,
		runner:          runner,
		ports:           NewPortAllocator(),
		watchdogBackoff: backoff,
		maxRestarts:     maxRestarts,
		fallbackCfg:     fb,
		callbacks:       cfg.Callbacks,
		engines:         make(map[string]*managedEngine),
		lossStreaks:     make(map[string]int),
		connections:     make(map[string]*LiveConnection),
	}
}

// State returns the current TunnelState.
func (o *Orchestrator) State() TunnelState {
	o.mu.RLock()
	defer o.mu.RUnlock()
	return o.state
}

// RunningEngineCount returns the number of currently active L5 out-of-process engines.
func (o *Orchestrator) RunningEngineCount() int {
	o.mu.RLock()
	defer o.mu.RUnlock()
	return len(o.engines)
}

// CurrentPlan returns the most recently compiled L4/L5 plan.
func (o *Orchestrator) CurrentPlan() *ir.CompiledPlan {
	o.mu.RLock()
	defer o.mu.RUnlock()
	return o.currentPlan
}

// Start compiles the active profile/vault plan, lazily spawns ONLY required L5 engines,
// and starts the L4 Router runtime.
func (o *Orchestrator) Start(ctx context.Context, store *ir.ProfileStore, opts ir.CompileOptions, tunFD int) (*ir.CompiledPlan, error) {
	o.opMu.Lock()
	defer o.opMu.Unlock()

	if store == nil {
		return nil, fmt.Errorf("cannot start orchestrator: profile store is nil")
	}

	// Ensure any previously running engines are cleanly torn down first.
	o.teardownAllEngines(ctx)

	o.setState(StateStarting, "compiling profile plan")

	optsCopy := opts
	optsCopy.PortAllocator = o.ports.Allocate

	plan, err := ir.CompilePlan(store, optsCopy)
	if err != nil {
		o.setState(StateFailed, err.Error())
		return nil, err
	}

	if err := o.spawnEnginesForPlan(ctx, plan); err != nil {
		o.teardownAllEngines(ctx)
		o.setState(StateFailed, err.Error())
		return nil, err
	}

	if err := o.rt.Start(ctx, []byte(plan.RouterConfigJSON), tunFD); err != nil {
		o.teardownAllEngines(ctx)
		o.setState(StateFailed, err.Error())
		return nil, fmt.Errorf("router start failed: %w", err)
	}

	o.mu.Lock()
	o.store = store
	o.lastOpts = opts
	o.currentPlan = plan
	o.tunFD = tunFD
	o.mu.Unlock()

	o.setState(StateRunning, fmt.Sprintf("active profile=%s engines=%d", plan.ProfileID, len(plan.EngineSpecs)))
	return plan, nil
}

// HotSwap cleanly tears down previous L5 engines, compiles the new profile/node plan,
// spawns any newly required L5 engines on fresh loopback ports, and reloads the L4 Router.
func (o *Orchestrator) HotSwap(ctx context.Context, store *ir.ProfileStore, opts ir.CompileOptions) (*ir.CompiledPlan, error) {
	o.opMu.Lock()
	defer o.opMu.Unlock()

	if store == nil {
		return nil, fmt.Errorf("cannot hot-swap: profile store is nil")
	}
	if !o.rt.IsRunning() {
		o.opMu.Unlock()
		plan, err := o.Start(ctx, store, opts, o.tunFD)
		o.opMu.Lock()
		return plan, err
	}

	o.setState(StateHotReloading, "switching active node/profile")

	// Teardown previous L5 engines cleanly before spawning the new set.
	o.teardownAllEngines(ctx)

	optsCopy := opts
	optsCopy.PortAllocator = o.ports.Allocate

	plan, err := ir.CompilePlan(store, optsCopy)
	if err != nil {
		o.setState(StateDegraded, err.Error())
		return nil, err
	}

	if err := o.spawnEnginesForPlan(ctx, plan); err != nil {
		o.teardownAllEngines(ctx)
		o.setState(StateDegraded, err.Error())
		return nil, err
	}

	if err := o.rt.Reload(ctx, []byte(plan.RouterConfigJSON)); err != nil {
		o.teardownAllEngines(ctx)
		o.setState(StateDegraded, err.Error())
		return nil, fmt.Errorf("router reload failed: %w", err)
	}

	o.mu.Lock()
	o.store = store
	o.lastOpts = opts
	o.currentPlan = plan
	o.mu.Unlock()

	o.setState(StateRunning, fmt.Sprintf("hot-swapped profile=%s active_node=%s engines=%d", plan.ProfileID, plan.ActiveNodeID, len(plan.EngineSpecs)))
	return plan, nil
}

// Stop shuts down L4 Router, stops all watchdogs and L5 processes cleanly, and releases all ports.
func (o *Orchestrator) Stop(ctx context.Context) error {
	o.opMu.Lock()
	defer o.opMu.Unlock()

	o.setState(StateStopping, "shutting down tunnel")

	rtErr := o.rt.Stop()
	o.teardownAllEngines(ctx)

	o.mu.Lock()
	o.currentPlan = nil
	clear(o.lossStreaks)
	o.mu.Unlock()

	o.trafficMu.Lock()
	clear(o.connections)
	o.trafficMu.Unlock()

	o.setState(StateIdle, "stopped")
	return rtErr
}

// ReportNetworkMetrics feeds live UDP packet loss & RTT telemetry into the Auto-Fallback manager.
// If UDP loss exceeds the configured threshold for consecutive probes and the active node defines
// a FallbackNodeID, the orchestrator automatically switches to the fallback node via HotSwap.
func (o *Orchestrator) ReportNetworkMetrics(ctx context.Context, nodeID string, udpLossRate float64, rttMs int) (bool, string, error) {
	if !o.fallbackCfg.Enabled {
		return false, "", nil
	}

	o.mu.Lock()
	if o.state != StateRunning || o.store == nil {
		o.mu.Unlock()
		return false, "", nil
	}

	if udpLossRate < o.fallbackCfg.UDPLossThreshold {
		o.lossStreaks[nodeID] = 0
		o.mu.Unlock()
		return false, "", nil
	}

	o.lossStreaks[nodeID]++
	streak := o.lossStreaks[nodeID]
	if streak < o.fallbackCfg.ConsecutiveThreshold {
		o.mu.Unlock()
		return false, "", nil
	}

	// Find fallback target for this node.
	fallbackID := o.findFallbackNodeLocked(nodeID)
	if fallbackID == "" || fallbackID == nodeID {
		o.mu.Unlock()
		return false, "", nil
	}

	store := o.store
	opts := o.lastOpts
	opts.ActiveNodeID = fallbackID
	store.ActiveNodeID = fallbackID
	o.lossStreaks[nodeID] = 0
	o.fallbackCount++
	cb := o.callbacks.OnFallbackTriggered
	o.mu.Unlock()

	reason := fmt.Sprintf("UDP packet loss %.1f%% >= %.1f%% (%d consecutive probes, rtt=%dms)",
		udpLossRate*100, o.fallbackCfg.UDPLossThreshold*100, streak, rttMs)

	if _, err := o.HotSwap(ctx, store, opts); err != nil {
		return false, fallbackID, err
	}
	if cb != nil {
		cb(nodeID, fallbackID, reason)
	}
	return true, fallbackID, nil
}

func (o *Orchestrator) findFallbackNodeLocked(nodeID string) string {
	if o.store == nil {
		return ""
	}
	if vn, ok := o.store.VaultNodes[nodeID]; ok && vn != nil && vn.FallbackNodeID != "" {
		return vn.FallbackNodeID
	}
	if o.currentPlan != nil {
		for _, n := range o.store.EffectiveNodes(o.currentPlan.ProfileID) {
			if n.ID == nodeID && n.FallbackNodeID != "" {
				return n.FallbackNodeID
			}
		}
	}
	return ""
}

// RecordConnection registers or updates a live connection in telemetry.
func (o *Orchestrator) RecordConnection(conn LiveConnection) {
	if conn.ID == "" {
		conn.ID = ir.DeterministicID("conn", conn.Domain, conn.DestinationIP, fmt.Sprintf("%d", conn.Port), fmt.Sprintf("%d", time.Now().UnixNano()))
	}
	if conn.StartedAt == 0 {
		conn.StartedAt = time.Now().Unix()
	}
	o.trafficMu.Lock()
	defer o.trafficMu.Unlock()
	if _, exists := o.connections[conn.ID]; !exists {
		o.totalConns++
	}
	cp := conn
	o.connections[conn.ID] = &cp
}

// AddTraffic increments live upload/download counters (and updates a connection if connID exists).
func (o *Orchestrator) AddTraffic(connID string, upBytes, downBytes int64) {
	o.trafficMu.Lock()
	defer o.trafficMu.Unlock()
	o.uplink += upBytes
	o.downlink += downBytes
	if conn, ok := o.connections[connID]; ok {
		conn.UploadBytes += upBytes
		conn.DownloadBytes += downBytes
	}
}

// CloseConnection removes a closed connection from the active set.
func (o *Orchestrator) CloseConnection(connID string) {
	o.trafficMu.Lock()
	defer o.trafficMu.Unlock()
	delete(o.connections, connID)
}

// LiveConnections returns a sorted snapshot of currently active connections.
func (o *Orchestrator) LiveConnections() []LiveConnection {
	o.trafficMu.RLock()
	defer o.trafficMu.RUnlock()
	out := make([]LiveConnection, 0, len(o.connections))
	for _, c := range o.connections {
		out = append(out, *c)
	}
	slices.SortFunc(out, func(a, b LiveConnection) int {
		if a.StartedAt == b.StartedAt {
			return strings.Compare(a.ID, b.ID)
		}
		if a.StartedAt > b.StartedAt {
			return -1
		}
		return 1
	})
	return out
}

// Stats returns a comprehensive snapshot of L3/L4/L5 state, running engines, and traffic.
func (o *Orchestrator) Stats() OrchestratorStats {
	o.mu.RLock()
	state := o.state
	fbCount := o.fallbackCount
	profileID := ""
	activeNodeID := ""
	if o.currentPlan != nil {
		profileID = o.currentPlan.ProfileID
		activeNodeID = o.currentPlan.ActiveNodeID
	}
	engines := make([]EngineStatusSnapshot, 0, len(o.engines))
	for _, me := range o.engines {
		me.mu.Lock()
		pid := 0
		if me.proc != nil {
			pid = me.proc.PID()
		}
		rc := me.restartCount
		me.mu.Unlock()
		engines = append(engines, EngineStatusSnapshot{
			SpecID:       me.spec.ID,
			NodeID:       me.spec.NodeID,
			NodeName:     me.spec.NodeName,
			Protocol:     me.spec.Protocol,
			BinaryName:   me.spec.BinaryName,
			ListenPort:   me.spec.ListenPort,
			PID:          pid,
			RestartCount: rc,
		})
	}
	o.mu.RUnlock()

	slices.SortFunc(engines, func(a, b EngineStatusSnapshot) int {
		return strings.Compare(a.SpecID, b.SpecID)
	})

	o.trafficMu.RLock()
	up := o.uplink
	down := o.downlink
	active := len(o.connections)
	total := o.totalConns
	o.trafficMu.RUnlock()

	return OrchestratorStats{
		State:             state,
		ActiveProfileID:   profileID,
		ActiveNodeID:      activeNodeID,
		UplinkBytes:       up,
		DownlinkBytes:     down,
		ActiveConnections: active,
		TotalConnections:  total,
		RunningEngines:    engines,
		FallbackCount:     fbCount,
		Router:            o.rt.Stats(),
	}
}

func (o *Orchestrator) spawnEnginesForPlan(ctx context.Context, plan *ir.CompiledPlan) error {
	for _, spec := range plan.EngineSpecs {
		proc, err := o.runner.Spawn(ctx, spec)
		if err != nil {
			return err
		}
		me := &managedEngine{
			spec:   spec,
			proc:   proc,
			stopCh: make(chan struct{}),
			doneCh: make(chan struct{}),
		}
		o.mu.Lock()
		o.engines[spec.ID] = me
		o.mu.Unlock()

		go o.runWatchdog(me)
	}
	return nil
}

func (o *Orchestrator) runWatchdog(me *managedEngine) {
	defer close(me.doneCh)

	for {
		me.mu.Lock()
		proc := me.proc
		me.mu.Unlock()
		if proc == nil {
			return
		}

		select {
		case <-me.stopCh:
			return
		case exitErr, ok := <-proc.Wait():
			if !ok {
				exitErr = errors.New("engine exited unexpectedly")
			}
			// Check if intentional shutdown was requested while waiting.
			select {
			case <-me.stopCh:
				return
			default:
			}

			me.mu.Lock()
			if me.restartCount >= o.maxRestarts {
				me.mu.Unlock()
				o.setState(StateDegraded, fmt.Sprintf("engine %s exceeded max restarts (%d)", me.spec.NodeName, o.maxRestarts))
				return
			}
			me.mu.Unlock()

			// Wait 200ms Watchdog recovery backoff unless stopped.
			timer := time.NewTimer(o.watchdogBackoff)
			select {
			case <-me.stopCh:
				timer.Stop()
				return
			case <-timer.C:
			}

			// Respawn the crashed engine on the exact same loopback port so L4 router stays connected.
			respawnCtx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
			newProc, err := o.runner.Spawn(respawnCtx, me.spec)
			cancel()
			if err != nil {
				o.setState(StateDegraded, fmt.Sprintf("engine %s respawn failed: %v", me.spec.NodeName, err))
				continue
			}

			me.mu.Lock()
			me.proc = newProc
			me.restartCount++
			rc := me.restartCount
			me.mu.Unlock()

			if o.callbacks.OnEngineRestarted != nil {
				o.callbacks.OnEngineRestarted(me.spec, rc, exitErr)
			}
		}
	}
}

func (o *Orchestrator) teardownAllEngines(ctx context.Context) {
	o.mu.Lock()
	snapshot := make([]*managedEngine, 0, len(o.engines))
	for _, me := range o.engines {
		snapshot = append(snapshot, me)
	}
	clear(o.engines)
	o.mu.Unlock()

	stopCtx := ctx
	if stopCtx == nil {
		stopCtx = context.Background()
	}
	for _, me := range snapshot {
		me.stop(stopCtx)
		o.ports.Release(me.spec.ListenPort)
	}
}

func (o *Orchestrator) setState(state TunnelState, detail string) {
	o.mu.Lock()
	o.state = state
	cb := o.callbacks.OnStateChanged
	o.mu.Unlock()
	if cb != nil {
		cb(state, detail)
	}
}
