package ir

import (
	"fmt"
	"strconv"
	"strings"
	"time"

	"gopkg.in/yaml.v3"
)

type rawClashDocument struct {
	Proxies     []map[string]any `yaml:"proxies"`
	ProxyGroups []map[string]any `yaml:"proxy-groups"`
	Rules       []string         `yaml:"rules"`
	DNS         map[string]any   `yaml:"dns"`
}

var secretParamKeys = map[string]struct{}{
	"password":      {},
	"uuid":          {},
	"private-key":   {},
	"preshared-key": {},
	"obfs-password": {},
	"auth-str":      {},
	"auth_str":      {},
	"token":         {},
	"username":      {},
}

// ParseClashYAML parses a Clash / Mihomo YAML configuration into Serein's Canonical IR
// without losing proxy parameters, group metadata, or rule flags.
func ParseClashYAML(profileID, name, rawYAML string) (*YamlProfile, error) {
	if strings.TrimSpace(rawYAML) == "" {
		return nil, fmt.Errorf("clash yaml content is empty")
	}

	var doc rawClashDocument
	if err := yaml.Unmarshal([]byte(rawYAML), &doc); err != nil {
		return nil, fmt.Errorf("failed to parse clash yaml: %w", err)
	}

	if profileID == "" {
		profileID = DeterministicID("profile", name, rawYAML)
	}
	if name == "" {
		name = "Imported Profile"
	}

	profile := &YamlProfile{
		ID:           profileID,
		Name:         name,
		RawYAML:      rawYAML,
		Nodes:        make([]Node, 0, len(doc.Proxies)),
		PolicyGroups: make([]PolicyGroup, 0, len(doc.ProxyGroups)),
		Rules:        make([]RoutingRule, 0, len(doc.Rules)),
		DNS:          doc.DNS,
		UpdatedAt:    time.Now().Unix(),
	}

	for idx, rawProxy := range doc.Proxies {
		node, err := parseClashProxy(profileID, idx, rawProxy)
		if err != nil {
			return nil, fmt.Errorf("proxy[%d]: %w", idx, err)
		}
		profile.Nodes = append(profile.Nodes, node)
	}

	for idx, rawGroup := range doc.ProxyGroups {
		group, err := parseClashGroup(rawGroup)
		if err != nil {
			return nil, fmt.Errorf("proxy-groups[%d]: %w", idx, err)
		}
		profile.PolicyGroups = append(profile.PolicyGroups, group)
	}

	for idx, rawRule := range doc.Rules {
		rule, err := ParseClashRuleLine(rawRule, idx, profileID)
		if err != nil {
			return nil, fmt.Errorf("rules[%d] (%q): %w", idx, rawRule, err)
		}
		if rule != nil {
			profile.Rules = append(profile.Rules, *rule)
		}
	}

	return profile, nil
}

func parseClashProxy(profileID string, idx int, raw map[string]any) (Node, error) {
	rawType := strings.ToLower(strings.TrimSpace(asString(raw["type"])))
	if rawType == "" {
		return Node{}, fmt.Errorf("missing proxy type")
	}

	proto, err := mapClashProtocol(rawType, raw)
	if err != nil {
		return Node{}, err
	}

	name := strings.TrimSpace(asString(raw["name"]))
	if name == "" {
		name = fmt.Sprintf("%s-%d", proto, idx+1)
	}

	server := strings.TrimSpace(asString(raw["server"]))
	port := asInt(raw["port"])
	if server == "" {
		return Node{}, fmt.Errorf("proxy %q missing server", name)
	}
	if port <= 0 || port > 65535 {
		return Node{}, fmt.Errorf("proxy %q has invalid port %d", name, port)
	}

	params := make(map[string]any)
	secrets := make(map[string]string)

	for k, v := range raw {
		lk := strings.ToLower(strings.TrimSpace(k))
		switch lk {
		case "name", "type", "server", "port":
			continue
		}
		if _, isSecret := secretParamKeys[lk]; isSecret {
			secrets[k] = asString(v)
		} else {
			params[k] = normalizeYAMLValue(v)
		}
	}

	// Preserve protocol-specific nested credentials cleanly while keeping params intact.
	if ro, ok := params["reality-opts"].(map[string]any); ok {
		if pbk := asString(ro["public-key"]); pbk != "" {
			params["reality_public_key"] = pbk
		}
		if sid := asString(ro["short-id"]); sid != "" {
			params["reality_short_id"] = sid
		}
	}

	supportsUDP := true
	if rawUDP, exists := raw["udp"]; exists {
		supportsUDP = asBool(rawUDP, true)
	} else if proto == ProtocolNaive {
		supportsUDP = false
	}

	engine := DefaultEngineKind(proto)
	node := Node{
		ID:              DeterministicID("yaml-node", profileID, name, string(proto), fmt.Sprintf("%s:%d", server, port)),
		Name:            name,
		Protocol:        proto,
		Server:          server,
		Port:            port,
		Engine:          engine,
		EngineBinary:    DefaultEngineBinary(proto),
		SupportsUDP:     supportsUDP,
		Params:          params,
		Secrets:         secrets,
		Source:          NodeSourceYAML,
		SourceProfileID: profileID,
	}
	return node, nil
}

func mapClashProtocol(rawType string, raw map[string]any) (ProtocolType, error) {
	switch rawType {
	case "vless":
		netType := strings.ToLower(asString(raw["network"]))
		if netType == "xhttp" || netType == "splithttp" {
			return ProtocolXrayXHTTP, nil
		}
		return ProtocolVLESS, nil
	case "vmess":
		return ProtocolVMess, nil
	case "ss", "shadowsocks":
		return ProtocolShadowsocks, nil
	case "trojan":
		return ProtocolTrojan, nil
	case "hysteria2", "hy2":
		return ProtocolHysteria2, nil
	case "wireguard", "wg":
		return ProtocolWireGuard, nil
	case "anytls":
		return ProtocolAnyTLS, nil
	case "mieru":
		return ProtocolMieru, nil
	case "naive", "naiveproxy":
		return ProtocolNaive, nil
	case "socks5":
		return ProtocolSOCKS5, nil
	case "http":
		return ProtocolHTTP, nil
	default:
		return ProtocolCustom, nil
	}
}

func parseClashGroup(raw map[string]any) (PolicyGroup, error) {
	name := strings.TrimSpace(asString(raw["name"]))
	if name == "" {
		return PolicyGroup{}, fmt.Errorf("missing proxy-group name")
	}

	rawType := strings.ToLower(strings.TrimSpace(asString(raw["type"])))
	var groupType PolicyGroupType
	switch rawType {
	case "select":
		groupType = PolicySelect
	case "url-test":
		groupType = PolicyURLTest
	case "fallback":
		groupType = PolicyFallback
	case "load-balance":
		groupType = PolicyLoadBalance
	default:
		return PolicyGroup{}, fmt.Errorf("unsupported proxy-group type %q", rawType)
	}

	proxies := asStringSlice(raw["proxies"])
	selected := ""
	if len(proxies) > 0 {
		selected = proxies[0]
	}

	return PolicyGroup{
		Name:      name,
		Type:      groupType,
		Proxies:   proxies,
		Selected:  selected,
		URL:       asString(raw["url"]),
		Interval:  asInt(raw["interval"]),
		Tolerance: asInt(raw["tolerance"]),
		Strategy:  asString(raw["strategy"]),
		Lazy:      asBool(raw["lazy"], false),
		Hidden:    asBool(raw["hidden"], false),
	}, nil
}

// ParseClashRuleLine parses a single Clash rule line into a canonical RoutingRule.
// It carefully supports DOMAIN-REGEX patterns that contain commas (e.g. `{1,3}`).
func ParseClashRuleLine(line string, idx int, profileID string) (*RoutingRule, error) {
	trimmed := strings.TrimSpace(line)
	if trimmed == "" || strings.HasPrefix(trimmed, "#") {
		return nil, nil
	}

	firstComma := strings.IndexByte(trimmed, ',')
	if firstComma < 0 {
		return nil, fmt.Errorf("malformed rule line: missing comma")
	}

	rawType := strings.ToUpper(strings.TrimSpace(trimmed[:firstComma]))
	rest := strings.TrimSpace(trimmed[firstComma+1:])

	// Handle MATCH,TARGET or FINAL,TARGET
	if rawType == "MATCH" || rawType == "FINAL" {
		target := strings.TrimSpace(strings.Split(rest, ",")[0])
		if target == "" {
			return nil, fmt.Errorf("MATCH rule missing target")
		}
		return &RoutingRule{
			ID:      DeterministicID("yaml-rule", profileID, strconv.Itoa(idx), string(RuleMatch), target),
			Type:    RuleMatch,
			Value:   "",
			Target:  target,
			Enabled: true,
			Scope:   ScopeYAML,
		}, nil
	}

	ruleType, err := normalizeRuleType(rawType)
	if err != nil {
		return nil, err
	}

	// Scan from the right to strip optional trailing flags like `no-resolve`
	// and isolate TARGET while keeping commas inside DOMAIN-REGEX intact.
	noResolve := false
	segments := strings.Split(rest, ",")
	if len(segments) < 2 {
		return nil, fmt.Errorf("rule %s requires at least value and target", ruleType)
	}

	end := len(segments)
	for end > 2 {
		tail := strings.ToLower(strings.TrimSpace(segments[end-1]))
		if tail == "no-resolve" {
			noResolve = true
			end--
			continue
		}
		break
	}

	target := strings.TrimSpace(segments[end-1])
	value := strings.TrimSpace(strings.Join(segments[:end-1], ","))
	if value == "" || target == "" {
		return nil, fmt.Errorf("rule %s has empty value or target", ruleType)
	}

	return &RoutingRule{
		ID:        DeterministicID("yaml-rule", profileID, strconv.Itoa(idx), string(ruleType), value, target),
		Type:      ruleType,
		Value:     value,
		Target:    target,
		NoResolve: noResolve,
		Enabled:   true,
		Scope:     ScopeYAML,
	}, nil
}

func normalizeRuleType(raw string) (RuleType, error) {
	switch strings.ToUpper(strings.TrimSpace(raw)) {
	case "DOMAIN-REGEX":
		return RuleDomainRegex, nil
	case "DOMAIN-SUFFIX":
		return RuleDomainSuffix, nil
	case "DOMAIN":
		return RuleDomain, nil
	case "DOMAIN-KEYWORD":
		return RuleDomainKeyword, nil
	case "IP-CIDR", "IP-CIDR6":
		return RuleIPCIDR, nil
	case "GEOIP":
		return RuleGeoIP, nil
	case "GEOSITE":
		return RuleGeoSite, nil
	case "DST-PORT":
		return RuleDstPort, nil
	case "PROCESS-NAME":
		return RuleProcessName, nil
	case "NETWORK":
		return RuleNetwork, nil
	case "MATCH", "FINAL":
		return RuleMatch, nil
	default:
		return "", fmt.Errorf("unsupported rule type %q", raw)
	}
}

func normalizeYAMLValue(v any) any {
	switch tv := v.(type) {
	case map[string]any:
		out := make(map[string]any, len(tv))
		for k, val := range tv {
			out[k] = normalizeYAMLValue(val)
		}
		return out
	case map[any]any:
		out := make(map[string]any, len(tv))
		for k, val := range tv {
			out[fmt.Sprint(k)] = normalizeYAMLValue(val)
		}
		return out
	case []any:
		out := make([]any, len(tv))
		for i, val := range tv {
			out[i] = normalizeYAMLValue(val)
		}
		return out
	default:
		return v
	}
}

func asString(v any) string {
	if v == nil {
		return ""
	}
	switch tv := v.(type) {
	case string:
		return tv
	case int:
		return strconv.Itoa(tv)
	case int64:
		return strconv.FormatInt(tv, 10)
	case float64:
		return strconv.FormatFloat(tv, 'f', -1, 64)
	case bool:
		return strconv.FormatBool(tv)
	default:
		return fmt.Sprint(tv)
	}
}

func asInt(v any) int {
	switch tv := v.(type) {
	case int:
		return tv
	case int64:
		return int(tv)
	case float64:
		return int(tv)
	case string:
		n, _ := strconv.Atoi(strings.TrimSpace(tv))
		return n
	default:
		return 0
	}
}

func asBool(v any, fallback bool) bool {
	switch tv := v.(type) {
	case bool:
		return tv
	case string:
		b, err := strconv.ParseBool(strings.TrimSpace(tv))
		if err != nil {
			return fallback
		}
		return b
	case int:
		return tv != 0
	default:
		return fallback
	}
}

func asStringSlice(v any) []string {
	switch tv := v.(type) {
	case []string:
		return tv
	case []any:
		out := make([]string, 0, len(tv))
		for _, item := range tv {
			s := strings.TrimSpace(asString(item))
			if s != "" {
				out = append(out, s)
			}
		}
		return out
	default:
		return nil
	}
}
