package registry

import (
	"context"
	"fmt"
	"net"
	"slices"
	"strings"
	"sync"

	"github.com/w0x7ce/serein/core/ir"
)

// CustomOutbound represents an in-process Track A protocol outbound implementation
// registered externally without forking upstream router core code.
type CustomOutbound interface {
	Tag() string
	Protocol() ir.ProtocolType
	DialContext(ctx context.Context, network, addr string) (net.Conn, error)
	Close() error
}

// CustomOutboundFactory instantiates a CustomOutbound from a Canonical IR Node.
type CustomOutboundFactory func(node ir.Node) (CustomOutbound, error)

// OutboundRegistry provides thread-safe registration and resolution for pluggable Go protocols.
type OutboundRegistry struct {
	mu        sync.RWMutex
	factories map[ir.ProtocolType]CustomOutboundFactory
}

// NewOutboundRegistry creates a fresh isolated OutboundRegistry.
func NewOutboundRegistry() *OutboundRegistry {
	return &OutboundRegistry{
		factories: make(map[ir.ProtocolType]CustomOutboundFactory),
	}
}

// DefaultRegistry is the global registry where external Go protocol packages can
// self-register in init() without modifying Serein core code.
var DefaultRegistry = NewOutboundRegistry()

// Register binds a protocol type to its CustomOutboundFactory.
func (r *OutboundRegistry) Register(protocol ir.ProtocolType, factory CustomOutboundFactory) error {
	proto := ir.ProtocolType(strings.ToLower(strings.TrimSpace(string(protocol))))
	if proto == "" {
		return fmt.Errorf("protocol cannot be empty")
	}
	if factory == nil {
		return fmt.Errorf("factory for protocol %q cannot be nil", proto)
	}
	r.mu.Lock()
	defer r.mu.Unlock()
	r.factories[proto] = factory
	return nil
}

// Unregister removes a protocol factory from the registry.
func (r *OutboundRegistry) Unregister(protocol ir.ProtocolType) {
	proto := ir.ProtocolType(strings.ToLower(strings.TrimSpace(string(protocol))))
	r.mu.Lock()
	defer r.mu.Unlock()
	delete(r.factories, proto)
}

// Has reports whether a factory is registered for the given protocol.
func (r *OutboundRegistry) Has(protocol ir.ProtocolType) bool {
	proto := ir.ProtocolType(strings.ToLower(strings.TrimSpace(string(protocol))))
	r.mu.RLock()
	defer r.mu.RUnlock()
	_, ok := r.factories[proto]
	return ok
}

// Resolve instantiates a CustomOutbound for the given Canonical IR Node.
func (r *OutboundRegistry) Resolve(node ir.Node) (CustomOutbound, error) {
	proto := ir.ProtocolType(strings.ToLower(strings.TrimSpace(string(node.Protocol))))
	r.mu.RLock()
	factory, ok := r.factories[proto]
	r.mu.RUnlock()
	if !ok {
		return nil, fmt.Errorf("no custom outbound factory registered for protocol %q", proto)
	}
	return factory(node)
}

// ListProtocols returns all registered protocol types in deterministic sorted order.
func (r *OutboundRegistry) ListProtocols() []ir.ProtocolType {
	r.mu.RLock()
	defer r.mu.RUnlock()
	out := make([]ir.ProtocolType, 0, len(r.factories))
	for p := range r.factories {
		out = append(out, p)
	}
	slices.Sort(out)
	return out
}

// Register registers a protocol on DefaultRegistry.
func Register(protocol ir.ProtocolType, factory CustomOutboundFactory) error {
	return DefaultRegistry.Register(protocol, factory)
}

// Resolve resolves a node through DefaultRegistry.
func Resolve(node ir.Node) (CustomOutbound, error) {
	return DefaultRegistry.Resolve(node)
}
