package main

import (
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"net/url"
	"strconv"
	"strings"
)

func newID() string {
	b := make([]byte, 8)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

func ParseSubscriptionPayload(rawBody, subID string) []ProxyProfile {
	trimmed := strings.TrimSpace(rawBody)
	if trimmed == "" {
		return nil
	}
	decoded := trimmed
	if !looksLikeProxyLines(trimmed) {
		if d, ok := decodeBase64Safe(trimmed); ok {
			decoded = d
		}
	}
	var out []ProxyProfile
	for _, line := range strings.Split(decoded, "\n") {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") || strings.HasPrefix(line, "//") {
			continue
		}
		if p, ok := ParseSingleURI(line, subID); ok {
			out = append(out, p)
		}
	}
	return out
}

func ParseSingleURI(rawURI, subID string) (ProxyProfile, bool) {
	u := strings.TrimSpace(rawURI)
	lower := strings.ToLower(u)
	switch {
	case strings.HasPrefix(lower, "vless://"):
		return parseVless(u, subID)
	case strings.HasPrefix(lower, "vmess://"):
		return parseVmess(u, subID)
	case strings.HasPrefix(lower, "trojan://"):
		return parseTrojan(u, subID)
	case strings.HasPrefix(lower, "ss://"):
		return parseShadowsocks(u, subID)
	case strings.HasPrefix(lower, "hysteria2://"), strings.HasPrefix(lower, "hy2://"):
		return parseHysteria2(u, subID)
	default:
		return ProxyProfile{}, false
	}
}

func parseVless(rawURI, subID string) (ProxyProfile, bool) {
	parsed, err := url.Parse(rawURI)
	if err != nil || parsed.Hostname() == "" || parsed.User == nil {
		return ProxyProfile{}, false
	}
	port, _ := strconv.Atoi(parsed.Port())
	if port <= 0 {
		port = 443
	}
	q := parsed.Query()
	name := parsed.Fragment
	if name == "" {
		name = fmt.Sprintf("%s:%d", parsed.Hostname(), port)
	}
	netType := q.Get("type")
	if netType == "" {
		netType = "tcp"
	}
	sec := q.Get("security")
	if sec == "" {
		sec = "none"
	}
	return ProxyProfile{
		ID:             newID(),
		Name:           name,
		Protocol:       "VLESS",
		Address:        parsed.Hostname(),
		Port:           port,
		UUIDOrPassword: parsed.User.Username(),
		Network:        netType,
		Security:       sec,
		SNI:            q.Get("sni"),
		Host:           q.Get("host"),
		Path:           q.Get("path"),
		Fingerprint:    q.Get("fp"),
		PublicKey:      q.Get("pbk"),
		ShortID:        q.Get("sid"),
		Flow:           q.Get("flow"),
		ALPN:           q.Get("alpn"),
		RawURI:         rawURI,
		SubscriptionID: subID,
	}, true
}

func parseVmess(rawURI, subID string) (ProxyProfile, bool) {
	payload := strings.TrimSpace(rawURI[len("vmess://"):])
	decoded, ok := decodeBase64Safe(payload)
	if !ok {
		return ProxyProfile{}, false
	}
	var m map[string]any
	if err := json.Unmarshal([]byte(decoded), &m); err != nil {
		return ProxyProfile{}, false
	}
	str := func(k string) string {
		if v, exists := m[k]; exists && v != nil {
			return fmt.Sprintf("%v", v)
		}
		return ""
	}
	addr := str("add")
	id := str("id")
	if addr == "" || id == "" {
		return ProxyProfile{}, false
	}
	port, _ := strconv.Atoi(str("port"))
	if port <= 0 {
		port = 443
	}
	ps := str("ps")
	if ps == "" {
		ps = fmt.Sprintf("%s:%d", addr, port)
	}
	netType := str("net")
	if netType == "" {
		netType = "tcp"
	}
	sec := str("tls")
	if sec == "" {
		sec = "none"
	}
	return ProxyProfile{
		ID:             newID(),
		Name:           ps,
		Protocol:       "VMess",
		Address:        addr,
		Port:           port,
		UUIDOrPassword: id,
		Network:        netType,
		Security:       sec,
		SNI:            str("sni"),
		Host:           str("host"),
		Path:           str("path"),
		Fingerprint:    str("fp"),
		ALPN:           str("alpn"),
		RawURI:         rawURI,
		SubscriptionID: subID,
	}, true
}

func parseTrojan(rawURI, subID string) (ProxyProfile, bool) {
	parsed, err := url.Parse(rawURI)
	if err != nil || parsed.Hostname() == "" || parsed.User == nil {
		return ProxyProfile{}, false
	}
	port, _ := strconv.Atoi(parsed.Port())
	if port <= 0 {
		port = 443
	}
	q := parsed.Query()
	name := parsed.Fragment
	if name == "" {
		name = fmt.Sprintf("%s:%d", parsed.Hostname(), port)
	}
	netType := q.Get("type")
	if netType == "" {
		netType = "tcp"
	}
	sec := q.Get("security")
	if sec == "" {
		sec = "tls"
	}
	sni := q.Get("sni")
	if sni == "" {
		sni = parsed.Hostname()
	}
	return ProxyProfile{
		ID:             newID(),
		Name:           name,
		Protocol:       "Trojan",
		Address:        parsed.Hostname(),
		Port:           port,
		UUIDOrPassword: parsed.User.Username(),
		Network:        netType,
		Security:       sec,
		SNI:            sni,
		Host:           q.Get("host"),
		Path:           q.Get("path"),
		Fingerprint:    q.Get("fp"),
		ALPN:           q.Get("alpn"),
		RawURI:         rawURI,
		SubscriptionID: subID,
	}, true
}

func parseShadowsocks(rawURI, subID string) (ProxyProfile, bool) {
	rest := rawURI[len("ss://"):]
	frag := ""
	if idx := strings.Index(rest, "#"); idx >= 0 {
		frag, _ = url.QueryUnescape(rest[idx+1:])
		rest = rest[:idx]
	}
	if idx := strings.Index(rest, "?"); idx >= 0 {
		rest = rest[:idx]
	}
	var userInfo, hostPort string
	if idx := strings.Index(rest, "@"); idx >= 0 {
		rawUser := rest[:idx]
		if d, ok := decodeBase64Safe(rawUser); ok {
			userInfo = d
		} else {
			userInfo = rawUser
		}
		hostPort = rest[idx+1:]
	} else {
		d, ok := decodeBase64Safe(rest)
		if !ok || !strings.Contains(d, "@") {
			return ProxyProfile{}, false
		}
		parts := strings.SplitN(d, "@", 2)
		userInfo = parts[0]
		hostPort = parts[1]
	}
	methodPass := strings.SplitN(userInfo, ":", 2)
	if len(methodPass) != 2 {
		return ProxyProfile{}, false
	}
	lastColon := strings.LastIndex(hostPort, ":")
	if lastColon <= 0 {
		return ProxyProfile{}, false
	}
	host := hostPort[:lastColon]
	port, err := strconv.Atoi(hostPort[lastColon+1:])
	if err != nil || port <= 0 {
		return ProxyProfile{}, false
	}
	if frag == "" {
		frag = fmt.Sprintf("%s:%d", host, port)
	}
	return ProxyProfile{
		ID:             newID(),
		Name:           frag,
		Protocol:       "Shadowsocks",
		Address:        host,
		Port:           port,
		UUIDOrPassword: methodPass[1],
		Method:         methodPass[0],
		Network:        "tcp",
		Security:       "none",
		RawURI:         rawURI,
		SubscriptionID: subID,
	}, true
}

func parseHysteria2(rawURI, subID string) (ProxyProfile, bool) {
	norm := rawURI
	if strings.HasPrefix(strings.ToLower(norm), "hy2://") {
		norm = "hysteria2://" + norm[len("hy2://"):]
	}
	parsed, err := url.Parse(norm)
	if err != nil || parsed.Hostname() == "" {
		return ProxyProfile{}, false
	}
	port, _ := strconv.Atoi(parsed.Port())
	if port <= 0 {
		port = 443
	}
	q := parsed.Query()
	name := parsed.Fragment
	if name == "" {
		name = fmt.Sprintf("%s:%d", parsed.Hostname(), port)
	}
	auth := ""
	if parsed.User != nil {
		auth = parsed.User.Username()
	}
	sni := q.Get("sni")
	if sni == "" {
		sni = parsed.Hostname()
	}
	return ProxyProfile{
		ID:             newID(),
		Name:           name,
		Protocol:       "Hysteria2",
		Address:        parsed.Hostname(),
		Port:           port,
		UUIDOrPassword: auth,
		Network:        "udp",
		Security:       "tls",
		SNI:            sni,
		ALPN:           "h3",
		RawURI:         rawURI,
		SubscriptionID: subID,
	}, true
}

func ParseUserInfoHeader(header string) (up, down, total, expire int64) {
	for _, part := range strings.Split(header, ";") {
		kv := strings.SplitN(strings.TrimSpace(part), "=", 2)
		if len(kv) != 2 {
			continue
		}
		val, _ := strconv.ParseInt(strings.TrimSpace(kv[1]), 10, 64)
		switch strings.ToLower(strings.TrimSpace(kv[0])) {
		case "upload":
			up = val
		case "download":
			down = val
		case "total":
			total = val
		case "expire":
			expire = val
		}
	}
	return
}

func BuildXrayConfig(p ProxyProfile, settings AppSettings, socksPort, httpPort int) (string, error) {
	primaryDNS := settings.PrimaryDNS
	if primaryDNS == "" {
		primaryDNS = "1.1.1.1"
	}
	secondaryDNS := settings.SecondaryDNS
	if secondaryDNS == "" {
		secondaryDNS = "8.8.8.8"
	}

	var outbound map[string]any
	switch p.Protocol {
	case "VLESS":
		s := map[string]any{
			"address":    p.Address,
			"port":       p.Port,
			"id":         p.UUIDOrPassword,
			"encryption": "none",
		}
		if p.Flow != "" {
			s["flow"] = p.Flow
		}
		outbound = map[string]any{
			"tag":            "proxy",
			"protocol":       "vless",
			"settings":       s,
			"streamSettings": buildStreamSettings(p),
		}
	case "VMess":
		outbound = map[string]any{
			"tag":      "proxy",
			"protocol": "vmess",
			"settings": map[string]any{
				"address":  p.Address,
				"port":     p.Port,
				"id":       p.UUIDOrPassword,
				"security": "auto",
			},
			"streamSettings": buildStreamSettings(p),
		}
	case "Trojan":
		outbound = map[string]any{
			"tag":      "proxy",
			"protocol": "trojan",
			"settings": map[string]any{
				"address":  p.Address,
				"port":     p.Port,
				"password": p.UUIDOrPassword,
			},
			"streamSettings": buildStreamSettings(p),
		}
	case "Shadowsocks":
		method := p.Method
		if method == "" {
			method = "aes-256-gcm"
		}
		outbound = map[string]any{
			"tag":      "proxy",
			"protocol": "shadowsocks",
			"settings": map[string]any{
				"address":  p.Address,
				"port":     p.Port,
				"method":   method,
				"password": p.UUIDOrPassword,
			},
		}
	case "Hysteria2":
		sni := p.SNI
		if sni == "" {
			sni = p.Address
		}
		outbound = map[string]any{
			"tag":      "proxy",
			"protocol": "hysteria",
			"settings": map[string]any{
				"version": 2,
				"address": p.Address,
				"port":    p.Port,
			},
			"streamSettings": map[string]any{
				"network": "hysteria",
				"hysteriaSettings": map[string]any{
					"version": 2,
					"auth":    p.UUIDOrPassword,
				},
				"security": "tls",
				"tlsSettings": map[string]any{
					"serverName": sni,
					"alpn":       []string{"h3"},
				},
			},
		}
	default:
		return "", fmt.Errorf("unsupported protocol: %s", p.Protocol)
	}

	rules := []any{}
	if settings.BlockAds {
		rules = append(rules, map[string]any{
			"type":        "field",
			"outboundTag": "block",
			"domain": []string{
				"domain:doubleclick.net", "domain:googlesyndication.com", "domain:googleadservices.com",
				"domain:adservice.google.com", "domain:ads.facebook.com", "domain:ads.youtube.com",
				"domain:ads.tiktok.com", "domain:yandexadexchange.net", "domain:an.yandex.ru",
			},
		})
	}
	switch settings.RoutingMode {
	case "social_only":
		rules = append(rules,
			map[string]any{
				"type":        "field",
				"outboundTag": "proxy",
				"domain": []string{
					"domain:whatsapp.com", "domain:whatsapp.net", "domain:wa.me",
					"domain:youtube.com", "domain:youtu.be", "domain:googlevideo.com", "domain:ytimg.com", "domain:youtubei.googleapis.com",
					"domain:facebook.com", "domain:fb.com", "domain:fbcdn.net", "domain:fbsbx.com", "domain:messenger.com",
					"domain:instagram.com", "domain:cdninstagram.com",
					"domain:telegram.org", "domain:telegram.me", "domain:t.me", "domain:telegra.ph", "domain:tdesktop.com", "domain:telesco.pe",
					"domain:antigravity.google", "domain:gemini.google.com", "domain:aistudio.google.com", "domain:ai.google.dev",
					"domain:generativelanguage.googleapis.com", "domain:alkalimakersuite-pa.clients6.google.com",
					"domain:googleapis.com", "domain:gstatic.com", "domain:googleusercontent.com", "domain:accounts.google.com", "domain:google.com",
				},
			},
			map[string]any{
				"type":        "field",
				"outboundTag": "proxy",
				"ip": []string{
					"91.108.4.0/22", "91.108.8.0/22", "91.108.12.0/22", "91.108.16.0/22",
					"91.108.20.0/22", "91.108.56.0/22", "149.154.160.0/20", "185.76.151.0/24",
				},
			},
			map[string]any{
				"type":        "field",
				"outboundTag": "direct",
				"network":     []string{"tcp", "udp"},
			},
		)
	case "global":
		rules = append(rules, map[string]any{
			"type":        "field",
			"outboundTag": "proxy",
			"network":     []string{"tcp", "udp"},
		})
	default: // bypass_lan
		rules = append(rules,
			map[string]any{
				"type":        "field",
				"outboundTag": "direct",
				"ip":          []string{"10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8", "169.254.0.0/16"},
			},
			map[string]any{
				"type":        "field",
				"outboundTag": "proxy",
				"network":     []string{"tcp", "udp"},
			},
		)
	}

	cfg := map[string]any{
		"log": map[string]any{"loglevel": "warning"},
		"dns": map[string]any{"servers": []string{primaryDNS, secondaryDNS}},
		"inbounds": []any{
			map[string]any{
				"tag":      "socks-in",
				"listen":   "127.0.0.1",
				"port":     socksPort,
				"protocol": "socks",
				"settings": map[string]any{"auth": "noauth", "udp": true},
				"sniffing": map[string]any{"enabled": true, "destOverride": []string{"http", "tls", "quic"}},
			},
			map[string]any{
				"tag":      "http-in",
				"listen":   "127.0.0.1",
				"port":     httpPort,
				"protocol": "http",
				"sniffing": map[string]any{"enabled": true, "destOverride": []string{"http", "tls", "quic"}},
			},
		},
		"outbounds": []any{
			outbound,
			map[string]any{
				"tag":      "direct",
				"protocol": "freedom",
				"settings": map[string]any{"domainStrategy": "UseIP"},
			},
			map[string]any{
				"tag":      "block",
				"protocol": "blackhole",
			},
		},
		"routing": map[string]any{
			"domainStrategy": "IPIfNonMatch",
			"rules":          rules,
		},
	}

	b, err := json.MarshalIndent(cfg, "", "  ")
	return string(b), err
}

func buildStreamSettings(p ProxyProfile) map[string]any {
	netType := strings.ToLower(p.Network)
	if netType == "" {
		netType = "tcp"
	}
	ss := map[string]any{
		"network": netType,
	}
	switch netType {
	case "ws":
		ws := map[string]any{}
		if p.Path != "" {
			ws["path"] = p.Path
		}
		if p.Host != "" {
			ws["host"] = p.Host
		}
		ss["wsSettings"] = ws
	case "grpc":
		grpc := map[string]any{}
		if p.Path != "" {
			grpc["serviceName"] = p.Path
		}
		ss["grpcSettings"] = grpc
	case "httpupgrade":
		hu := map[string]any{}
		if p.Path != "" {
			hu["path"] = p.Path
		}
		if p.Host != "" {
			hu["host"] = p.Host
		}
		ss["httpupgradeSettings"] = hu
	case "xhttp", "splithttp":
		xh := map[string]any{}
		if p.Path != "" {
			xh["path"] = p.Path
		}
		if p.Host != "" {
			xh["host"] = p.Host
		}
		ss["xhttpSettings"] = xh
	}

	sec := strings.ToLower(p.Security)
	if sec == "" {
		sec = "none"
	}
	ss["security"] = sec
	if sec == "tls" {
		sni := p.SNI
		if sni == "" {
			sni = p.Host
		}
		if sni == "" {
			sni = p.Address
		}
		tlsCfg := map[string]any{"serverName": sni}
		if p.Fingerprint != "" {
			tlsCfg["fingerprint"] = p.Fingerprint
		}
		if p.ALPN != "" {
			var alpn []string
			for _, a := range strings.Split(p.ALPN, ",") {
				if t := strings.TrimSpace(a); t != "" {
					alpn = append(alpn, t)
				}
			}
			if len(alpn) > 0 {
				tlsCfg["alpn"] = alpn
			}
		}
		ss["tlsSettings"] = tlsCfg
	} else if sec == "reality" {
		sni := p.SNI
		if sni == "" {
			sni = p.Address
		}
		fp := p.Fingerprint
		if fp == "" {
			fp = "chrome"
		}
		ss["realitySettings"] = map[string]any{
			"serverName":  sni,
			"fingerprint": fp,
			"publicKey":   p.PublicKey,
			"shortId":     p.ShortID,
			"spiderX":     "/",
		}
	}
	ss["sockopt"] = map[string]any{
		"tcpKeepAliveInterval": 15,
		"tcpFastOpen":          true,
		"domainStrategy":       "UseIPv4",
	}
	return ss
}

func looksLikeProxyLines(s string) bool {
	for _, prefix := range []string{"vless://", "vmess://", "trojan://", "ss://", "hysteria2://", "hy2://"} {
		if strings.Contains(strings.ToLower(s), prefix) {
			return true
		}
	}
	return false
}

func decodeBase64Safe(input string) (string, bool) {
	cleaned := strings.NewReplacer("\n", "", "\r", "", " ", "").Replace(strings.TrimSpace(input))
	if cleaned == "" {
		return "", false
	}
	switch len(cleaned) % 4 {
	case 2:
		cleaned += "=="
	case 3:
		cleaned += "="
	}
	if strings.ContainsAny(cleaned, "-_") {
		b, err := base64.URLEncoding.DecodeString(cleaned)
		if err == nil {
			return string(b), true
		}
	}
	b, err := base64.StdEncoding.DecodeString(cleaned)
	if err != nil {
		return "", false
	}
	return string(b), true
}
