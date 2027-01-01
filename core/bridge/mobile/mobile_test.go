package mobile

import (
	"encoding/json"
	"sync"
	"testing"

	"github.com/w0x7ce/serein/core/ir"
)

type mockPlatform struct {
	mu          sync.Mutex
	states      []string
	tunOpened   bool
	tunClosed   bool
	fallbackHit bool
}

func (m *mockPlatform) ProtectSocket(fd int32) bool { return true }
func (m *mockPlatform) OpenTUN(configJSON string) (int32, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.tunOpened = true
	return 77, nil
}
func (m *mockPlatform) CloseTUN(fd int32) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.tunClosed = true
	return nil
}
func (m *mockPlatform) OnStateChanged(state, detail string) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.states = append(m.states, state)
}
func (m *mockPlatform) OnFallbackTriggered(fromNodeID, toNodeID, reason string) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.fallbackHit = true
}
func (m *mockPlatform) NativeLibDir() string { return "" }
func (m *mockPlatform) WorkingDir() string   { return "" }

func TestSereinCoreMobileBridgeEndToEnd(t *testing.T) {
	platform := &mockPlatform{}
	core := NewSereinCore(platform)

	// 1. Schemas JSON
	schemasRaw := core.GetSchemasJSON()
	if schemasRaw == "" || !json.Valid([]byte(schemasRaw)) {
		t.Fatalf("GetSchemasJSON returned invalid JSON")
	}

	// 2. ValidateRegexJSON
	rxRaw := core.ValidateRegexJSON(`^api-[0-9]+\.openai\.com$`, "api-42.openai.com")
	var rx ir.RegexValidation
	if err := json.Unmarshal([]byte(rxRaw), &rx); err != nil || !rx.Valid || !rx.Matched {
		t.Fatalf("ValidateRegexJSON unexpected result: %s", rxRaw)
	}

	// 3. ParseNodeURIJSON
	nodeRaw, err := core.ParseNodeURIJSON("vless://11111111-2222-3333-4444-555555555555@edge.example.com:443?security=reality&sni=apple.com#DemoVLESS")
	if err != nil {
		t.Fatalf("ParseNodeURIJSON failed: %v", err)
	}
	var node ir.Node
	if err := json.Unmarshal([]byte(nodeRaw), &node); err != nil || node.Name != "DemoVLESS" {
		t.Fatalf("unexpected parsed node: %s", nodeRaw)
	}

	// 4. ParseClashYAMLJSON + TestDomainRuleJSON
	profRaw, err := core.ParseClashYAMLJSON("p1", "Demo", `
proxies:
  - name: "Edge-1"
    type: trojan
    server: edge1.example.com
    port: 443
    password: secret
proxy-groups:
  - name: "Proxy"
    type: select
    proxies: ["Edge-1", "DIRECT"]
rules:
  - "DOMAIN-SUFFIX,example.com,Proxy"
  - "MATCH,DIRECT"
`)
	if err != nil {
		t.Fatalf("ParseClashYAMLJSON failed: %v", err)
	}

	overlayRaw := `{"profile_id":"p1","rules":[{"id":"ov1","type":"DOMAIN-REGEX","value":"^vip\\.example\\.com$","target":"DIRECT","enabled":true}]}`
	resRaw, err := core.TestDomainRuleJSON(profRaw, overlayRaw, "", `{"domain":"vip.example.com"}`)
	if err != nil {
		t.Fatalf("TestDomainRuleJSON failed: %v", err)
	}
	var matchRes ir.MatchResult
	if err := json.Unmarshal([]byte(resRaw), &matchRes); err != nil || matchRes.Target != "DIRECT" || matchRes.Scope != ir.ScopeOverlay {
		t.Fatalf("unexpected rule test result: %s", resRaw)
	}

	// 5. Start -> HotReload -> Stats -> LiveConnections -> Stop
	store := ir.NewProfileStore()
	store.UpsertVaultNode(node)
	store.ActiveProfileID = "vault"
	store.ActiveNodeID = node.ID

	payloadBytes, _ := json.Marshal(StartPayload{
		Store:   store,
		Options: ir.DefaultCompileOptions(),
	})
	if err := core.Start(string(payloadBytes)); err != nil {
		t.Fatalf("Start failed: %v", err)
	}
	if core.GetState() != "running" {
		t.Fatalf("expected running state, got %s", core.GetState())
	}
	if err := core.HotReload(string(payloadBytes)); err != nil {
		t.Fatalf("HotReload failed: %v", err)
	}
	if !json.Valid([]byte(core.GetStatsJSON())) {
		t.Fatalf("GetStatsJSON invalid JSON")
	}
	if !json.Valid([]byte(core.GetLiveConnectionsJSON())) {
		t.Fatalf("GetLiveConnectionsJSON invalid JSON")
	}
	if err := core.Stop(); err != nil {
		t.Fatalf("Stop failed: %v", err)
	}
	if core.GetState() != "idle" || !platform.tunOpened || !platform.tunClosed {
		t.Fatalf("expected clean Stop and TUN lifecycle, state=%s opened=%v closed=%v", core.GetState(), platform.tunOpened, platform.tunClosed)
	}
}

func TestPackageLevelBridgeEntrypoints(t *testing.T) {
	if Version() == "" {
		t.Fatalf("Version() must not be empty")
	}
	if SupportsTUN() {
		t.Fatalf("expected SupportsTUN() to be false without a registered real sing-box factory")
	}
	if err := Start(12, `{"inbounds":[]}`); err == nil {
		t.Fatalf("expected Start() to return error when no real sing-box TUN backend is registered")
	}
	if err := Stop(); err != nil {
		t.Fatalf("expected Stop() to be a safe no-op when idle, got: %v", err)
	}
}
