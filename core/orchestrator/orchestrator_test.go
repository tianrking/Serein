package orchestrator

import (
	"context"
	"errors"
	"net"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/w0x7ce/serein/core/ir"
)

type fakeEngineProc struct {
	pid      int
	spec     ir.EngineSpec
	doneCh   chan error
	stopOnce sync.Once
	stopped  atomic.Bool
}

func (p *fakeEngineProc) PID() int            { return p.pid }
func (p *fakeEngineProc) Spec() ir.EngineSpec { return p.spec }
func (p *fakeEngineProc) Wait() <-chan error  { return p.doneCh }

func (p *fakeEngineProc) Stop(ctx context.Context) error {
	p.stopOnce.Do(func() {
		p.stopped.Store(true)
		p.doneCh <- nil
		close(p.doneCh)
	})
	return nil
}

func (p *fakeEngineProc) crash(err error) {
	p.stopOnce.Do(func() {
		p.doneCh <- err
		close(p.doneCh)
	})
}

type fakeEngineRunner struct {
	mu      sync.Mutex
	nextPID int
	spawned []*fakeEngineProc
}

func (r *fakeEngineRunner) Spawn(ctx context.Context, spec ir.EngineSpec) (EngineProcess, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.nextPID++
	p := &fakeEngineProc{
		pid:    1000 + r.nextPID,
		spec:   spec,
		doneCh: make(chan error, 1),
	}
	r.spawned = append(r.spawned, p)
	return p, nil
}

func (r *fakeEngineRunner) allSpawned() []*fakeEngineProc {
	r.mu.Lock()
	defer r.mu.Unlock()
	out := make([]*fakeEngineProc, len(r.spawned))
	copy(out, r.spawned)
	return out
}

func TestOrchestratorLazySpawnAndHotSwapTeardown(t *testing.T) {
	runner := &fakeEngineRunner{}
	orch := NewOrchestrator(Config{
		Runner:          runner,
		WatchdogBackoff: 50 * time.Millisecond,
	})

	// 1. Idle state must have 0 engines spawned.
	if orch.State() != StateIdle || orch.RunningEngineCount() != 0 {
		t.Fatalf("expected idle with 0 engines, got state=%s engines=%d", orch.State(), orch.RunningEngineCount())
	}

	store := ir.NewProfileStore()
	vlessNode, _ := ir.ParseNodeURI("vless://11111111-2222-3333-4444-555555555555@vless.example.com:443?security=reality&sni=apple.com#VLESS-Node")
	anytlsNode, _ := ir.ParseNodeURI("anytls://secret@anytls.example.com:443#AnyTLS-Node")
	mieruNode, _ := ir.ParseNodeURI("mieru://bob:secret@mieru.example.com:2024#Mieru-Node")
	store.UpsertVaultNode(*vlessNode)
	store.UpsertVaultNode(*anytlsNode)
	store.UpsertVaultNode(*mieruNode)

	// 2. Starting with in-process VLESS node must spawn 0 external L5 engines!
	store.ActiveProfileID = "vault"
	store.ActiveNodeID = vlessNode.ID
	if _, err := orch.Start(context.Background(), store, ir.DefaultCompileOptions(), 10); err != nil {
		t.Fatalf("Start VLESS failed: %v", err)
	}
	if orch.RunningEngineCount() != 0 || len(runner.allSpawned()) != 0 {
		t.Fatalf("in-process VLESS should spawn 0 external engines, got running=%d total=%d", orch.RunningEngineCount(), len(runner.allSpawned()))
	}

	// 3. Hot-swap to AnyTLS spawns exactly 1 L5 engine (`libanytls.so`).
	store.ActiveNodeID = anytlsNode.ID
	if _, err := orch.HotSwap(context.Background(), store, ir.DefaultCompileOptions()); err != nil {
		t.Fatalf("HotSwap to AnyTLS failed: %v", err)
	}
	if orch.RunningEngineCount() != 1 {
		t.Fatalf("expected 1 running engine for AnyTLS, got %d", orch.RunningEngineCount())
	}
	spawned := runner.allSpawned()
	firstAnyTLS := spawned[0]
	if firstAnyTLS.spec.BinaryName != "libanytls.so" {
		t.Fatalf("expected libanytls.so, got %s", firstAnyTLS.spec.BinaryName)
	}

	// 4. Hot-swap to Mieru MUST tear down AnyTLS cleanly and spawn Mieru.
	store.ActiveNodeID = mieruNode.ID
	if _, err := orch.HotSwap(context.Background(), store, ir.DefaultCompileOptions()); err != nil {
		t.Fatalf("HotSwap to Mieru failed: %v", err)
	}
	if !firstAnyTLS.stopped.Load() {
		t.Fatalf("previous AnyTLS engine was not torn down during HotSwap")
	}
	if orch.RunningEngineCount() != 1 {
		t.Fatalf("expected 1 running engine for Mieru, got %d", orch.RunningEngineCount())
	}
	spawned = runner.allSpawned()
	if len(spawned) != 2 || spawned[1].spec.BinaryName != "libmieru.so" {
		t.Fatalf("expected second spawned engine to be libmieru.so, got %+v", spawned)
	}

	// 5. Stop cleanly tears down Mieru and returns to Idle with 0 engines.
	if err := orch.Stop(context.Background()); err != nil {
		t.Fatalf("Stop failed: %v", err)
	}
	if !spawned[1].stopped.Load() || orch.RunningEngineCount() != 0 || orch.State() != StateIdle {
		t.Fatalf("Stop did not cleanly shut down Mieru engine")
	}
}

func TestOrchestratorWatchdogCrashRecovery(t *testing.T) {
	runner := &fakeEngineRunner{}
	restartedCh := make(chan int, 2)

	orch := NewOrchestrator(Config{
		Runner:          runner,
		WatchdogBackoff: 60 * time.Millisecond,
		Callbacks: Callbacks{
			OnEngineRestarted: func(spec ir.EngineSpec, restartCount int, err error) {
				restartedCh <- restartCount
			},
		},
	})
	defer func() { _ = orch.Stop(context.Background()) }()

	store := ir.NewProfileStore()
	anytlsNode, _ := ir.ParseNodeURI("anytls://secret@anytls.example.com:443#AnyTLS-Watchdog")
	store.UpsertVaultNode(*anytlsNode)
	store.ActiveProfileID = "vault"
	store.ActiveNodeID = anytlsNode.ID

	if _, err := orch.Start(context.Background(), store, ir.DefaultCompileOptions(), 12); err != nil {
		t.Fatalf("Start failed: %v", err)
	}

	initialProc := runner.allSpawned()[0]
	// Simulate Android OEM OOM killer terminating the L5 engine unexpectedly.
	initialProc.crash(errors.New("SIGKILL by OEM"))

	select {
	case rc := <-restartedCh:
		if rc != 1 {
			t.Fatalf("expected restartCount=1, got %d", rc)
		}
	case <-time.After(2 * time.Second):
		t.Fatalf("timed out waiting for Watchdog to respawn crashed L5 engine")
	}

	stats := orch.Stats()
	if len(stats.RunningEngines) != 1 || stats.RunningEngines[0].RestartCount != 1 {
		t.Fatalf("unexpected engine stats after watchdog recovery: %+v", stats.RunningEngines)
	}
	if stats.RunningEngines[0].ListenPort != initialProc.spec.ListenPort {
		t.Fatalf("watchdog respawn must preserve loopback port %d, got %d", initialProc.spec.ListenPort, stats.RunningEngines[0].ListenPort)
	}
}

func TestOrchestratorAutoFallbackOnUDPLoss(t *testing.T) {
	runner := &fakeEngineRunner{}
	var fbFrom, fbTo string
	var fbMu sync.Mutex

	orch := NewOrchestrator(Config{
		Runner:          runner,
		WatchdogBackoff: 50 * time.Millisecond,
		AutoFallback: AutoFallbackConfig{
			Enabled:              true,
			UDPLossThreshold:     0.15,
			ConsecutiveThreshold: 2,
		},
		Callbacks: Callbacks{
			OnFallbackTriggered: func(fromNodeID, toNodeID, reason string) {
				fbMu.Lock()
				fbFrom, fbTo = fromNodeID, toNodeID
				fbMu.Unlock()
			},
		},
	})
	defer func() { _ = orch.Stop(context.Background()) }()

	store := ir.NewProfileStore()
	anytlsNode, _ := ir.ParseNodeURI("anytls://secret@fallback.example.com:443#AnyTLS-Fallback")
	hy2Node, _ := ir.ParseNodeURI("hysteria2://secret@hy2.example.com:443#HY2-Primary")
	hy2Node.FallbackNodeID = anytlsNode.ID

	store.UpsertVaultNode(*anytlsNode)
	store.UpsertVaultNode(*hy2Node)
	store.ActiveProfileID = "vault"
	store.ActiveNodeID = hy2Node.ID

	if _, err := orch.Start(context.Background(), store, ir.DefaultCompileOptions(), 15); err != nil {
		t.Fatalf("Start failed: %v", err)
	}
	if orch.RunningEngineCount() != 0 {
		t.Fatalf("HY2 primary runs in-process; expected 0 external engines initially")
	}

	// 1st high-loss report should NOT trigger yet (ConsecutiveThreshold=2).
	switched, _, err := orch.ReportNetworkMetrics(context.Background(), hy2Node.ID, 0.25, 180)
	if err != nil || switched {
		t.Fatalf("expected no switch on 1st high-loss report, got switched=%v err=%v", switched, err)
	}

	// 2nd consecutive high-loss report MUST trigger Auto-Fallback to AnyTLS!
	switched, targetID, err := orch.ReportNetworkMetrics(context.Background(), hy2Node.ID, 0.32, 220)
	if err != nil || !switched || targetID != anytlsNode.ID {
		t.Fatalf("expected auto-fallback to %s, got switched=%v target=%s err=%v", anytlsNode.ID, switched, targetID, err)
	}

	if orch.RunningEngineCount() != 1 {
		t.Fatalf("expected AnyTLS L5 engine spawned after fallback, got %d", orch.RunningEngineCount())
	}
	fbMu.Lock()
	defer fbMu.Unlock()
	if fbFrom != hy2Node.ID || fbTo != anytlsNode.ID {
		t.Fatalf("callback mismatch: from=%s to=%s", fbFrom, fbTo)
	}
	if orch.Stats().FallbackCount != 1 {
		t.Fatalf("expected FallbackCount=1, got %d", orch.Stats().FallbackCount)
	}
}

func TestConcurrentTCPProber(t *testing.T) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen failed: %v", err)
	}
	defer ln.Close()

	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			_ = c.Close()
		}
	}()

	reachablePort := ln.Addr().(*net.TCPAddr).Port
	// Pick an unused closed port for unreachable check.
	closedLn, _ := net.Listen("tcp", "127.0.0.1:0")
	unreachablePort := closedLn.Addr().(*net.TCPAddr).Port
	_ = closedLn.Close()

	nodes := []ir.Node{
		{ID: "n1", Name: "LocalOpen", Server: "127.0.0.1", Port: reachablePort},
		{ID: "n2", Name: "LocalClosed", Server: "127.0.0.1", Port: unreachablePort},
	}

	results := ProbeBatch(context.Background(), nodes, 4, 500*time.Millisecond)
	if len(results) != 2 {
		t.Fatalf("expected 2 results, got %d", len(results))
	}
	if !results[0].Reachable || results[0].LatencyMs < 1 {
		t.Fatalf("expected n1 reachable with >=1ms latency, got %+v", results[0])
	}
	if results[1].Reachable {
		t.Fatalf("expected n2 unreachable, got %+v", results[1])
	}
}
