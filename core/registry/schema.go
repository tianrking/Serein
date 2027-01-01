package registry

import (
	"encoding/json"
	"fmt"
	"strings"

	"github.com/w0x7ce/serein/core/ir"
)

// FieldType defines the UI/validation type for a protocol schema field.
type FieldType string

const (
	FieldString   FieldType = "string"
	FieldInt      FieldType = "int"
	FieldBool     FieldType = "bool"
	FieldSelect   FieldType = "select"
	FieldPassword FieldType = "password"
	FieldList     FieldType = "list"
)

// FieldSchema describes a single editable parameter in the Schema-driven Node Editor.
type FieldSchema struct {
	Key         string    `json:"key"`
	Label       string    `json:"label"`
	Type        FieldType `json:"type"`
	Required    bool      `json:"required"`
	Secret      bool      `json:"secret"`
	Default     any       `json:"default,omitempty"`
	Options     []string  `json:"options,omitempty"`
	Placeholder string    `json:"placeholder,omitempty"`
	Description string    `json:"description,omitempty"`
	Group       string    `json:"group,omitempty"` // "basic", "tls", "transport", "advanced"
}

// RegexPreset provides curated, ready-to-use DOMAIN-REGEX templates for Serein's Rule Sandbox.
type RegexPreset struct {
	ID          string `json:"id"`
	Name        string `json:"name"`
	Pattern     string `json:"pattern"`
	Description string `json:"description"`
	SampleMatch string `json:"sample_match"`
}

// ProtocolSchema defines the complete UI, validation, and engine capability metadata for a protocol.
type ProtocolSchema struct {
	Protocol         ir.ProtocolType `json:"protocol"`
	DisplayName      string          `json:"display_name"`
	Summary          string          `json:"summary"`
	Category         string          `json:"category"` // "next-gen", "mainstream", "vpn"
	DefaultEngine    ir.EngineKind   `json:"default_engine"`
	SupportedEngines []ir.EngineKind `json:"supported_engines"`
	EngineBinary     string          `json:"engine_binary,omitempty"`
	SupportsUDP      bool            `json:"supports_udp"`
	DefaultPort      int             `json:"default_port"`
	URISchemes       []string        `json:"uri_schemes,omitempty"`
	Fields           []FieldSchema   `json:"fields"`
}

// SchemaCatalog bundles all protocol schemas and curated regex presets for L1 UI rendering.
type SchemaCatalog struct {
	Version      string           `json:"version"`
	Protocols    []ProtocolSchema `json:"protocols"`
	RegexPresets []RegexPreset    `json:"regex_presets"`
}

// BuiltinRegexPresets returns curated DOMAIN-REGEX patterns for the live Rule Sandbox.
func BuiltinRegexPresets() []RegexPreset {
	return []RegexPreset{
		{
			ID:          "ai-apis",
			Name:        "AI APIs (OpenAI / Anthropic / Gemini)",
			Pattern:     `^(api|chat|claude|generativelanguage)\.(openai|anthropic|googleapis)\.com$`,
			Description: "Matches primary inference API endpoints for OpenAI, Anthropic, and Gemini.",
			SampleMatch: "api.openai.com",
		},
		{
			ID:          "numbered-cdn",
			Name:        "Numbered Edge Nodes",
			Pattern:     `^edge-[0-9]{1,3}\.[a-z0-9-]+\.cdn\.net$`,
			Description: "Matches numbered edge hostnames without overly broad wildcard suffixes.",
			SampleMatch: "edge-12.tokyo.cdn.net",
		},
		{
			ID:          "local-lan",
			Name:        "Local & Intranet Hostnames",
			Pattern:     `^([a-z0-9-]+\.)?(local|lan|home\.arpa|internal)$`,
			Description: "Routes mDNS and private home/corporate intranet names directly.",
			SampleMatch: "nas.home.arpa",
		},
		{
			ID:          "streaming-media",
			Name:        "Streaming CDN Segments",
			Pattern:     `^(r[0-9]+---sn-[a-z0-9-]+\.googlevideo\.com|ipv4-c[0-9]+-.*\.nflxvideo\.net)$`,
			Description: "Matches YouTube and Netflix video segment delivery hosts.",
			SampleMatch: "r3---sn-ab5l6n7s.googlevideo.com",
		},
	}
}

// Catalog returns Serein's complete protocol schema catalog.
func Catalog() SchemaCatalog {
	return SchemaCatalog{
		Version:      "1.0.0",
		RegexPresets: BuiltinRegexPresets(),
		Protocols: []ProtocolSchema{
			{
				Protocol:         ir.ProtocolAnyTLS,
				DisplayName:      "AnyTLS",
				Summary:          "Modern TLS padding & session multiplexing protocol resistant to TLS-in-TLS fingerprinting.",
				Category:         "next-gen",
				DefaultEngine:    ir.EngineOutOfProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineOutOfProcess, ir.EngineInProcess},
				EngineBinary:     "libanytls.so",
				SupportsUDP:      true,
				DefaultPort:      443,
				URISchemes:       []string{"anytls"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Placeholder: "edge.example.com", Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "password", Label: "Password", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "sni", Label: "TLS SNI", Type: FieldString, Placeholder: "edge.example.com", Group: "tls"},
					{Key: "alpn", Label: "ALPN", Type: FieldList, Default: []string{"h2", "http/1.1"}, Group: "tls"},
					{Key: "skip-cert-verify", Label: "Skip Certificate Verification", Type: FieldBool, Default: false, Group: "tls"},
					{Key: "idle_session_check_interval", Label: "Idle Session Check (s)", Type: FieldInt, Default: 30, Group: "advanced"},
					{Key: "idle_session_timeout", Label: "Idle Session Timeout (s)", Type: FieldInt, Default: 30, Group: "advanced"},
					{Key: "min_idle_session", Label: "Min Idle Sessions", Type: FieldInt, Default: 0, Group: "advanced"},
				},
			},
			{
				Protocol:         ir.ProtocolMieru,
				DisplayName:      "Mieru",
				Summary:          "High-obfuscation TCP/UDP encrypted transport with dynamic port ranges and multiplexing.",
				Category:         "next-gen",
				DefaultEngine:    ir.EngineOutOfProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineOutOfProcess},
				EngineBinary:     "libmieru.so",
				SupportsUDP:      true,
				DefaultPort:      2024,
				URISchemes:       []string{"mieru"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Placeholder: "mieru.example.com", Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 2024, Group: "basic"},
					{Key: "username", Label: "Username", Type: FieldString, Required: true, Secret: true, Group: "basic"},
					{Key: "password", Label: "Password", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "transport", Label: "Transport", Type: FieldSelect, Default: "TCP", Options: []string{"TCP", "UDP"}, Group: "transport"},
					{Key: "port_range", Label: "Port Range", Type: FieldString, Placeholder: "20000-20010", Group: "transport"},
					{Key: "multiplexing", Label: "Multiplexing Level", Type: FieldSelect, Default: "MULTIPLEXING_LOW", Options: []string{"MULTIPLEXING_OFF", "MULTIPLEXING_LOW", "MULTIPLEXING_MIDDLE", "MULTIPLEXING_HIGH"}, Group: "advanced"},
				},
			},
			{
				Protocol:         ir.ProtocolVLESS,
				DisplayName:      "VLESS-REALITY",
				Summary:          "Lightweight VLESS transport with XTLS Vision and REALITY TLS camouflage.",
				Category:         "mainstream",
				DefaultEngine:    ir.EngineInProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineInProcess, ir.EngineOutOfProcess},
				SupportsUDP:      true,
				DefaultPort:      443,
				URISchemes:       []string{"vless"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Placeholder: "vless.example.com", Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "uuid", Label: "UUID", Type: FieldPassword, Required: true, Secret: true, Placeholder: "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx", Group: "basic"},
					{Key: "flow", Label: "XTLS Flow", Type: FieldSelect, Default: "xtls-rprx-vision", Options: []string{"", "xtls-rprx-vision"}, Group: "transport"},
					{Key: "network", Label: "Transport Network", Type: FieldSelect, Default: "tcp", Options: []string{"tcp", "ws", "grpc", "httpupgrade"}, Group: "transport"},
					{Key: "sni", Label: "REALITY / TLS SNI", Type: FieldString, Required: true, Placeholder: "www.apple.com", Group: "tls"},
					{Key: "client-fingerprint", Label: "uTLS Fingerprint", Type: FieldSelect, Default: "chrome", Options: []string{"chrome", "firefox", "safari", "ios", "android", "random"}, Group: "tls"},
					{Key: "reality_public_key", Label: "REALITY Public Key", Type: FieldString, Group: "tls"},
					{Key: "reality_short_id", Label: "REALITY Short ID", Type: FieldString, Group: "tls"},
				},
			},
			{
				Protocol:         ir.ProtocolXrayXHTTP,
				DisplayName:      "Xray-XHTTP",
				Summary:          "Next-gen SplitHTTP/XHTTP transport powered by out-of-process Xray engine.",
				Category:         "next-gen",
				DefaultEngine:    ir.EngineOutOfProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineOutOfProcess},
				EngineBinary:     "libxray.so",
				SupportsUDP:      true,
				DefaultPort:      443,
				URISchemes:       []string{"vless"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "uuid", Label: "UUID", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "path", Label: "XHTTP Path", Type: FieldString, Default: "/", Group: "transport"},
					{Key: "host", Label: "Host Header", Type: FieldString, Group: "transport"},
					{Key: "mode", Label: "XHTTP Mode", Type: FieldSelect, Default: "auto", Options: []string{"auto", "packet-up", "stream-up", "stream-one"}, Group: "transport"},
					{Key: "sni", Label: "TLS SNI", Type: FieldString, Group: "tls"},
				},
			},
			{
				Protocol:         ir.ProtocolHysteria2,
				DisplayName:      "Hysteria2",
				Summary:          "QUIC-based high-throughput protocol with Brutal congestion control and Salamander obfs.",
				Category:         "mainstream",
				DefaultEngine:    ir.EngineInProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineInProcess},
				SupportsUDP:      true,
				DefaultPort:      443,
				URISchemes:       []string{"hysteria2", "hy2"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "password", Label: "Auth Password", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "sni", Label: "TLS SNI", Type: FieldString, Group: "tls"},
					{Key: "obfs", Label: "Obfuscation", Type: FieldSelect, Default: "", Options: []string{"", "salamander"}, Group: "transport"},
					{Key: "obfs-password", Label: "Obfs Password", Type: FieldPassword, Secret: true, Group: "transport"},
					{Key: "up", Label: "Upload Bandwidth (Mbps)", Type: FieldString, Default: "50", Group: "advanced"},
					{Key: "down", Label: "Download Bandwidth (Mbps)", Type: FieldString, Default: "200", Group: "advanced"},
					{Key: "skip-cert-verify", Label: "Skip Certificate Verification", Type: FieldBool, Default: false, Group: "tls"},
				},
			},
			{
				Protocol:         ir.ProtocolNaive,
				DisplayName:      "NaiveProxy",
				Summary:          "Chromium network stack HTTPS/QUIC proxy with authentic browser TLS & HTTP/2 fingerprints.",
				Category:         "next-gen",
				DefaultEngine:    ir.EngineOutOfProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineOutOfProcess},
				EngineBinary:     "libnaive.so",
				SupportsUDP:      false,
				DefaultPort:      443,
				URISchemes:       []string{"naive", "naive+https", "naive+quic"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "username", Label: "Username", Type: FieldString, Required: true, Secret: true, Group: "basic"},
					{Key: "password", Label: "Password", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "proto", Label: "Protocol", Type: FieldSelect, Default: "https", Options: []string{"https", "quic"}, Group: "transport"},
					{Key: "padding", Label: "Enable Padding", Type: FieldBool, Default: true, Group: "advanced"},
					{Key: "extra_headers", Label: "Extra HTTP Headers", Type: FieldString, Group: "advanced"},
				},
			},
			{
				Protocol:         ir.ProtocolShadowsocks,
				DisplayName:      "Shadowsocks",
				Summary:          "Fast AEAD and Shadowsocks-2022 encrypted stream & UDP proxy.",
				Category:         "mainstream",
				DefaultEngine:    ir.EngineInProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineInProcess},
				SupportsUDP:      true,
				DefaultPort:      8388,
				URISchemes:       []string{"ss"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 8388, Group: "basic"},
					{Key: "cipher", Label: "Cipher Method", Type: FieldSelect, Required: true, Default: "2022-blake3-aes-128-gcm", Options: []string{"2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305", "aes-256-gcm", "chacha20-ietf-poly1305"}, Group: "basic"},
					{Key: "password", Label: "Password / PSK", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "plugin", Label: "SIP003 Plugin", Type: FieldString, Group: "advanced"},
				},
			},
			{
				Protocol:         ir.ProtocolWireGuard,
				DisplayName:      "WireGuard",
				Summary:          "Modern Curve25519 + ChaCha20Poly1305 stateless Layer-3 VPN tunnel.",
				Category:         "vpn",
				DefaultEngine:    ir.EngineInProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineInProcess},
				SupportsUDP:      true,
				DefaultPort:      51820,
				Fields: []FieldSchema{
					{Key: "server", Label: "Endpoint Host", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Endpoint Port", Type: FieldInt, Required: true, Default: 51820, Group: "basic"},
					{Key: "private-key", Label: "Private Key", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "public-key", Label: "Peer Public Key", Type: FieldString, Required: true, Group: "basic"},
					{Key: "preshared-key", Label: "Pre-Shared Key", Type: FieldPassword, Secret: true, Group: "advanced"},
					{Key: "ip", Label: "Local Tunnel CIDR", Type: FieldString, Required: true, Placeholder: "10.66.0.2/32", Group: "basic"},
					{Key: "mtu", Label: "MTU", Type: FieldInt, Default: 1280, Group: "advanced"},
					{Key: "reserved", Label: "Reserved Bytes", Type: FieldString, Placeholder: "0,0,0", Group: "advanced"},
				},
			},
			{
				Protocol:         ir.ProtocolTrojan,
				DisplayName:      "Trojan",
				Summary:          "TLS-wrapped protocol indistinguishable from standard HTTPS traffic.",
				Category:         "mainstream",
				DefaultEngine:    ir.EngineInProcess,
				SupportedEngines: []ir.EngineKind{ir.EngineInProcess},
				SupportsUDP:      true,
				DefaultPort:      443,
				URISchemes:       []string{"trojan"},
				Fields: []FieldSchema{
					{Key: "server", Label: "Server Address", Type: FieldString, Required: true, Group: "basic"},
					{Key: "port", Label: "Port", Type: FieldInt, Required: true, Default: 443, Group: "basic"},
					{Key: "password", Label: "Password", Type: FieldPassword, Required: true, Secret: true, Group: "basic"},
					{Key: "sni", Label: "TLS SNI", Type: FieldString, Group: "tls"},
					{Key: "alpn", Label: "ALPN", Type: FieldList, Default: []string{"h2", "http/1.1"}, Group: "tls"},
					{Key: "skip-cert-verify", Label: "Skip Certificate Verification", Type: FieldBool, Default: false, Group: "tls"},
				},
			},
		},
	}
}

// GetSchema looks up a ProtocolSchema by ProtocolType.
func GetSchema(proto ir.ProtocolType) (ProtocolSchema, bool) {
	for _, s := range Catalog().Protocols {
		if s.Protocol == proto {
			return s, true
		}
	}
	return ProtocolSchema{}, false
}

// CatalogJSON returns the serialized JSON Schema catalog consumed by Android / Desktop UI layers.
func CatalogJSON() (string, error) {
	b, err := json.MarshalIndent(Catalog(), "", "  ")
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// ValidateNodeAgainstSchema validates required fields of a Canonical IR Node against its ProtocolSchema.
func ValidateNodeAgainstSchema(node ir.Node) error {
	schema, ok := GetSchema(node.Protocol)
	if !ok {
		return fmt.Errorf("unknown protocol schema %q", node.Protocol)
	}
	if strings.TrimSpace(node.Server) == "" {
		return fmt.Errorf("%s node missing server", schema.DisplayName)
	}
	if node.Port <= 0 || node.Port > 65535 {
		return fmt.Errorf("%s node has invalid port %d", schema.DisplayName, node.Port)
	}
	for _, f := range schema.Fields {
		if !f.Required || f.Key == "server" || f.Key == "port" {
			continue
		}
		if f.Secret {
			if strings.TrimSpace(node.Secrets[f.Key]) == "" {
				return fmt.Errorf("%s node missing required secret %q", schema.DisplayName, f.Key)
			}
		} else {
			v, exists := node.Params[f.Key]
			if !exists || strings.TrimSpace(fmt.Sprint(v)) == "" {
				return fmt.Errorf("%s node missing required field %q", schema.DisplayName, f.Key)
			}
		}
	}
	return nil
}
