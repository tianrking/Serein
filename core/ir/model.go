package ir

import (
	"crypto/sha256"
	"encoding/hex"
	"fmt"
	"maps"
	"slices"
	"strings"
	"time"
)

// ProtocolType identifies a proxy or transport protocol in Serein's Canonical IR.
type ProtocolType string

const (
	ProtocolAnyTLS      ProtocolType = "anytls"
	ProtocolMieru       ProtocolType = "mieru"
	ProtocolVLESS       ProtocolType = "vless"
	ProtocolVMess       ProtocolType = "vmess"
	ProtocolShadowsocks ProtocolType = "shadowsocks"
	ProtocolTrojan      ProtocolType = "trojan"
	ProtocolHysteria2   ProtocolType = "hysteria2"
	ProtocolWireGuard   ProtocolType = "wireguard"
	ProtocolNaive       ProtocolType = "naive"
	ProtocolXrayXHTTP   ProtocolType = "xray-xhttp"
	ProtocolSOCKS5      ProtocolType = "socks5"
	ProtocolHTTP        ProtocolType = "http"
	ProtocolDirect      ProtocolType = "direct"
	ProtocolReject      ProtocolType = "reject"
	ProtocolCustom      ProtocolType = "custom"
)

// EngineKind indicates whether a protocol runs inside L4 (Track A) or as a
// lazy out-of-process L5 binary exposing a local loopback SOCKS5 endpoint (Track B).
type EngineKind string

const (
	EngineInProcess    EngineKind = "in-process"
	EngineOutOfProcess EngineKind = "out-of-process"
)

// DefaultEngineKind returns the default execution track for a protocol.
func DefaultEngineKind(p ProtocolType) EngineKind {
	switch p {
	case ProtocolAnyTLS, ProtocolMieru, ProtocolNaive, ProtocolXrayXHTTP, ProtocolCustom:
		return EngineOutOfProcess
	default:
		return EngineInProcess
	}
}

// DefaultEngineBinary returns the standard Android jniLibs .so filename for L5 protocols.
func DefaultEngineBinary(p ProtocolType) string {
	switch p {
	case ProtocolAnyTLS:
		return "libanytls.so"
	case ProtocolMieru:
		return "libmieru.so"
	case ProtocolNaive:
		return "libnaive.so"
	case ProtocolXrayXHTTP:
		return "libxray.so"
	default:
		return ""
	}
}

// RuleType represents one of Serein's 10 canonical routing rule matchers plus MATCH.
type RuleType string

const (
	RuleDomainRegex   RuleType = "DOMAIN-REGEX"
	RuleDomainSuffix  RuleType = "DOMAIN-SUFFIX"
	RuleDomain        RuleType = "DOMAIN"
	RuleDomainKeyword RuleType = "DOMAIN-KEYWORD"
	RuleIPCIDR        RuleType = "IP-CIDR"
	RuleGeoIP         RuleType = "GEOIP"
	RuleGeoSite       RuleType = "GEOSITE"
	RuleDstPort       RuleType = "DST-PORT"
	RuleProcessName   RuleType = "PROCESS-NAME"
	RuleNetwork       RuleType = "NETWORK"
	RuleMatch         RuleType = "MATCH"
)

// SupportedRuleTypes lists all 10 primary canonical rule types.
var SupportedRuleTypes = []RuleType{
	RuleDomainRegex,
	RuleDomainSuffix,
	RuleDomain,
	RuleDomainKeyword,
	RuleIPCIDR,
	RuleGeoIP,
	RuleGeoSite,
	RuleDstPort,
	RuleProcessName,
	RuleNetwork,
}

// RuleScope identifies where a rule originated in the priority stack.
type RuleScope string

const (
	ScopeOverlay RuleScope = "overlay"
	ScopeGlobal  RuleScope = "global"
	ScopeYAML    RuleScope = "yaml"
	ScopeDefault RuleScope = "default"
)

// PolicyGroupType identifies Clash-compatible policy group selection semantics.
type PolicyGroupType string

const (
	PolicySelect      PolicyGroupType = "select"
	PolicyURLTest     PolicyGroupType = "url-test"
	PolicyFallback    PolicyGroupType = "fallback"
	PolicyLoadBalance PolicyGroupType = "load-balance"
)

// NodeSource identifies whether a node comes from the Self-Built Vault or a YAML profile.
type NodeSource string

const (
	NodeSourceVault NodeSource = "vault"
	NodeSourceYAML  NodeSource = "yaml"
)

// Node is the canonical representation of a proxy endpoint across all protocols.
type Node struct {
	ID              string            `json:"id"`
	Name            string            `json:"name"`
	Protocol        ProtocolType      `json:"protocol"`
	Server          string            `json:"server"`
	Port            int               `json:"port"`
	Region          string            `json:"region,omitempty"`
	Engine          EngineKind        `json:"engine"`
	EngineBinary    string            `json:"engine_binary,omitempty"`
	SupportsUDP     bool              `json:"supports_udp"`
	FallbackNodeID  string            `json:"fallback_node_id,omitempty"`
	Tags            []string          `json:"tags,omitempty"`
	Params          map[string]any    `json:"params,omitempty"`
	Secrets         map[string]string `json:"secrets,omitempty"`
	Source          NodeSource        `json:"source"`
	SourceProfileID string            `json:"source_profile_id,omitempty"`
	RawURI          string            `json:"raw_uri,omitempty"`
	LatencyMs       int               `json:"latency_ms,omitempty"`
}

// Clone returns a deep copy of the Node so callers cannot mutate shared store state.
func (n Node) Clone() Node {
	out := n
	if n.Tags != nil {
		out.Tags = slices.Clone(n.Tags)
	}
	if n.Params != nil {
		out.Params = deepCloneMap(n.Params)
	}
	if n.Secrets != nil {
		out.Secrets = maps.Clone(n.Secrets)
	}
	return out
}

// PolicyGroup represents a routing selection group (e.g. select, url-test, fallback).
type PolicyGroup struct {
	Name      string          `json:"name"`
	Type      PolicyGroupType `json:"type"`
	Proxies   []string        `json:"proxies"`
	Selected  string          `json:"selected,omitempty"`
	URL       string          `json:"url,omitempty"`
	Interval  int             `json:"interval,omitempty"`
	Tolerance int             `json:"tolerance,omitempty"`
	Strategy  string          `json:"strategy,omitempty"`
	Lazy      bool            `json:"lazy,omitempty"`
	Hidden    bool            `json:"hidden,omitempty"`
}

// Clone returns a deep copy of the PolicyGroup.
func (g PolicyGroup) Clone() PolicyGroup {
	out := g
	if g.Proxies != nil {
		out.Proxies = slices.Clone(g.Proxies)
	}
	return out
}

// RoutingRule represents a single canonical routing rule.
type RoutingRule struct {
	ID        string    `json:"id"`
	Type      RuleType  `json:"type"`
	Value     string    `json:"value"`
	Target    string    `json:"target"`
	NoResolve bool      `json:"no_resolve,omitempty"`
	Enabled   bool      `json:"enabled"`
	Scope     RuleScope `json:"scope,omitempty"`
	Comment   string    `json:"comment,omitempty"`
}

// SubscriptionInfo stores subscription metadata for an imported YAML profile.
type SubscriptionInfo struct {
	URL               string `json:"url,omitempty"`
	Upload            int64  `json:"upload,omitempty"`
	Download          int64  `json:"download,omitempty"`
	Total             int64  `json:"total,omitempty"`
	ExpireUnix        int64  `json:"expire_unix,omitempty"`
	UpdatedAt         int64  `json:"updated_at,omitempty"`
	UpdateIntervalSec int    `json:"update_interval_sec,omitempty"`
}

// YamlProfile is an isolated, imported Clash YAML profile converted to Canonical IR.
type YamlProfile struct {
	ID           string            `json:"id"`
	Name         string            `json:"name"`
	RawYAML      string            `json:"raw_yaml,omitempty"`
	Nodes        []Node            `json:"nodes"`
	PolicyGroups []PolicyGroup     `json:"policy_groups"`
	Rules        []RoutingRule     `json:"rules"`
	Subscription *SubscriptionInfo `json:"subscription,omitempty"`
	DNS          map[string]any    `json:"dns,omitempty"`
	UpdatedAt    int64             `json:"updated_at"`
}

// Clone returns a deep copy of the YamlProfile.
func (p *YamlProfile) Clone() *YamlProfile {
	if p == nil {
		return nil
	}
	out := &YamlProfile{
		ID:        p.ID,
		Name:      p.Name,
		RawYAML:   p.RawYAML,
		UpdatedAt: p.UpdatedAt,
	}
	if p.Nodes != nil {
		out.Nodes = make([]Node, len(p.Nodes))
		for i, n := range p.Nodes {
			out.Nodes[i] = n.Clone()
		}
	}
	if p.PolicyGroups != nil {
		out.PolicyGroups = make([]PolicyGroup, len(p.PolicyGroups))
		for i, g := range p.PolicyGroups {
			out.PolicyGroups[i] = g.Clone()
		}
	}
	if p.Rules != nil {
		out.Rules = slices.Clone(p.Rules)
	}
	if p.Subscription != nil {
		sub := *p.Subscription
		out.Subscription = &sub
	}
	if p.DNS != nil {
		out.DNS = deepCloneMap(p.DNS)
	}
	return out
}

// Overlay stores user customizations bound strictly to a single ProfileID.
// Overlays survive YAML subscription refreshes without leaking across profiles.
type Overlay struct {
	ProfileID            string              `json:"profile_id"`
	Rules                []RoutingRule       `json:"rules,omitempty"`
	InjectedNodeIDs      []string            `json:"injected_node_ids,omitempty"`
	InjectedGroupMembers map[string][]string `json:"injected_group_members,omitempty"`
	GroupSelections      map[string]string   `json:"group_selections,omitempty"`
	DisabledRuleIDs      []string            `json:"disabled_rule_ids,omitempty"`
	UpdatedAt            int64               `json:"updated_at"`
}

// Clone returns a deep copy of the Overlay.
func (o *Overlay) Clone() *Overlay {
	if o == nil {
		return nil
	}
	out := &Overlay{
		ProfileID: o.ProfileID,
		UpdatedAt: o.UpdatedAt,
	}
	if o.Rules != nil {
		out.Rules = slices.Clone(o.Rules)
	}
	if o.InjectedNodeIDs != nil {
		out.InjectedNodeIDs = slices.Clone(o.InjectedNodeIDs)
	}
	if o.InjectedGroupMembers != nil {
		out.InjectedGroupMembers = make(map[string][]string, len(o.InjectedGroupMembers))
		for k, v := range o.InjectedGroupMembers {
			out.InjectedGroupMembers[k] = slices.Clone(v)
		}
	}
	if o.GroupSelections != nil {
		out.GroupSelections = maps.Clone(o.GroupSelections)
	}
	if o.DisabledRuleIDs != nil {
		out.DisabledRuleIDs = slices.Clone(o.DisabledRuleIDs)
	}
	return out
}

// ProfileStore manages isolated YAML profiles, per-profile Overlays, global rules,
// and the Self-Built Protocol Vault.
type ProfileStore struct {
	ActiveProfileID string                  `json:"active_profile_id"`
	ActiveNodeID    string                  `json:"active_node_id,omitempty"`
	Profiles        map[string]*YamlProfile `json:"profiles"`
	Overlays        map[string]*Overlay     `json:"overlays"`
	VaultNodes      map[string]*Node        `json:"vault_nodes"`
	GlobalRules     []RoutingRule           `json:"global_rules,omitempty"`
}

// NewProfileStore initializes an empty ProfileStore with all maps allocated.
func NewProfileStore() *ProfileStore {
	return &ProfileStore{
		Profiles:   make(map[string]*YamlProfile),
		Overlays:   make(map[string]*Overlay),
		VaultNodes: make(map[string]*Node),
	}
}

// UpsertProfile replaces or inserts a YAML profile while preserving its existing Overlay.
func (s *ProfileStore) UpsertProfile(profile *YamlProfile) {
	if profile == nil || profile.ID == "" {
		return
	}
	if s.Profiles == nil {
		s.Profiles = make(map[string]*YamlProfile)
	}
	if s.Overlays == nil {
		s.Overlays = make(map[string]*Overlay)
	}
	s.Profiles[profile.ID] = profile.Clone()
	if _, exists := s.Overlays[profile.ID]; !exists {
		s.Overlays[profile.ID] = &Overlay{
			ProfileID:            profile.ID,
			InjectedGroupMembers: make(map[string][]string),
			GroupSelections:      make(map[string]string),
			UpdatedAt:            time.Now().Unix(),
		}
	}
}

// UpsertVaultNode stores a self-built protocol node in the global Vault.
func (s *ProfileStore) UpsertVaultNode(node Node) {
	if s.VaultNodes == nil {
		s.VaultNodes = make(map[string]*Node)
	}
	cp := node.Clone()
	cp.Source = NodeSourceVault
	if cp.ID == "" {
		cp.ID = DeterministicID("vault", string(cp.Protocol), cp.Name, fmt.Sprintf("%s:%d", cp.Server, cp.Port))
	}
	if cp.Engine == "" {
		cp.Engine = DefaultEngineKind(cp.Protocol)
	}
	if cp.Engine == EngineOutOfProcess && cp.EngineBinary == "" {
		cp.EngineBinary = DefaultEngineBinary(cp.Protocol)
	}
	s.VaultNodes[cp.ID] = &cp
}

// GetOverlay returns (or lazily initializes) the Overlay strictly scoped to profileID.
func (s *ProfileStore) GetOverlay(profileID string) *Overlay {
	if s.Overlays == nil {
		s.Overlays = make(map[string]*Overlay)
	}
	ov, ok := s.Overlays[profileID]
	if !ok {
		ov = &Overlay{
			ProfileID:            profileID,
			InjectedGroupMembers: make(map[string][]string),
			GroupSelections:      make(map[string]string),
			UpdatedAt:            time.Now().Unix(),
		}
		s.Overlays[profileID] = ov
	}
	return ov
}

// AddOverlayRule appends a custom rule to the specified profile's isolated Overlay.
func (s *ProfileStore) AddOverlayRule(profileID string, rule RoutingRule) {
	ov := s.GetOverlay(profileID)
	rule.Scope = ScopeOverlay
	if rule.ID == "" {
		rule.ID = DeterministicID("ov-rule", profileID, string(rule.Type), rule.Value, rule.Target)
	}
	ov.Rules = append(ov.Rules, rule)
	ov.UpdatedAt = time.Now().Unix()
}

// InjectVaultNode injects a Vault node into a specific profile's Overlay and optionally into named policy groups.
func (s *ProfileStore) InjectVaultNode(profileID, vaultNodeID string, groupNames ...string) error {
	node, ok := s.VaultNodes[vaultNodeID]
	if !ok {
		return fmt.Errorf("vault node %q not found", vaultNodeID)
	}
	ov := s.GetOverlay(profileID)
	if !slices.Contains(ov.InjectedNodeIDs, vaultNodeID) {
		ov.InjectedNodeIDs = append(ov.InjectedNodeIDs, vaultNodeID)
	}
	if ov.InjectedGroupMembers == nil {
		ov.InjectedGroupMembers = make(map[string][]string)
	}
	for _, grp := range groupNames {
		if grp == "" {
			continue
		}
		if !slices.Contains(ov.InjectedGroupMembers[grp], node.Name) {
			ov.InjectedGroupMembers[grp] = append(ov.InjectedGroupMembers[grp], node.Name)
		}
	}
	ov.UpdatedAt = time.Now().Unix()
	return nil
}

// EffectiveNodes resolves the ordered node list for the given profileID.
// When profileID is empty or "vault", it returns all Vault nodes (Pure Vault mode).
// Otherwise it merges the profile's YAML nodes with ONLY that profile's injected Vault nodes.
func (s *ProfileStore) EffectiveNodes(profileID string) []Node {
	if profileID == "" || profileID == "vault" {
		ids := make([]string, 0, len(s.VaultNodes))
		for id := range s.VaultNodes {
			ids = append(ids, id)
		}
		slices.Sort(ids)
		nodes := make([]Node, 0, len(ids))
		for _, id := range ids {
			nodes = append(nodes, s.VaultNodes[id].Clone())
		}
		return nodes
	}

	profile, ok := s.Profiles[profileID]
	if !ok || profile == nil {
		return nil
	}

	nodes := make([]Node, 0, len(profile.Nodes)+4)
	seenNames := make(map[string]struct{}, len(profile.Nodes))
	for _, n := range profile.Nodes {
		nodes = append(nodes, n.Clone())
		seenNames[n.Name] = struct{}{}
	}

	if ov := s.Overlays[profileID]; ov != nil {
		for _, vaultID := range ov.InjectedNodeIDs {
			vn, exists := s.VaultNodes[vaultID]
			if !exists || vn == nil {
				continue
			}
			cp := vn.Clone()
			if _, dup := seenNames[cp.Name]; dup {
				cp.Name = cp.Name + " [Vault]"
			}
			seenNames[cp.Name] = struct{}{}
			nodes = append(nodes, cp)
		}
	}
	return nodes
}

// EffectivePolicyGroups returns the policy groups for profileID with Overlay injections and selections applied.
func (s *ProfileStore) EffectivePolicyGroups(profileID string) []PolicyGroup {
	if profileID == "" || profileID == "vault" {
		return nil
	}
	profile, ok := s.Profiles[profileID]
	if !ok || profile == nil {
		return nil
	}

	ov := s.Overlays[profileID]
	groups := make([]PolicyGroup, 0, len(profile.PolicyGroups))
	for _, g := range profile.PolicyGroups {
		cp := g.Clone()
		if ov != nil {
			if injected, has := ov.InjectedGroupMembers[cp.Name]; has {
				for _, member := range injected {
					if !slices.Contains(cp.Proxies, member) {
						// Prepend injected Vault nodes so user-injected protocols are immediately prominent.
						cp.Proxies = append([]string{member}, cp.Proxies...)
					}
				}
			}
			if sel, has := ov.GroupSelections[cp.Name]; has && sel != "" {
				cp.Selected = sel
			}
		}
		if cp.Selected == "" && len(cp.Proxies) > 0 {
			cp.Selected = cp.Proxies[0]
		}
		groups = append(groups, cp)
	}
	return groups
}

// EffectiveRules returns rules in strict precedence order:
// 1. Active profile's isolated Overlay rules (enabled)
// 2. Global rules (enabled)
// 3. Active profile's YAML rules (enabled and not disabled by Overlay)
func (s *ProfileStore) EffectiveRules(profileID string) []RoutingRule {
	var out []RoutingRule

	disabled := make(map[string]struct{})
	if ov := s.Overlays[profileID]; ov != nil {
		for _, id := range ov.DisabledRuleIDs {
			disabled[id] = struct{}{}
		}
		for _, r := range ov.Rules {
			if !r.Enabled {
				continue
			}
			r.Scope = ScopeOverlay
			out = append(out, r)
		}
	}

	for _, r := range s.GlobalRules {
		if !r.Enabled {
			continue
		}
		if _, isDisabled := disabled[r.ID]; isDisabled {
			continue
		}
		r.Scope = ScopeGlobal
		out = append(out, r)
	}

	if profile := s.Profiles[profileID]; profile != nil {
		for _, r := range profile.Rules {
			if !r.Enabled {
				continue
			}
			if _, isDisabled := disabled[r.ID]; isDisabled {
				continue
			}
			r.Scope = ScopeYAML
			out = append(out, r)
		}
	}

	return out
}

// EngineSpec describes how L3 Orchestrator launches a Track B out-of-process L5 protocol engine.
type EngineSpec struct {
	ID                 string            `json:"id"`
	NodeID             string            `json:"node_id"`
	NodeName           string            `json:"node_name"`
	Protocol           ProtocolType      `json:"protocol"`
	BinaryName         string            `json:"binary_name"`
	ListenHost         string            `json:"listen_host"`
	ListenPort         int               `json:"listen_port"`
	ConfigJSON         string            `json:"config_json"`
	Args               []string          `json:"args,omitempty"`
	Env                map[string]string `json:"env,omitempty"`
	AutoFallbackNodeID string            `json:"auto_fallback_node_id,omitempty"`
}

// CompiledPlan is the output of L2 Compilation consumed by L3 Orchestrator and L4 Router.
type CompiledPlan struct {
	ProfileID          string       `json:"profile_id"`
	ActiveNodeID       string       `json:"active_node_id,omitempty"`
	MixedListenPort    int          `json:"mixed_listen_port"`
	RouterConfigJSON   string       `json:"router_config_json"`
	EngineSpecs        []EngineSpec `json:"engine_specs"`
	ResolvedNodeCount  int          `json:"resolved_node_count"`
	EffectiveRuleCount int          `json:"effective_rule_count"`
	CompiledAt         int64        `json:"compiled_at"`
	Warnings           []string     `json:"warnings,omitempty"`
}

// DeterministicID creates a stable short hex identifier from components.
func DeterministicID(parts ...string) string {
	h := sha256.New()
	for _, p := range parts {
		h.Write([]byte(strings.TrimSpace(p)))
		h.Write([]byte{0})
	}
	return hex.EncodeToString(h.Sum(nil))[:16]
}

func deepCloneMap(src map[string]any) map[string]any {
	if src == nil {
		return nil
	}
	dst := make(map[string]any, len(src))
	for k, v := range src {
		dst[k] = deepCloneValue(v)
	}
	return dst
}

func deepCloneValue(v any) any {
	switch tv := v.(type) {
	case map[string]any:
		return deepCloneMap(tv)
	case []any:
		cp := make([]any, len(tv))
		for i := range tv {
			cp[i] = deepCloneValue(tv[i])
		}
		return cp
	case []string:
		return slices.Clone(tv)
	default:
		return v
	}
}
