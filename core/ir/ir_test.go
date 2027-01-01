package ir

import (
	"encoding/base64"
	"encoding/json"
	"strings"
	"testing"
)

const sampleClashYAML = `
dns:
  enable: true
  enhanced-mode: fake-ip

proxies:
  - name: "Tokyo REALITY"
    type: vless
    server: jp.example.com
    port: 443
    uuid: 11111111-2222-3333-4444-555555555555
    network: tcp
    tls: true
    udp: true
    flow: xtls-rprx-vision
    servername: www.cloudflare.com
    client-fingerprint: chrome
    reality-opts:
      public-key: pubkey-demo-123
      short-id: abcd1234

  - name: "SG Hysteria2"
    type: hysteria2
    server: sg.example.com
    port: 8443
    password: hy2-secret-password
    sni: sg.example.com
    obfs: salamander
    obfs-password: obfs-secret-xyz
    up: "50 Mbps"
    down: "200 Mbps"

  - name: "Frankfurt AnyTLS"
    type: anytls
    server: de.example.com
    port: 443
    password: anytls-secret
    sni: de.example.com
    idle-session-check-interval: 30

  - name: "Osaka Mieru"
    type: mieru
    server: osaka.example.com
    port: 2024
    username: alice
    password: mieru-password
    transport: TCP
    multiplexing: MULTIPLEXING_HIGH

  - name: "US WireGuard"
    type: wireguard
    server: us.example.com
    port: 51820
    private-key: wg-priv-key
    public-key: wg-pub-key
    ip: 10.66.0.2/32
    udp: true

proxy-groups:
  - name: "Proxy"
    type: select
    proxies:
      - "Auto"
      - "Tokyo REALITY"
      - "SG Hysteria2"
      - "Frankfurt AnyTLS"
      - "DIRECT"

  - name: "Auto"
    type: url-test
    url: http://www.gstatic.com/generate_204
    interval: 300
    tolerance: 50
    proxies:
      - "Tokyo REALITY"
      - "SG Hysteria2"

rules:
  - "DOMAIN-REGEX,^[a-z0-9]{1,6}\\.openai\\.com$,Proxy"
  - "DOMAIN-SUFFIX,anthropic.com,Proxy"
  - "DOMAIN,api.github.com,Proxy"
  - "DOMAIN-KEYWORD,claude,Proxy"
  - "IP-CIDR,10.0.0.0/8,DIRECT,no-resolve"
  - "IP-CIDR6,fc00::/7,DIRECT,no-resolve"
  - "GEOIP,CN,DIRECT,no-resolve"
  - "GEOSITE,google,Proxy"
  - "DST-PORT,53,DIRECT"
  - "PROCESS-NAME,com.android.chrome,Proxy"
  - "NETWORK,udp,SG Hysteria2"
  - "MATCH,Proxy"
`

func TestParseClashYAML(t *testing.T) {
	prof, err := ParseClashYAML("prof-a", "Work Sub", sampleClashYAML)
	if err != nil {
		t.Fatalf("ParseClashYAML failed: %v", err)
	}
	if prof.ID != "prof-a" || prof.Name != "Work Sub" {
		t.Fatalf("unexpected profile metadata: %+v", prof)
	}
	if len(prof.Nodes) != 5 {
		t.Fatalf("expected 5 nodes, got %d", len(prof.Nodes))
	}

	// Verify VLESS REALITY + secret isolation + unknown param preservation
	vless := prof.Nodes[0]
	if vless.Protocol != ProtocolVLESS || vless.Engine != EngineInProcess {
		t.Fatalf("unexpected vless node: %+v", vless)
	}
	if vless.Secrets["uuid"] != "11111111-2222-3333-4444-555555555555" {
		t.Fatalf("vless uuid secret missing: %+v", vless.Secrets)
	}
	if _, leaked := vless.Params["uuid"]; leaked {
		t.Fatalf("secret uuid must not leak into Params")
	}
	if vless.Params["reality_public_key"] != "pubkey-demo-123" {
		t.Fatalf("expected reality_public_key preserved, got %v", vless.Params["reality_public_key"])
	}

	// Verify AnyTLS & Mieru automatically select out-of-process Track B engine
	anytls := prof.Nodes[2]
	if anytls.Protocol != ProtocolAnyTLS || anytls.Engine != EngineOutOfProcess || anytls.EngineBinary != "libanytls.so" {
		t.Fatalf("unexpected anytls node: %+v", anytls)
	}
	if anytls.Params["idle-session-check-interval"] != 30 {
		t.Fatalf("expected custom param preserved, got %v", anytls.Params["idle-session-check-interval"])
	}

	mieru := prof.Nodes[3]
	if mieru.Protocol != ProtocolMieru || mieru.Engine != EngineOutOfProcess || mieru.Secrets["username"] != "alice" {
		t.Fatalf("unexpected mieru node: %+v", mieru)
	}

	// Verify PolicyGroups
	if len(prof.PolicyGroups) != 2 {
		t.Fatalf("expected 2 policy groups, got %d", len(prof.PolicyGroups))
	}
	if prof.PolicyGroups[0].Type != PolicySelect || prof.PolicyGroups[0].Selected != "Auto" {
		t.Fatalf("unexpected select group: %+v", prof.PolicyGroups[0])
	}
	if prof.PolicyGroups[1].Type != PolicyURLTest || prof.PolicyGroups[1].Tolerance != 50 {
		t.Fatalf("unexpected url-test group: %+v", prof.PolicyGroups[1])
	}

	// Verify DOMAIN-REGEX with commas inside `{1,6}` parsed cleanly without splitting regex!
	if len(prof.Rules) != 12 {
		t.Fatalf("expected 12 rules, got %d", len(prof.Rules))
	}
	regexRule := prof.Rules[0]
	if regexRule.Type != RuleDomainRegex || regexRule.Value != `^[a-z0-9]{1,6}\.openai\.com$` || regexRule.Target != "Proxy" {
		t.Fatalf("comma-containing DOMAIN-REGEX parsed incorrectly: %+v", regexRule)
	}
	cidrRule := prof.Rules[4]
	if cidrRule.Type != RuleIPCIDR || !cidrRule.NoResolve || cidrRule.Target != "DIRECT" {
		t.Fatalf("IP-CIDR no-resolve parsed incorrectly: %+v", cidrRule)
	}
	matchRule := prof.Rules[11]
	if matchRule.Type != RuleMatch || matchRule.Target != "Proxy" {
		t.Fatalf("MATCH rule parsed incorrectly: %+v", matchRule)
	}
}

func TestParseNodeURI(t *testing.T) {
	sip002User := base64.RawURLEncoding.EncodeToString([]byte("2022-blake3-aes-128-gcm:ss-pass-123"))
	legacySS := base64.StdEncoding.EncodeToString([]byte("aes-256-gcm:legacy-pass@ss.legacy.example:8388"))

	cases := []struct {
		name      string
		uri       string
		wantProto ProtocolType
		wantHost  string
		wantPort  int
		wantEng   EngineKind
	}{
		{
			name:      "AnyTLS",
			uri:       "anytls://my-secret-pwd@anytls.example.com:443?sni=cdn.example.com&alpn=h2,http/1.1#Tokyo%20AnyTLS",
			wantProto: ProtocolAnyTLS,
			wantHost:  "anytls.example.com",
			wantPort:  443,
			wantEng:   EngineOutOfProcess,
		},
		{
			name:      "Mieru",
			uri:       "mieru://bob:secretpass@mieru.example.com:8443?transport=TCP&multiplexing=MULTIPLEXING_HIGH#Mieru-JP",
			wantProto: ProtocolMieru,
			wantHost:  "mieru.example.com",
			wantPort:  8443,
			wantEng:   EngineOutOfProcess,
		},
		{
			name:      "VLESS REALITY",
			uri:       "vless://11111111-2222-3333-4444-555555555555@reality.example.com:443?security=reality&sni=apple.com&fp=chrome&pbk=pub123&sid=ff00&flow=xtls-rprx-vision#REALITY",
			wantProto: ProtocolVLESS,
			wantHost:  "reality.example.com",
			wantPort:  443,
			wantEng:   EngineInProcess,
		},
		{
			name:      "VLESS XHTTP",
			uri:       "vless://11111111-2222-3333-4444-555555555555@xhttp.example.com:443?security=tls&type=xhttp&path=/api/v2&mode=packet-up#XHTTP",
			wantProto: ProtocolXrayXHTTP,
			wantHost:  "xhttp.example.com",
			wantPort:  443,
			wantEng:   EngineOutOfProcess,
		},
		{
			name:      "Hysteria2",
			uri:       "hysteria2://hy2pass@hy2.example.com:443?sni=hy2.example.com&obfs=salamander&obfs-password=obfspwd#HY2-SG",
			wantProto: ProtocolHysteria2,
			wantHost:  "hy2.example.com",
			wantPort:  443,
			wantEng:   EngineInProcess,
		},
		{
			name:      "HY2 short scheme + IPv6",
			uri:       "hy2://hy2pass@[2001:db8::1]:8443?insecure=1#HY2-IPv6",
			wantProto: ProtocolHysteria2,
			wantHost:  "2001:db8::1",
			wantPort:  8443,
			wantEng:   EngineInProcess,
		},
		{
			name:      "Shadowsocks SIP002",
			uri:       "ss://" + sip002User + "@ss.example.com:8388#SS-2022",
			wantProto: ProtocolShadowsocks,
			wantHost:  "ss.example.com",
			wantPort:  8388,
			wantEng:   EngineInProcess,
		},
		{
			name:      "Shadowsocks Legacy",
			uri:       "ss://" + legacySS + "#SS-Legacy",
			wantProto: ProtocolShadowsocks,
			wantHost:  "ss.legacy.example",
			wantPort:  8388,
			wantEng:   EngineInProcess,
		},
		{
			name:      "Trojan",
			uri:       "trojan://trojan-pwd@trojan.example.com:443?sni=trojan.example.com&type=ws&path=/ws#Trojan-HK",
			wantProto: ProtocolTrojan,
			wantHost:  "trojan.example.com",
			wantPort:  443,
			wantEng:   EngineInProcess,
		},
		{
			name:      "NaiveProxy",
			uri:       "naive://alice:naivepwd@naive.example.com:443?proto=https&padding=true#Naive-UK",
			wantProto: ProtocolNaive,
			wantHost:  "naive.example.com",
			wantPort:  443,
			wantEng:   EngineOutOfProcess,
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			node, err := ParseNodeURI(tc.uri)
			if err != nil {
				t.Fatalf("ParseNodeURI(%q) error: %v", tc.uri, err)
			}
			if node.Protocol != tc.wantProto {
				t.Errorf("protocol got %s, want %s", node.Protocol, tc.wantProto)
			}
			if node.Server != tc.wantHost || node.Port != tc.wantPort {
				t.Errorf("host:port got %s:%d, want %s:%d", node.Server, node.Port, tc.wantHost, tc.wantPort)
			}
			if node.Engine != tc.wantEng {
				t.Errorf("engine got %s, want %s", node.Engine, tc.wantEng)
			}
			if node.Source != NodeSourceVault {
				t.Errorf("expected Vault source, got %s", node.Source)
			}
		})
	}

	if _, err := ParseNodeURI("unsupported://host:443"); err == nil {
		t.Fatalf("expected error for unsupported scheme")
	}
}

func TestMultiYAMLOverlayIsolationAndRefreshPersistence(t *testing.T) {
	store := NewProfileStore()

	profA, err := ParseClashYAML("profile-a", "Airport A", sampleClashYAML)
	if err != nil {
		t.Fatalf("parse A: %v", err)
	}
	profB, err := ParseClashYAML("profile-b", "Airport B", `
proxies:
  - name: "B-Node"
    type: trojan
    server: b.example.com
    port: 443
    password: secret
proxy-groups:
  - name: "Proxy"
    type: select
    proxies: ["B-Node", "DIRECT"]
rules:
  - "MATCH,Proxy"
`)
	if err != nil {
		t.Fatalf("parse B: %v", err)
	}

	store.UpsertProfile(profA)
	store.UpsertProfile(profB)

	// Add self-built AnyTLS Vault node and inject ONLY into Profile A.
	vaultNode, err := ParseNodeURI("anytls://vault-pass@vault.example.com:443#MySelfBuiltAnyTLS")
	if err != nil {
		t.Fatalf("parse vault node: %v", err)
	}
	store.UpsertVaultNode(*vaultNode)
	if err := store.InjectVaultNode("profile-a", vaultNode.ID, "Proxy"); err != nil {
		t.Fatalf("InjectVaultNode failed: %v", err)
	}

	// Add an Overlay rule ONLY to Profile A.
	store.AddOverlayRule("profile-a", RoutingRule{
		Type:    RuleDomainRegex,
		Value:   `^internal-[0-9]+\.corp\.example$`,
		Target:  "MySelfBuiltAnyTLS",
		Enabled: true,
	})

	// Profile A sees injected Vault node & Overlay rule.
	evalA, err := NewStoreRuleEvaluator(store, "profile-a", "DIRECT")
	if err != nil {
		t.Fatalf("evalA: %v", err)
	}
	resA := evalA.Evaluate(MatchRequest{Domain: "internal-42.corp.example"})
	if !resA.Matched || resA.Target != "MySelfBuiltAnyTLS" || resA.Scope != ScopeOverlay {
		t.Fatalf("expected Profile A overlay match, got %+v", resA)
	}

	// Profile B MUST NOT see Profile A's overlay rule or injected Vault node.
	evalB, err := NewStoreRuleEvaluator(store, "profile-b", "DIRECT")
	if err != nil {
		t.Fatalf("evalB: %v", err)
	}
	resB := evalB.Evaluate(MatchRequest{Domain: "internal-42.corp.example"})
	if resB.Target == "MySelfBuiltAnyTLS" || resB.Scope == ScopeOverlay {
		t.Fatalf("Profile A overlay leaked into Profile B: %+v", resB)
	}
	nodesB := store.EffectiveNodes("profile-b")
	for _, n := range nodesB {
		if n.Name == "MySelfBuiltAnyTLS" {
			t.Fatalf("Profile A injected Vault node leaked into Profile B")
		}
	}

	// Simulate subscription refresh of Profile A: Overlay MUST survive!
	refreshedA, err := ParseClashYAML("profile-a", "Airport A (Refreshed)", sampleClashYAML)
	if err != nil {
		t.Fatalf("reparse A: %v", err)
	}
	store.UpsertProfile(refreshedA)

	groupsA := store.EffectivePolicyGroups("profile-a")
	if len(groupsA) == 0 || groupsA[0].Proxies[0] != "MySelfBuiltAnyTLS" {
		t.Fatalf("injected Vault node did not survive Profile A subscription refresh: %+v", groupsA)
	}
	evalAAfter, _ := NewStoreRuleEvaluator(store, "profile-a", "DIRECT")
	resAfter := evalAAfter.Evaluate(MatchRequest{Domain: "internal-99.corp.example"})
	if !resAfter.Matched || resAfter.Target != "MySelfBuiltAnyTLS" {
		t.Fatalf("overlay rule did not survive Profile A refresh: %+v", resAfter)
	}
}

func TestRuleEvaluatorRegexCIDRAndAllRuleTypes(t *testing.T) {
	if v := ValidateRegex(`^[a-z]+\.openai\.com$`); !v.Valid {
		t.Fatalf("expected valid regex, got error: %s", v.Error)
	}
	if v := ValidateRegex(`[unclosed`); v.Valid || v.Error == "" {
		t.Fatalf("expected invalid regex error, got %+v", v)
	}
	if v := TestRegex(`^api[0-9]+\.example\.com$`, "api7.example.com"); !v.Valid || !v.Matched {
		t.Fatalf("expected regex match, got %+v", v)
	}

	rules := []RoutingRule{
		{ID: "r1", Type: RuleDomainRegex, Value: `^(chat|api)-[0-9]{1,3}\.openai\.com$`, Target: "AI-Proxy", Enabled: true, Scope: ScopeOverlay},
		{ID: "r2", Type: RuleDomainSuffix, Value: "openai.com", Target: "Proxy", Enabled: true, Scope: ScopeYAML},
		{ID: "r3", Type: RuleDomain, Value: "exact.example.org", Target: "ExactTarget", Enabled: true, Scope: ScopeYAML},
		{ID: "r4", Type: RuleDomainKeyword, Value: "gemini", Target: "GoogleAI", Enabled: true, Scope: ScopeYAML},
		{ID: "r5", Type: RuleIPCIDR, Value: "10.0.0.0/8", Target: "DIRECT", NoResolve: true, Enabled: true, Scope: ScopeYAML},
		{ID: "r6", Type: RuleIPCIDR, Value: "2001:db8::/32", Target: "IPv6Direct", NoResolve: true, Enabled: true, Scope: ScopeYAML},
		{ID: "r7", Type: RuleDstPort, Value: "8000-8080", Target: "DevProxy", Enabled: true, Scope: ScopeYAML},
		{ID: "r8", Type: RuleProcessName, Value: "com.android.vending", Target: "PlayStore", Enabled: true, Scope: ScopeYAML},
		{ID: "r9", Type: RuleNetwork, Value: "udp", Target: "QUIC-Node", Enabled: true, Scope: ScopeYAML},
		{ID: "r10", Type: RuleGeoSite, Value: "youtube", Target: "Streaming", Enabled: true, Scope: ScopeYAML},
		{ID: "r11", Type: RuleGeoIP, Value: "CN", Target: "DIRECT", NoResolve: true, Enabled: true, Scope: ScopeYAML},
	}

	eval, err := NewRuleEvaluator(rules, "FALLBACK")
	if err != nil {
		t.Fatalf("NewRuleEvaluator failed: %v", err)
	}

	tests := []struct {
		name       string
		req        MatchRequest
		wantTarget string
	}{
		{"DOMAIN-REGEX wins over suffix", MatchRequest{Domain: "chat-12.openai.com"}, "AI-Proxy"},
		{"DOMAIN-SUFFIX boundary match", MatchRequest{Domain: "docs.openai.com"}, "Proxy"},
		{"DOMAIN-SUFFIX must not match fake suffix", MatchRequest{Domain: "fakeopenai.com"}, "FALLBACK"},
		{"DOMAIN exact", MatchRequest{Domain: "exact.example.org"}, "ExactTarget"},
		{"DOMAIN-KEYWORD", MatchRequest{Domain: "aistudio.gemini.google.com"}, "GoogleAI"},
		{"IP-CIDR IPv4", MatchRequest{IP: "10.24.1.9"}, "DIRECT"},
		{"IP-CIDR IPv6", MatchRequest{IP: "2001:db8:abcd::42"}, "IPv6Direct"},
		{"DST-PORT range", MatchRequest{Domain: "foo.test", Port: 8042}, "DevProxy"},
		{"PROCESS-NAME", MatchRequest{Domain: "foo.test", ProcessName: "com.android.vending"}, "PlayStore"},
		{"NETWORK udp", MatchRequest{Domain: "foo.test", Network: "udp"}, "QUIC-Node"},
		{"GEOSITE", MatchRequest{GeoSite: "youtube"}, "Streaming"},
		{"GEOIP", MatchRequest{GeoIP: "CN"}, "DIRECT"},
	}

	for _, tc := range tests {
		t.Run(tc.name, func(t *testing.T) {
			res := eval.Evaluate(tc.req)
			if res.Target != tc.wantTarget {
				t.Errorf("Evaluate(%+v) target = %q, want %q (reason: %s)", tc.req, res.Target, tc.wantTarget, res.Reason)
			}
		})
	}
}

func TestCompilePlanL4AndL5(t *testing.T) {
	store := NewProfileStore()
	prof, err := ParseClashYAML("prof-main", "Main", sampleClashYAML)
	if err != nil {
		t.Fatalf("parse yaml: %v", err)
	}
	store.UpsertProfile(prof)
	store.ActiveProfileID = "prof-main"

	allocatedPorts := []int{31001, 31002, 31003}
	idx := 0
	plan, err := CompilePlan(store, CompileOptions{
		MixedListenPort: 2080,
		EnableFakeIP:    true,
		PortAllocator: func() (int, error) {
			p := allocatedPorts[idx]
			idx++
			return p, nil
		},
	})
	if err != nil {
		t.Fatalf("CompilePlan failed: %v", err)
	}

	// Frankfurt AnyTLS + Osaka Mieru should emit 2 L5 EngineSpecs on ports 31001 and 31002.
	if len(plan.EngineSpecs) != 2 {
		t.Fatalf("expected 2 L5 engine specs (AnyTLS + Mieru), got %d", len(plan.EngineSpecs))
	}
	if plan.EngineSpecs[0].ListenPort != 31001 || plan.EngineSpecs[0].BinaryName != "libanytls.so" {
		t.Fatalf("unexpected spec[0]: %+v", plan.EngineSpecs[0])
	}
	if plan.EngineSpecs[1].ListenPort != 31002 || plan.EngineSpecs[1].BinaryName != "libmieru.so" {
		t.Fatalf("unexpected spec[1]: %+v", plan.EngineSpecs[1])
	}

	// Verify compiled sing-box JSON is valid and wires L5 nodes to local SOCKS5 outbounds.
	var parsed map[string]any
	if err := json.Unmarshal([]byte(plan.RouterConfigJSON), &parsed); err != nil {
		t.Fatalf("compiled RouterConfigJSON invalid JSON: %v", err)
	}
	outbounds, ok := parsed["outbounds"].([]any)
	if !ok || len(outbounds) == 0 {
		t.Fatalf("compiled config missing outbounds")
	}
	foundAnyTLSSocks := false
	for _, raw := range outbounds {
		ob := raw.(map[string]any)
		if ob["tag"] == "Frankfurt AnyTLS" {
			if ob["type"] != "socks" || ob["server"] != "127.0.0.1" || int(ob["server_port"].(float64)) != 31001 {
				t.Fatalf("expected Frankfurt AnyTLS compiled to local socks5:31001, got %+v", ob)
			}
			foundAnyTLSSocks = true
		}
	}
	if !foundAnyTLSSocks {
		t.Fatalf("Frankfurt AnyTLS socks outbound not found in router JSON")
	}

	if !strings.Contains(plan.RouterConfigJSON, `"domain_regex"`) {
		t.Fatalf("compiled router JSON missing domain_regex rule")
	}
}
