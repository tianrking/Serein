package registry

import (
	"context"
	"encoding/json"
	"net"
	"testing"

	"github.com/w0x7ce/serein/core/ir"
)

type stubOutbound struct {
	tag   string
	proto ir.ProtocolType
}

func (s *stubOutbound) Tag() string               { return s.tag }
func (s *stubOutbound) Protocol() ir.ProtocolType { return s.proto }
func (s *stubOutbound) DialContext(ctx context.Context, network, addr string) (net.Conn, error) {
	return nil, nil
}
func (s *stubOutbound) Close() error { return nil }

func TestSchemaCatalogCompleteness(t *testing.T) {
	expected := []ir.ProtocolType{
		ir.ProtocolAnyTLS,
		ir.ProtocolMieru,
		ir.ProtocolVLESS,
		ir.ProtocolXrayXHTTP,
		ir.ProtocolHysteria2,
		ir.ProtocolNaive,
		ir.ProtocolShadowsocks,
		ir.ProtocolWireGuard,
		ir.ProtocolTrojan,
	}
	for _, p := range expected {
		schema, ok := GetSchema(p)
		if !ok {
			t.Errorf("missing schema for protocol %q", p)
			continue
		}
		if schema.DisplayName == "" || len(schema.Fields) == 0 {
			t.Errorf("schema %q incomplete: %+v", p, schema)
		}
	}

	raw, err := CatalogJSON()
	if err != nil {
		t.Fatalf("CatalogJSON error: %v", err)
	}
	var parsed SchemaCatalog
	if err := json.Unmarshal([]byte(raw), &parsed); err != nil {
		t.Fatalf("CatalogJSON invalid json: %v", err)
	}
	if len(parsed.RegexPresets) < 3 {
		t.Fatalf("expected curated regex presets, got %d", len(parsed.RegexPresets))
	}
	for _, preset := range parsed.RegexPresets {
		v := ir.TestRegex(preset.Pattern, preset.SampleMatch)
		if !v.Valid || !v.Matched {
			t.Errorf("regex preset %q failed self-test against %q: %+v", preset.ID, preset.SampleMatch, v)
		}
	}
}

func TestValidateNodeAgainstSchema(t *testing.T) {
	node := ir.Node{
		Name:     "AnyTLS-Demo",
		Protocol: ir.ProtocolAnyTLS,
		Server:   "anytls.example.com",
		Port:     443,
		Secrets:  map[string]string{"password": "secret"},
	}
	if err := ValidateNodeAgainstSchema(node); err != nil {
		t.Fatalf("expected valid node, got %v", err)
	}

	delete(node.Secrets, "password")
	if err := ValidateNodeAgainstSchema(node); err == nil {
		t.Fatalf("expected validation error when secret password missing")
	}
}

func TestOutboundRegistry(t *testing.T) {
	reg := NewOutboundRegistry()
	err := reg.Register(ir.ProtocolAnyTLS, func(node ir.Node) (CustomOutbound, error) {
		return &stubOutbound{tag: node.Name, proto: node.Protocol}, nil
	})
	if err != nil {
		t.Fatalf("Register failed: %v", err)
	}
	if !reg.Has(ir.ProtocolAnyTLS) {
		t.Fatalf("expected Has(anytls) to be true")
	}
	ob, err := reg.Resolve(ir.Node{Name: "Edge1", Protocol: ir.ProtocolAnyTLS})
	if err != nil {
		t.Fatalf("Resolve failed: %v", err)
	}
	if ob.Tag() != "Edge1" || ob.Protocol() != ir.ProtocolAnyTLS {
		t.Fatalf("unexpected resolved outbound: %+v", ob)
	}
	reg.Unregister(ir.ProtocolAnyTLS)
	if _, err := reg.Resolve(ir.Node{Name: "Edge1", Protocol: ir.ProtocolAnyTLS}); err == nil {
		t.Fatalf("expected error after Unregister")
	}
}
