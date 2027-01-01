package router

import (
	"context"
	"testing"
)

func TestDefaultRouterRuntimeLifecycle(t *testing.T) {
	rt := NewDefaultRuntime()
	if rt.IsRunning() {
		t.Fatalf("expected new runtime to be stopped")
	}

	validCfg := []byte(`{"outbounds":[{"type":"direct","tag":"direct"}],"route":{"final":"direct"}}`)
	if err := rt.Start(context.Background(), []byte(`{invalid`), 42); err == nil {
		t.Fatalf("expected invalid JSON config to fail")
	}
	if err := rt.Start(context.Background(), validCfg, 42); err != nil {
		t.Fatalf("Start failed: %v", err)
	}
	if !rt.IsRunning() {
		t.Fatalf("expected runtime to be running")
	}
	st := rt.Stats()
	if st.TUNFD != 42 || st.ConfigHash == "" || st.Backend == "" {
		t.Fatalf("unexpected stats: %+v", st)
	}

	reloadedCfg := []byte(`{"outbounds":[{"type":"block","tag":"block"}],"route":{"final":"block"}}`)
	if err := rt.Reload(context.Background(), reloadedCfg); err != nil {
		t.Fatalf("Reload failed: %v", err)
	}
	st2 := rt.Stats()
	if st2.ReloadCount != 1 || st2.ConfigHash == st.ConfigHash {
		t.Fatalf("expected reload count 1 and updated config hash, got %+v", st2)
	}

	if err := rt.Stop(); err != nil {
		t.Fatalf("Stop failed: %v", err)
	}
	if rt.IsRunning() {
		t.Fatalf("expected runtime to be stopped")
	}
}
