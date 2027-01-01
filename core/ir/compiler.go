package ir

import (
	"encoding/json"
	"fmt"
	"strings"
	"time"
)

// CompileOptions configures L2 -> L4/L5 plan compilation.
type CompileOptions struct {
	ProfileID        string             `json:"profile_id,omitempty"`
	ActiveNodeID     string             `json:"active_node_id,omitempty"`
	MixedListenPort  int                `json:"mixed_listen_port,omitempty"`
	EnableFakeIP     bool               `json:"enable_fake_ip"`
	FakeIPv4Range    string             `json:"fake_ipv4_range,omitempty"`
	FakeIPv6Range    string             `json:"fake_ipv6_range,omitempty"`
	RemoteDNS        string             `json:"remote_dns,omitempty"`
	DirectDNS        string             `json:"direct_dns,omitempty"`
	TUNInterfaceName string             `json:"tun_interface_name,omitempty"`
	MTU              int                `json:"mtu,omitempty"`
	StrictRoute      bool               `json:"strict_route"`
	PortAllocator    func() (int, error) `json:"-"`
}

// DefaultCompileOptions returns production-grade defaults for Android / desktop L4 router config.
func DefaultCompileOptions() CompileOptions {
	return CompileOptions{
		MixedListenPort:  2080,
		EnableFakeIP:     true,
		FakeIPv4Range:    "198.18.0.0/15",
		FakeIPv6Range:    "fc00::/18",
		RemoteDNS:        "https://1.1.1.1/dns-query",
		DirectDNS:        "https://223.5.5.5/dns-query",
		TUNInterfaceName: "serein-tun0",
		MTU:              9000,
		StrictRoute:      true,
	}
}

// CompilePlan compiles the active Profile, its strictly isolated Overlay, global rules,
// and injected Vault nodes into:
//  1. A sing-box-compatible L4 router JSON configuration (where Track B out-of-process L5
//     protocols are wired cleanly to local loopback SOCKS5 outbounds on allocated ports), and
//  2. The list of L5 EngineSpecs required to run any referenced out-of-process engines.
func CompilePlan(store *ProfileStore, opts CompileOptions) (*CompiledPlan, error) {
	if store == nil {
		return nil, fmt.Errorf("profile store is nil")
	}

	defaults := DefaultCompileOptions()
	if opts.MixedListenPort <= 0 {
		opts.MixedListenPort = defaults.MixedListenPort
	}
	if opts.FakeIPv4Range == "" {
		opts.FakeIPv4Range = defaults.FakeIPv4Range
	}
	if opts.FakeIPv6Range == "" {
		opts.FakeIPv6Range = defaults.FakeIPv6Range
	}
	if opts.RemoteDNS == "" {
		opts.RemoteDNS = defaults.RemoteDNS
	}
	if opts.DirectDNS == "" {
		opts.DirectDNS = defaults.DirectDNS
	}
	if opts.TUNInterfaceName == "" {
		opts.TUNInterfaceName = defaults.TUNInterfaceName
	}
	if opts.MTU <= 0 {
		opts.MTU = defaults.MTU
	}

	nextPort := 20810
	allocPort := opts.PortAllocator
	if allocPort == nil {
		allocPort = func() (int, error) {
			p := nextPort
			nextPort++
			return p, nil
		}
	}

	profileID := opts.ProfileID
	if profileID == "" {
		profileID = store.ActiveProfileID
	}
	activeNodeID := opts.ActiveNodeID
	if activeNodeID == "" {
		activeNodeID = store.ActiveNodeID
	}

	nodes := store.EffectiveNodes(profileID)
	groups := store.EffectivePolicyGroups(profileID)
	rules := store.EffectiveRules(profileID)

	if len(nodes) == 0 {
		return nil, fmt.Errorf("no nodes available to compile for profile %q", profileID)
	}

	var warnings []string
	outbounds := make([]map[string]any, 0, len(nodes)+len(groups)+4)
	engineSpecs := make([]EngineSpec, 0)
	nodeTagByID := make(map[string]string, len(nodes))
	availableTags := map[string]struct{}{
		"DIRECT": {},
		"REJECT": {},
		"direct": {},
		"block":  {},
	}

	// Determine whether we should lazily compile EngineSpecs only for the active node
	// (Vault mode) or for referenced L5 nodes.
	isVaultMode := profileID == "" || profileID == "vault"
	var selectedVaultNode *Node
	if isVaultMode {
		for i := range nodes {
			if nodes[i].ID == activeNodeID {
				selectedVaultNode = &nodes[i]
				break
			}
		}
		if selectedVaultNode == nil {
			selectedVaultNode = &nodes[0]
			activeNodeID = selectedVaultNode.ID
		}
	}

	// Compile nodes into L4 outbounds (+ L5 EngineSpecs for out-of-process protocols).
	for _, n := range nodes {
		nodeTagByID[n.ID] = n.Name
		availableTags[n.Name] = struct{}{}

		// In Pure Vault mode, lazily emit an EngineSpec ONLY for the active node so
		// idle Vault nodes consume 0 ports and 0 processes.
		shouldEmitEngine := n.Engine == EngineOutOfProcess && (!isVaultMode || n.ID == activeNodeID)
		if n.Engine == EngineOutOfProcess {
			if shouldEmitEngine {
				port, err := allocPort()
				if err != nil {
					return nil, fmt.Errorf("failed to allocate loopback port for %q: %w", n.Name, err)
				}
				spec, err := buildEngineSpec(n, port)
				if err != nil {
					return nil, fmt.Errorf("failed to build L5 engine spec for %q: %w", n.Name, err)
				}
				engineSpecs = append(engineSpecs, spec)
				outbounds = append(outbounds, map[string]any{
					"type":        "socks",
					"tag":         n.Name,
					"server":      spec.ListenHost,
					"server_port": spec.ListenPort,
					"version":     "5",
					"udp_over_tcp": map[string]any{
						"enabled": false,
					},
				})
			} else {
				// Non-active out-of-process Vault node gets a placeholder tag without spawning an engine.
				outbounds = append(outbounds, map[string]any{
					"type": "block",
					"tag":  n.Name,
				})
			}
			continue
		}

		ob, warn := buildInProcessOutbound(n)
		if warn != "" {
			warnings = append(warnings, warn)
		}
		outbounds = append(outbounds, ob)
	}

	// Compile policy groups into sing-box selector / urltest outbounds.
	for _, g := range groups {
		availableTags[g.Name] = struct{}{}
	}
	for _, g := range groups {
		members := make([]string, 0, len(g.Proxies))
		for _, m := range g.Proxies {
			mapped := normalizeOutboundTag(m)
			if _, ok := availableTags[mapped]; ok {
				members = append(members, mapped)
			}
		}
		if len(members) == 0 {
			members = []string{"direct"}
			warnings = append(warnings, fmt.Sprintf("policy group %q had no resolvable members; defaulted to direct", g.Name))
		}
		switch g.Type {
		case PolicyURLTest, PolicyFallback:
			ob := map[string]any{
				"type":      "urltest",
				"tag":       g.Name,
				"outbounds": members,
			}
			if g.URL != "" {
				ob["url"] = g.URL
			}
			if g.Interval > 0 {
				ob["interval"] = fmt.Sprintf("%ds", g.Interval)
			}
			if g.Tolerance > 0 {
				ob["tolerance"] = g.Tolerance
			}
			outbounds = append(outbounds, ob)
		default:
			sel := normalizeOutboundTag(g.Selected)
			if _, ok := availableTags[sel]; !ok {
				sel = members[0]
			}
			outbounds = append(outbounds, map[string]any{
				"type":      "selector",
				"tag":       g.Name,
				"outbounds": members,
				"default":   sel,
			})
		}
	}

	// Append built-in direct & block outbounds.
	outbounds = append(outbounds,
		map[string]any{"type": "direct", "tag": "direct"},
		map[string]any{"type": "block", "tag": "block"},
	)

	// Determine final fallback outbound.
	finalTag := "direct"
	if isVaultMode && selectedVaultNode != nil {
		finalTag = selectedVaultNode.Name
	} else if len(groups) > 0 {
		finalTag = groups[0].Name
	} else if len(nodes) > 0 {
		finalTag = nodes[0].Name
	}

	// Compile routing rules into sing-box route.rules.
	compiledRules := make([]map[string]any, 0, len(rules)+2)
	compiledRules = append(compiledRules, map[string]any{
		"protocol": "dns",
		"action":   "hijack-dns",
	})

	for _, r := range rules {
		if !r.Enabled {
			continue
		}
		targetTag := normalizeOutboundTag(r.Target)
		if r.Type == RuleMatch {
			finalTag = targetTag
			continue
		}
		sr, ok := compileSingleRule(r, targetTag)
		if ok {
			compiledRules = append(compiledRules, sr)
		}
	}

	dnsServers := []map[string]any{
		{
			"tag":     "remote-dns",
			"address": opts.RemoteDNS,
			"detour":  finalTag,
		},
		{
			"tag":     "direct-dns",
			"address": opts.DirectDNS,
			"detour":  "direct",
		},
	}
	if opts.EnableFakeIP {
		dnsServers = append(dnsServers, map[string]any{
			"tag":     "fakeip",
			"address": "fakeip",
		})
	}

	dnsBlock := map[string]any{
		"servers": dnsServers,
		"final":   "remote-dns",
	}
	if opts.EnableFakeIP {
		dnsBlock["fakeip"] = map[string]any{
			"enabled":    true,
			"inet4_range": opts.FakeIPv4Range,
			"inet6_range": opts.FakeIPv6Range,
		}
	}

	routerCfg := map[string]any{
		"log": map[string]any{
			"level":     "warn",
			"timestamp": true,
		},
		"dns": dnsBlock,
		"inbounds": []map[string]any{
			{
				"type":           "tun",
				"tag":            "tun-in",
				"interface_name": opts.TUNInterfaceName,
				"inet4_address":  "172.19.0.1/30",
				"inet6_address":  "fdfe:dcba:9876::1/126",
				"mtu":            opts.MTU,
				"auto_route":     true,
				"strict_route":   opts.StrictRoute,
				"stack":          "system",
				"sniff":          true,
			},
			{
				"type":        "mixed",
				"tag":         "mixed-in",
				"listen":      "127.0.0.1",
				"listen_port": opts.MixedListenPort,
				"sniff":       true,
			},
		},
		"outbounds": outbounds,
		"route": map[string]any{
			"auto_detect_interface": true,
			"final":                 finalTag,
			"rules":                 compiledRules,
		},
	}

	rawJSON, err := json.MarshalIndent(routerCfg, "", "  ")
	if err != nil {
		return nil, fmt.Errorf("failed to marshal compiled router config: %w", err)
	}

	return &CompiledPlan{
		ProfileID:          profileID,
		ActiveNodeID:       activeNodeID,
		MixedListenPort:    opts.MixedListenPort,
		RouterConfigJSON:   string(rawJSON),
		EngineSpecs:        engineSpecs,
		ResolvedNodeCount:  len(nodes),
		EffectiveRuleCount: len(rules),
		CompiledAt:         time.Now().Unix(),
		Warnings:           warnings,
	}, nil
}

func buildEngineSpec(n Node, listenPort int) (EngineSpec, error) {
	binary := n.EngineBinary
	if binary == "" {
		binary = DefaultEngineBinary(n.Protocol)
	}
	if binary == "" {
		binary = fmt.Sprintf("lib%s.so", n.Protocol)
	}

	cfg := map[string]any{
		"protocol":    string(n.Protocol),
		"listen":      fmt.Sprintf("127.0.0.1:%d", listenPort),
		"server":      n.Server,
		"server_port": n.Port,
		"params":      n.Params,
		"secrets":     n.Secrets,
	}
	cfgBytes, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return EngineSpec{}, err
	}

	return EngineSpec{
		ID:                 DeterministicID("engine", n.ID, fmt.Sprintf("%d", listenPort)),
		NodeID:             n.ID,
		NodeName:           n.Name,
		Protocol:           n.Protocol,
		BinaryName:         binary,
		ListenHost:         "127.0.0.1",
		ListenPort:         listenPort,
		ConfigJSON:         string(cfgBytes),
		Args:               []string{"-c", "{config_path}"},
		AutoFallbackNodeID: n.FallbackNodeID,
	}, nil
}

func buildInProcessOutbound(n Node) (map[string]any, string) {
	switch n.Protocol {
	case ProtocolVLESS:
		ob := map[string]any{
			"type":        "vless",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"uuid":        n.Secrets["uuid"],
		}
		if flow := asString(n.Params["flow"]); flow != "" {
			ob["flow"] = flow
		}
		if tlsObj := buildTLSObject(n); tlsObj != nil {
			ob["tls"] = tlsObj
		}
		return ob, ""

	case ProtocolVMess:
		ob := map[string]any{
			"type":        "vmess",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"uuid":        n.Secrets["uuid"],
			"security":    defaultString(asString(n.Params["cipher"]), "auto"),
		}
		if tlsObj := buildTLSObject(n); tlsObj != nil {
			ob["tls"] = tlsObj
		}
		return ob, ""

	case ProtocolShadowsocks:
		return map[string]any{
			"type":        "shadowsocks",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"method":      defaultString(asString(n.Params["cipher"]), "2022-blake3-aes-128-gcm"),
			"password":    n.Secrets["password"],
		}, ""

	case ProtocolTrojan:
		ob := map[string]any{
			"type":        "trojan",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"password":    n.Secrets["password"],
		}
		if tlsObj := buildTLSObject(n); tlsObj != nil {
			ob["tls"] = tlsObj
		} else {
			ob["tls"] = map[string]any{"enabled": true, "server_name": n.Server}
		}
		return ob, ""

	case ProtocolHysteria2:
		ob := map[string]any{
			"type":        "hysteria2",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"password":    n.Secrets["password"],
			"tls": map[string]any{
				"enabled":     true,
				"server_name": defaultString(asString(n.Params["sni"]), n.Server),
				"insecure":    asBool(n.Params["skip-cert-verify"], false),
			},
		}
		if obfs := asString(n.Params["obfs"]); obfs != "" {
			ob["obfs"] = map[string]any{
				"type":     obfs,
				"password": n.Secrets["obfs-password"],
			}
		}
		return ob, ""

	case ProtocolWireGuard:
		ob := map[string]any{
			"type":        "wireguard",
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
			"private_key": n.Secrets["private-key"],
			"peer_public_key": defaultString(
				asString(n.Params["public-key"]),
				asString(n.Params["peer_public_key"]),
			),
		}
		if ip := asString(n.Params["ip"]); ip != "" {
			ob["local_address"] = []string{ip}
		}
		return ob, ""

	default:
		return map[string]any{
			"type":        string(n.Protocol),
			"tag":         n.Name,
			"server":      n.Server,
			"server_port": n.Port,
		}, fmt.Sprintf("protocol %q compiled via generic passthrough", n.Protocol)
	}
}

func buildTLSObject(n Node) map[string]any {
	hasTLS := asBool(n.Params["tls"], false) || asString(n.Params["security"]) == "tls" || asString(n.Params["security"]) == "reality" || asString(n.Params["sni"]) != "" || asString(n.Params["servername"]) != ""
	if !hasTLS {
		return nil
	}
	sni := defaultString(asString(n.Params["sni"]), defaultString(asString(n.Params["servername"]), n.Server))
	tlsObj := map[string]any{
		"enabled":     true,
		"server_name": sni,
		"insecure":    asBool(n.Params["skip-cert-verify"], false),
	}
	if fp := asString(n.Params["client-fingerprint"]); fp != "" {
		tlsObj["utls"] = map[string]any{
			"enabled":     true,
			"fingerprint": fp,
		}
	}
	if pbk := asString(n.Params["reality_public_key"]); pbk != "" {
		tlsObj["reality"] = map[string]any{
			"enabled":    true,
			"public_key": pbk,
			"short_id":   asString(n.Params["reality_short_id"]),
		}
	}
	return tlsObj
}

func compileSingleRule(r RoutingRule, targetTag string) (map[string]any, bool) {
	out := map[string]any{
		"outbound": targetTag,
	}
	switch r.Type {
	case RuleDomainRegex:
		out["domain_regex"] = []string{r.Value}
	case RuleDomainSuffix:
		out["domain_suffix"] = []string{r.Value}
	case RuleDomain:
		out["domain"] = []string{r.Value}
	case RuleDomainKeyword:
		out["domain_keyword"] = []string{r.Value}
	case RuleIPCIDR:
		out["ip_cidr"] = []string{r.Value}
	case RuleGeoIP:
		out["rule_set"] = []string{"geoip-" + strings.ToLower(r.Value)}
	case RuleGeoSite:
		out["rule_set"] = []string{"geosite-" + strings.ToLower(r.Value)}
	case RuleDstPort:
		if strings.Contains(r.Value, "-") {
			out["port_range"] = []string{strings.ReplaceAll(r.Value, "-", ":")}
		} else {
			ranges, err := parsePortSpec(r.Value)
			if err != nil {
				return nil, false
			}
			ports := make([]int, 0, len(ranges))
			for _, pr := range ranges {
				if pr.min == pr.max {
					ports = append(ports, pr.min)
				}
			}
			if len(ports) > 0 {
				out["port"] = ports
			}
		}
	case RuleProcessName:
		out["process_name"] = []string{r.Value}
	case RuleNetwork:
		out["network"] = []string{strings.ToLower(r.Value)}
	default:
		return nil, false
	}
	return out, true
}

func normalizeOutboundTag(tag string) string {
	switch strings.ToUpper(strings.TrimSpace(tag)) {
	case "DIRECT":
		return "direct"
	case "REJECT", "BLOCK":
		return "block"
	default:
		return strings.TrimSpace(tag)
	}
}

func defaultString(val, fallback string) string {
	if strings.TrimSpace(val) == "" {
		return fallback
	}
	return val
}
