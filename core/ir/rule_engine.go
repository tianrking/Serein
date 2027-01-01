package ir

import (
	"fmt"
	"net/netip"
	"regexp"
	"strconv"
	"strings"
	"time"
)

// MatchRequest describes an outbound connection metadata tuple evaluated by RuleEvaluator.
type MatchRequest struct {
	Domain      string `json:"domain,omitempty"`
	IP          string `json:"ip,omitempty"`
	Port        int    `json:"port,omitempty"`
	ProcessName string `json:"process_name,omitempty"`
	Network     string `json:"network,omitempty"` // "tcp" or "udp"
	GeoIP       string `json:"geoip,omitempty"`
	GeoSite     string `json:"geosite,omitempty"`
}

// MatchResult describes which rule matched a MatchRequest and why.
type MatchResult struct {
	Matched       bool         `json:"matched"`
	Target        string       `json:"target"`
	MatchedRule   *RoutingRule `json:"matched_rule,omitempty"`
	RuleIndex     int          `json:"rule_index"`
	Scope         RuleScope    `json:"scope"`
	LatencyMicros int64        `json:"latency_micros"`
	Reason        string       `json:"reason"`
}

// RegexValidation reports Go RE2 syntax validation and optional sample match results.
type RegexValidation struct {
	Valid   bool   `json:"valid"`
	Pattern string `json:"pattern"`
	Sample  string `json:"sample,omitempty"`
	Matched bool   `json:"matched"`
	Error   string `json:"error,omitempty"`
}

// ValidateRegex validates a DOMAIN-REGEX pattern using Go's RE2 engine.
func ValidateRegex(pattern string) RegexValidation {
	if strings.TrimSpace(pattern) == "" {
		return RegexValidation{
			Valid:   false,
			Pattern: pattern,
			Error:   "regex pattern cannot be empty",
		}
	}
	if _, err := regexp.Compile(pattern); err != nil {
		return RegexValidation{
			Valid:   false,
			Pattern: pattern,
			Error:   err.Error(),
		}
	}
	return RegexValidation{
		Valid:   true,
		Pattern: pattern,
	}
}

// TestRegex validates a regex pattern and tests it against a sample domain.
func TestRegex(pattern, sample string) RegexValidation {
	res := ValidateRegex(pattern)
	res.Sample = sample
	if !res.Valid || sample == "" {
		return res
	}
	re, err := regexp.Compile(pattern)
	if err != nil {
		res.Valid = false
		res.Error = err.Error()
		return res
	}
	res.Matched = re.MatchString(strings.ToLower(strings.TrimSpace(sample)))
	return res
}

type compiledRule struct {
	rule       RoutingRule
	regex      *regexp.Regexp
	prefix     netip.Prefix
	hasPrefix  bool
	portRanges []portRange
}

type portRange struct {
	min int
	max int
}

// RuleEvaluator evaluates requests against pre-compiled canonical routing rules
// in strict Overlay -> Global -> YAML precedence order.
type RuleEvaluator struct {
	rules         []compiledRule
	defaultTarget string
}

// NewRuleEvaluator compiles an ordered list of RoutingRules into a fast thread-safe evaluator.
func NewRuleEvaluator(rules []RoutingRule, defaultTarget string) (*RuleEvaluator, error) {
	if defaultTarget == "" {
		defaultTarget = "DIRECT"
	}
	compiled := make([]compiledRule, 0, len(rules))
	for i, r := range rules {
		if !r.Enabled {
			continue
		}
		cr := compiledRule{rule: r}
		switch r.Type {
		case RuleDomainRegex:
			re, err := regexp.Compile(r.Value)
			if err != nil {
				return nil, fmt.Errorf("rule[%d] invalid DOMAIN-REGEX %q: %w", i, r.Value, err)
			}
			cr.regex = re
		case RuleIPCIDR:
			prefix, err := parseCIDROrHost(r.Value)
			if err != nil {
				return nil, fmt.Errorf("rule[%d] invalid IP-CIDR %q: %w", i, r.Value, err)
			}
			cr.prefix = prefix
			cr.hasPrefix = true
		case RuleDstPort:
			ranges, err := parsePortSpec(r.Value)
			if err != nil {
				return nil, fmt.Errorf("rule[%d] invalid DST-PORT %q: %w", i, r.Value, err)
			}
			cr.portRanges = ranges
		}
		compiled = append(compiled, cr)
	}
	return &RuleEvaluator{
		rules:         compiled,
		defaultTarget: defaultTarget,
	}, nil
}

// NewStoreRuleEvaluator builds an evaluator for a specific profileID from ProfileStore,
// strictly isolating that profile's Overlay rules from every other profile.
func NewStoreRuleEvaluator(store *ProfileStore, profileID, defaultTarget string) (*RuleEvaluator, error) {
	if store == nil {
		return NewRuleEvaluator(nil, defaultTarget)
	}
	return NewRuleEvaluator(store.EffectiveRules(profileID), defaultTarget)
}

// Evaluate tests a MatchRequest against all compiled rules in priority order.
func (e *RuleEvaluator) Evaluate(req MatchRequest) MatchResult {
	start := time.Now()
	domain := strings.ToLower(strings.TrimSuffix(strings.TrimSpace(req.Domain), "."))
	network := strings.ToLower(strings.TrimSpace(req.Network))
	proc := strings.ToLower(strings.TrimSpace(req.ProcessName))
	geoip := strings.ToUpper(strings.TrimSpace(req.GeoIP))
	geosite := strings.ToLower(strings.TrimSpace(req.GeoSite))

	var parsedAddr netip.Addr
	hasAddr := false
	if ipStr := strings.TrimSpace(req.IP); ipStr != "" {
		if addr, err := netip.ParseAddr(ipStr); err == nil {
			parsedAddr = addr.Unmap()
			hasAddr = true
		}
	}

	for idx, cr := range e.rules {
		r := cr.rule
		matched := false
		reason := ""

		switch r.Type {
		case RuleDomainRegex:
			if domain != "" && cr.regex != nil && cr.regex.MatchString(domain) {
				matched = true
				reason = fmt.Sprintf("domain %q matched regex /%s/", domain, r.Value)
			}
		case RuleDomain:
			targetDomain := strings.ToLower(strings.TrimSuffix(strings.TrimSpace(r.Value), "."))
			if domain != "" && domain == targetDomain {
				matched = true
				reason = fmt.Sprintf("exact domain %q", targetDomain)
			}
		case RuleDomainSuffix:
			suffix := strings.ToLower(strings.TrimPrefix(strings.TrimSuffix(strings.TrimSpace(r.Value), "."), "."))
			if domain != "" && (domain == suffix || strings.HasSuffix(domain, "."+suffix)) {
				matched = true
				reason = fmt.Sprintf("domain suffix %q", suffix)
			}
		case RuleDomainKeyword:
			kw := strings.ToLower(strings.TrimSpace(r.Value))
			if domain != "" && kw != "" && strings.Contains(domain, kw) {
				matched = true
				reason = fmt.Sprintf("domain keyword %q", kw)
			}
		case RuleIPCIDR:
			if !hasAddr {
				// Respect no-resolve (and avoid failing when only domain is provided).
				continue
			}
			if cr.hasPrefix && cr.prefix.Contains(parsedAddr) {
				matched = true
				reason = fmt.Sprintf("ip %s matched CIDR %s", parsedAddr, cr.prefix)
			}
		case RuleGeoIP:
			if r.NoResolve && !hasAddr && geoip == "" {
				continue
			}
			if geoip != "" && geoip == strings.ToUpper(strings.TrimSpace(r.Value)) {
				matched = true
				reason = fmt.Sprintf("geoip %s", geoip)
			}
		case RuleGeoSite:
			if geosite != "" && geosite == strings.ToLower(strings.TrimSpace(r.Value)) {
				matched = true
				reason = fmt.Sprintf("geosite %s", geosite)
			}
		case RuleDstPort:
			if req.Port > 0 && matchPortRanges(req.Port, cr.portRanges) {
				matched = true
				reason = fmt.Sprintf("dst-port %d matched %s", req.Port, r.Value)
			}
		case RuleProcessName:
			if proc != "" && proc == strings.ToLower(strings.TrimSpace(r.Value)) {
				matched = true
				reason = fmt.Sprintf("process %q", r.Value)
			}
		case RuleNetwork:
			if network != "" && network == strings.ToLower(strings.TrimSpace(r.Value)) {
				matched = true
				reason = fmt.Sprintf("network %s", network)
			}
		case RuleMatch:
			matched = true
			reason = "final MATCH fallback"
		}

		if matched {
			ruleCopy := r
			return MatchResult{
				Matched:       true,
				Target:        r.Target,
				MatchedRule:   &ruleCopy,
				RuleIndex:     idx,
				Scope:         r.Scope,
				LatencyMicros: time.Since(start).Microseconds(),
				Reason:        reason,
			}
		}
	}

	return MatchResult{
		Matched:       false,
		Target:        e.defaultTarget,
		RuleIndex:     -1,
		Scope:         ScopeDefault,
		LatencyMicros: time.Since(start).Microseconds(),
		Reason:        "no rule matched; fell back to default target",
	}
}

func parseCIDROrHost(s string) (netip.Prefix, error) {
	trimmed := strings.TrimSpace(s)
	if strings.Contains(trimmed, "/") {
		p, err := netip.ParsePrefix(trimmed)
		if err != nil {
			return netip.Prefix{}, err
		}
		return p.Masked(), nil
	}
	addr, err := netip.ParseAddr(trimmed)
	if err != nil {
		return netip.Prefix{}, err
	}
	addr = addr.Unmap()
	return netip.PrefixFrom(addr, addr.BitLen()), nil
}

func parsePortSpec(spec string) ([]portRange, error) {
	// Accept formats like "443", "8000-9000", "80/443", or "80,443,8000-8080".
	normalized := strings.ReplaceAll(spec, "/", ",")
	parts := strings.Split(normalized, ",")
	out := make([]portRange, 0, len(parts))
	for _, p := range parts {
		t := strings.TrimSpace(p)
		if t == "" {
			continue
		}
		if dash := strings.IndexByte(t, '-'); dash >= 0 {
			lo, err1 := strconv.Atoi(strings.TrimSpace(t[:dash]))
			hi, err2 := strconv.Atoi(strings.TrimSpace(t[dash+1:]))
			if err1 != nil || err2 != nil || lo <= 0 || hi > 65535 || lo > hi {
				return nil, fmt.Errorf("invalid port range %q", t)
			}
			out = append(out, portRange{min: lo, max: hi})
		} else {
			port, err := strconv.Atoi(t)
			if err != nil || port <= 0 || port > 65535 {
				return nil, fmt.Errorf("invalid port %q", t)
			}
			out = append(out, portRange{min: port, max: port})
		}
	}
	if len(out) == 0 {
		return nil, fmt.Errorf("empty port specification")
	}
	return out, nil
}

func matchPortRanges(port int, ranges []portRange) bool {
	for _, r := range ranges {
		if port >= r.min && port <= r.max {
			return true
		}
	}
	return false
}
