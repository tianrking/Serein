package orchestrator

import (
	"context"
	"net"
	"strconv"
	"sync"
	"time"

	"github.com/w0x7ce/serein/core/ir"
)

// ProbeResult captures the result of a TCP handshake latency probe for a single node.
type ProbeResult struct {
	NodeID    string `json:"node_id"`
	NodeName  string `json:"node_name"`
	Address   string `json:"address"`
	Reachable bool   `json:"reachable"`
	LatencyMs int    `json:"latency_ms"`
	Error     string `json:"error,omitempty"`
	CheckedAt int64  `json:"checked_at"`
}

// ProbeNode measures real TCP handshake latency to node.Server:node.Port within timeout.
func ProbeNode(ctx context.Context, node ir.Node, timeout time.Duration) ProbeResult {
	if timeout <= 0 {
		timeout = 3 * time.Second
	}
	addr := net.JoinHostPort(node.Server, strconv.Itoa(node.Port))
	res := ProbeResult{
		NodeID:    node.ID,
		NodeName:  node.Name,
		Address:   addr,
		CheckedAt: time.Now().Unix(),
	}

	probeCtx, cancel := context.WithTimeout(ctx, timeout)
	defer cancel()

	dialer := &net.Dialer{Timeout: timeout}
	start := time.Now()
	conn, err := dialer.DialContext(probeCtx, "tcp", addr)
	elapsed := time.Since(start)
	if err != nil {
		res.Reachable = false
		res.LatencyMs = -1
		res.Error = err.Error()
		return res
	}
	_ = conn.Close()

	ms := int(elapsed.Milliseconds())
	if ms < 1 {
		ms = 1
	}
	res.Reachable = true
	res.LatencyMs = ms
	return res
}

// ProbeBatch concurrently probes a batch of nodes using a bounded worker pool
// and preserves the input slice ordering in the returned results.
func ProbeBatch(ctx context.Context, nodes []ir.Node, concurrency int, timeout time.Duration) []ProbeResult {
	results := make([]ProbeResult, len(nodes))
	if len(nodes) == 0 {
		return results
	}
	if concurrency <= 0 {
		concurrency = 8
	}
	if concurrency > len(nodes) {
		concurrency = len(nodes)
	}

	type job struct {
		idx  int
		node ir.Node
	}

	jobs := make(chan job, len(nodes))
	for i, n := range nodes {
		jobs <- job{idx: i, node: n}
	}
	close(jobs)

	var wg sync.WaitGroup
	wg.Add(concurrency)
	for w := 0; w < concurrency; w++ {
		go func() {
			defer wg.Done()
			for j := range jobs {
				results[j.idx] = ProbeNode(ctx, j.node, timeout)
			}
		}()
	}
	wg.Wait()
	return results
}
