package main

import (
	"strings"
	"testing"
)

func TestParseVlessRealityAndBuildXrayV26(t *testing.T) {
	uri := "vless://11111111-2222-3333-4444-555555555555@example.com:443?type=tcp&security=reality&sni=www.google.com&fp=chrome&pbk=abc123&sid=01#Germany"
	p, ok := ParseSingleURI(uri, "")
	if !ok {
		t.Fatal("failed to parse VLESS URI")
	}
	if p.Protocol != "VLESS" || p.PublicKey != "abc123" {
		t.Fatalf("unexpected profile: %+v", p)
	}
	cfg, err := BuildXrayConfig(p, AppSettings{RoutingMode: "bypass_lan"}, 10808, 10809)
	if err != nil {
		t.Fatalf("BuildXrayConfig error: %v", err)
	}
	if strings.Contains(cfg, `"vnext"`) {
		t.Fatal("config must use flat settings, not vnext")
	}
	if !strings.Contains(cfg, `"address": "example.com"`) {
		t.Fatal("missing flat address in config")
	}
}
