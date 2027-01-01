package ir

import (
	"encoding/base64"
	"fmt"
	"net"
	"net/url"
	"strconv"
	"strings"
)

// ParseNodeURI parses standard and emerging proxy share URIs into a Canonical IR Vault Node.
// Supported schemes: anytls://, mieru://, vless://, hysteria2://, hy2://, ss://, trojan://, naive:// (and naive+https/naive+quic).
func ParseNodeURI(rawURI string) (*Node, error) {
	trimmed := strings.TrimSpace(rawURI)
	if trimmed == "" {
		return nil, fmt.Errorf("empty node uri")
	}

	schemeIdx := strings.Index(trimmed, "://")
	if schemeIdx <= 0 {
		return nil, fmt.Errorf("invalid node uri: missing scheme")
	}
	scheme := strings.ToLower(trimmed[:schemeIdx])

	switch scheme {
	case "anytls":
		return parseAnyTLSURI(trimmed)
	case "mieru":
		return parseMieruURI(trimmed)
	case "vless":
		return parseVLESSURI(trimmed)
	case "hysteria2", "hy2":
		return parseHysteria2URI(trimmed)
	case "ss":
		return parseShadowsocksURI(trimmed)
	case "trojan":
		return parseTrojanURI(trimmed)
	case "naive", "naive+https", "naive+quic":
		return parseNaiveURI(trimmed, scheme)
	default:
		return nil, fmt.Errorf("unsupported uri scheme %q", scheme)
	}
}

func parseAnyTLSURI(rawURI string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid anytls uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	password := extractPasswordOrUser(u)
	if password == "" {
		return nil, fmt.Errorf("anytls uri missing password")
	}

	q := u.Query()
	params := queryToParams(q)
	if sni := q.Get("sni"); sni != "" {
		params["sni"] = sni
	}
	if alpn := q.Get("alpn"); alpn != "" {
		params["alpn"] = splitCSV(alpn)
	}
	if parseLooseBool(q.Get("insecure")) || parseLooseBool(q.Get("allowInsecure")) {
		params["skip-cert-verify"] = true
	}

	name := extractFragmentName(u, fmt.Sprintf("AnyTLS %s:%d", host, port))
	return buildVaultNode(name, ProtocolAnyTLS, host, port, true, params, map[string]string{
		"password": password,
	}, rawURI), nil
}

func parseMieruURI(rawURI string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid mieru uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	username := ""
	password := ""
	if u.User != nil {
		username = u.User.Username()
		password, _ = u.User.Password()
	}
	if username == "" || password == "" {
		return nil, fmt.Errorf("mieru uri requires username:password")
	}

	q := u.Query()
	params := queryToParams(q)
	transport := strings.ToUpper(q.Get("transport"))
	if transport == "" {
		transport = "TCP"
	}
	params["transport"] = transport
	if mux := q.Get("multiplexing"); mux != "" {
		params["multiplexing"] = mux
	} else {
		params["multiplexing"] = "MULTIPLEXING_LOW"
	}
	if pr := q.Get("port_range"); pr != "" {
		params["port_range"] = pr
	}

	name := extractFragmentName(u, fmt.Sprintf("Mieru %s:%d", host, port))
	return buildVaultNode(name, ProtocolMieru, host, port, transport == "UDP", params, map[string]string{
		"username": username,
		"password": password,
	}, rawURI), nil
}

func parseVLESSURI(rawURI string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid vless uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	uuid := extractPasswordOrUser(u)
	if uuid == "" {
		return nil, fmt.Errorf("vless uri missing uuid")
	}

	q := u.Query()
	params := queryToParams(q)
	security := strings.ToLower(q.Get("security"))
	netType := strings.ToLower(q.Get("type"))
	if netType == "" {
		netType = "tcp"
	}
	params["network"] = netType
	if security != "" {
		params["security"] = security
		if security == "tls" || security == "reality" {
			params["tls"] = true
		}
	}
	if sni := q.Get("sni"); sni != "" {
		params["servername"] = sni
		params["sni"] = sni
	}
	if fp := q.Get("fp"); fp != "" {
		params["client-fingerprint"] = fp
	}
	if flow := q.Get("flow"); flow != "" {
		params["flow"] = flow
	}
	if pbk := q.Get("pbk"); pbk != "" {
		params["reality-opts"] = map[string]any{
			"public-key": pbk,
			"short-id":   q.Get("sid"),
		}
		params["reality_public_key"] = pbk
		params["reality_short_id"] = q.Get("sid")
	}
	if path := q.Get("path"); path != "" {
		params["path"] = path
	}
	if hostHeader := q.Get("host"); hostHeader != "" {
		params["host"] = hostHeader
	}
	if mode := q.Get("mode"); mode != "" {
		params["mode"] = mode
	}

	proto := ProtocolVLESS
	if netType == "xhttp" || netType == "splithttp" {
		proto = ProtocolXrayXHTTP
	}

	name := extractFragmentName(u, fmt.Sprintf("VLESS %s:%d", host, port))
	return buildVaultNode(name, proto, host, port, true, params, map[string]string{
		"uuid": uuid,
	}, rawURI), nil
}

func parseHysteria2URI(rawURI string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid hysteria2 uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	password := extractPasswordOrUser(u)
	if password == "" {
		return nil, fmt.Errorf("hysteria2 uri missing auth password")
	}

	q := u.Query()
	params := queryToParams(q)
	secrets := map[string]string{
		"password": password,
	}
	if obfs := q.Get("obfs"); obfs != "" {
		params["obfs"] = obfs
	}
	if obfsPwd := q.Get("obfs-password"); obfsPwd != "" {
		secrets["obfs-password"] = obfsPwd
		delete(params, "obfs-password")
	}
	if sni := q.Get("sni"); sni != "" {
		params["sni"] = sni
	}
	if parseLooseBool(q.Get("insecure")) {
		params["skip-cert-verify"] = true
	}
	if up := q.Get("upmbps"); up != "" {
		params["up"] = up
	}
	if down := q.Get("downmbps"); down != "" {
		params["down"] = down
	}

	name := extractFragmentName(u, fmt.Sprintf("Hysteria2 %s:%d", host, port))
	return buildVaultNode(name, ProtocolHysteria2, host, port, true, params, secrets, rawURI), nil
}

func parseShadowsocksURI(rawURI string) (*Node, error) {
	// Support both SIP002 (`ss://base64(method:password)@host:port#name`)
	// and legacy (`ss://base64(method:password@host:port)#name`).
	withoutScheme := rawURI[len("ss://"):]
	fragment := ""
	if hashIdx := strings.IndexByte(withoutScheme, '#'); hashIdx >= 0 {
		fragment, _ = url.QueryUnescape(withoutScheme[hashIdx+1:])
		withoutScheme = withoutScheme[:hashIdx]
	}

	var method, password, host string
	var port int
	params := make(map[string]any)

	if strings.Contains(withoutScheme, "@") {
		u, err := url.Parse(rawURI)
		if err != nil {
			return nil, fmt.Errorf("invalid ss uri: %w", err)
		}
		var hpErr error
		host, port, hpErr = extractHostPort(u, 8388)
		if hpErr != nil {
			return nil, hpErr
		}
		if u.User == nil {
			return nil, fmt.Errorf("ss uri missing userinfo")
		}
		if pwd, hasPwd := u.User.Password(); hasPwd {
			method = u.User.Username()
			password = pwd
		} else {
			decoded, err := decodeBase64Flexible(u.User.Username())
			if err != nil {
				return nil, fmt.Errorf("invalid base64 ss userinfo: %w", err)
			}
			parts := strings.SplitN(decoded, ":", 2)
			if len(parts) != 2 {
				return nil, fmt.Errorf("invalid ss method:password format")
			}
			method, password = parts[0], parts[1]
		}
		for k, v := range queryToParams(u.Query()) {
			params[k] = v
		}
	} else {
		// Legacy base64(method:password@host:port)
		queryPart := ""
		if qIdx := strings.IndexByte(withoutScheme, '?'); qIdx >= 0 {
			queryPart = withoutScheme[qIdx+1:]
			withoutScheme = withoutScheme[:qIdx]
		}
		decoded, err := decodeBase64Flexible(withoutScheme)
		if err != nil {
			return nil, fmt.Errorf("invalid legacy ss base64 payload: %w", err)
		}
		atIdx := strings.LastIndexByte(decoded, '@')
		if atIdx < 0 {
			return nil, fmt.Errorf("invalid legacy ss payload: missing @")
		}
		creds := decoded[:atIdx]
		hostPort := decoded[atIdx+1:]
		colonIdx := strings.IndexByte(creds, ':')
		if colonIdx <= 0 {
			return nil, fmt.Errorf("invalid legacy ss credentials")
		}
		method = creds[:colonIdx]
		password = creds[colonIdx+1:]

		var hpErr error
		host, port, hpErr = splitHostPortString(hostPort)
		if hpErr != nil {
			return nil, hpErr
		}
		if queryPart != "" {
			if qv, err := url.ParseQuery(queryPart); err == nil {
				params = queryToParams(qv)
			}
		}
	}

	if method == "" || password == "" {
		return nil, fmt.Errorf("ss uri missing cipher method or password")
	}
	params["cipher"] = method
	name := strings.TrimSpace(fragment)
	if name == "" {
		name = fmt.Sprintf("Shadowsocks %s:%d", host, port)
	}

	return buildVaultNode(name, ProtocolShadowsocks, host, port, true, params, map[string]string{
		"password": password,
	}, rawURI), nil
}

func parseTrojanURI(rawURI string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid trojan uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	password := extractPasswordOrUser(u)
	if password == "" {
		return nil, fmt.Errorf("trojan uri missing password")
	}

	q := u.Query()
	params := queryToParams(q)
	if sni := q.Get("sni"); sni != "" {
		params["sni"] = sni
	}
	if alpn := q.Get("alpn"); alpn != "" {
		params["alpn"] = splitCSV(alpn)
	}
	if parseLooseBool(q.Get("allowInsecure")) || parseLooseBool(q.Get("insecure")) {
		params["skip-cert-verify"] = true
	}

	name := extractFragmentName(u, fmt.Sprintf("Trojan %s:%d", host, port))
	return buildVaultNode(name, ProtocolTrojan, host, port, true, params, map[string]string{
		"password": password,
	}, rawURI), nil
}

func parseNaiveURI(rawURI, scheme string) (*Node, error) {
	u, err := url.Parse(rawURI)
	if err != nil {
		return nil, fmt.Errorf("invalid naive uri: %w", err)
	}
	host, port, err := extractHostPort(u, 443)
	if err != nil {
		return nil, err
	}
	username := ""
	password := ""
	if u.User != nil {
		username = u.User.Username()
		password, _ = u.User.Password()
	}
	if username == "" || password == "" {
		return nil, fmt.Errorf("naive uri requires username:password")
	}

	q := u.Query()
	params := queryToParams(q)
	proto := strings.ToLower(q.Get("proto"))
	if proto == "" {
		if strings.HasSuffix(scheme, "+quic") {
			proto = "quic"
		} else {
			proto = "https"
		}
	}
	params["proto"] = proto
	if q.Get("padding") == "" {
		params["padding"] = true
	} else {
		params["padding"] = parseLooseBool(q.Get("padding"))
	}

	name := extractFragmentName(u, fmt.Sprintf("Naive %s:%d", host, port))
	return buildVaultNode(name, ProtocolNaive, host, port, false, params, map[string]string{
		"username": username,
		"password": password,
	}, rawURI), nil
}

func buildVaultNode(name string, proto ProtocolType, host string, port int, udp bool, params map[string]any, secrets map[string]string, rawURI string) *Node {
	engine := DefaultEngineKind(proto)
	return &Node{
		ID:           DeterministicID("vault", string(proto), name, fmt.Sprintf("%s:%d", host, port)),
		Name:         name,
		Protocol:     proto,
		Server:       host,
		Port:         port,
		Engine:       engine,
		EngineBinary: DefaultEngineBinary(proto),
		SupportsUDP:  udp,
		Params:       params,
		Secrets:      secrets,
		Source:       NodeSourceVault,
		RawURI:       rawURI,
	}
}

func extractHostPort(u *url.URL, defaultPort int) (string, int, error) {
	host := u.Hostname()
	if host == "" {
		return "", 0, fmt.Errorf("missing host in uri")
	}
	if u.Port() == "" {
		return host, defaultPort, nil
	}
	port, err := strconv.Atoi(u.Port())
	if err != nil || port <= 0 || port > 65535 {
		return "", 0, fmt.Errorf("invalid port %q", u.Port())
	}
	return host, port, nil
}

func splitHostPortString(hp string) (string, int, error) {
	host, portStr, err := net.SplitHostPort(hp)
	if err != nil {
		return "", 0, fmt.Errorf("invalid host:port %q: %w", hp, err)
	}
	port, err := strconv.Atoi(portStr)
	if err != nil || port <= 0 || port > 65535 {
		return "", 0, fmt.Errorf("invalid port %q", portStr)
	}
	return host, port, nil
}

func extractPasswordOrUser(u *url.URL) string {
	if u.User == nil {
		return ""
	}
	if pwd, ok := u.User.Password(); ok && pwd != "" {
		if user := u.User.Username(); user != "" {
			return user + ":" + pwd
		}
		return pwd
	}
	return u.User.Username()
}

func extractFragmentName(u *url.URL, fallback string) string {
	if u.Fragment != "" {
		if unescaped, err := url.QueryUnescape(u.Fragment); err == nil && strings.TrimSpace(unescaped) != "" {
			return strings.TrimSpace(unescaped)
		}
		return strings.TrimSpace(u.Fragment)
	}
	return fallback
}

func queryToParams(q url.Values) map[string]any {
	params := make(map[string]any, len(q))
	for k, vals := range q {
		if len(vals) == 1 {
			params[k] = vals[0]
		} else if len(vals) > 1 {
			params[k] = vals
		}
	}
	return params
}

func splitCSV(s string) []string {
	parts := strings.Split(s, ",")
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		if t := strings.TrimSpace(p); t != "" {
			out = append(out, t)
		}
	}
	return out
}

func parseLooseBool(s string) bool {
	switch strings.ToLower(strings.TrimSpace(s)) {
	case "1", "true", "yes", "on":
		return true
	default:
		return false
	}
}

func decodeBase64Flexible(s string) (string, error) {
	cleaned := strings.TrimSpace(s)
	encodings := []*base64.Encoding{
		base64.RawURLEncoding,
		base64.URLEncoding,
		base64.RawStdEncoding,
		base64.StdEncoding,
	}
	for _, enc := range encodings {
		if b, err := enc.DecodeString(cleaned); err == nil {
			return string(b), nil
		}
	}
	return "", fmt.Errorf("unable to decode base64 payload")
}
