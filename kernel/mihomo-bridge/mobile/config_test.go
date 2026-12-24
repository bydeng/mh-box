package mobile

import (
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/netip"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/metacubex/mihomo/hub/executor"
	"go.yaml.in/yaml/v3"
)

func TestPinnedMihomoAcceptsNativeConfigAndOfflineMrs(t *testing.T) {
	home := t.TempDir()
	copyTree(t, filepath.Join("..", "..", "..", "app", "src", "main", "assets", "rules"), home)
	content, err := os.ReadFile(filepath.Join("..", "testdata", "valid-native.yaml"))
	if err != nil {
		t.Fatal(err)
	}
	if _, err = parse(string(content), home); err != nil {
		t.Fatalf("pinned mihomo rejected native config or offline MRS: %v", err)
	}
}

func TestBundledGeoSiteValidatesGeoSiteRulesOffline(t *testing.T) {
	home := t.TempDir()
	geoSite, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "GeoSite.dat"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "GeoSite.dat"), geoSite, 0o600); err != nil {
		t.Fatal(err)
	}
	country, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "country.mmdb"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "country.mmdb"), country, 0o600); err != nil {
		t.Fatal(err)
	}
	config := `proxies:
  - {name: fixture, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [fixture]}
rules:
  - GEOSITE,google-cn,proxy
  - GEOSITE,cn,DIRECT
  - MATCH,proxy
`
	if _, err = parse(config, home); err != nil {
		t.Fatalf("bundled GeoSite.dat could not validate GEOSITE rules: %v", err)
	}
}

func TestEngineStartsServesControllerAndStops(t *testing.T) {
	mixedPort := freeLocalPort(t)
	controllerPort := freeLocalPort(t)
	config := fmt.Sprintf(`mixed-port: %d
allow-lan: false
bind-address: 127.0.0.1
mode: rule
log-level: warning
ipv6: false
external-controller: 127.0.0.1:%d
secret: lifecycle-test
proxies:
  - {name: unused, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [unused]}
rules:
  - MATCH,DIRECT
tun:
  enable: false
`, mixedPort, controllerPort)
	// mihomo's process-wide cache singleton intentionally stays open across
	// service lifecycles, as it does on Android. Use an OS temp directory
	// without testing.TempDir's strict-at-exit deletion assertion.
	home, err := os.MkdirTemp("", "sbc-mihomo-lifecycle-")
	if err != nil {
		t.Fatal(err)
	}
	if err := Start(config, home); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() {
		_ = Stop()
		_ = os.RemoveAll(home)
	})
	if !IsRunning() {
		t.Fatal("engine reported not running after Start")
	}

	deadline := time.Now().Add(3 * time.Second)
	for {
		request, _ := http.NewRequest("GET", fmt.Sprintf("http://127.0.0.1:%d/version", controllerPort), nil)
		request.Header.Set("Authorization", "Bearer lifecycle-test")
		response, requestErr := http.DefaultClient.Do(request)
		if requestErr == nil {
			response.Body.Close()
			if response.StatusCode == http.StatusOK {
				break
			}
		}
		if time.Now().After(deadline) {
			t.Fatalf("controller did not become ready: %v", requestErr)
		}
		time.Sleep(25 * time.Millisecond)
	}

	if err := Stop(); err != nil {
		t.Fatal(err)
	}
	if IsRunning() {
		t.Fatal("engine reported running after Stop")
	}
	listener, err := net.Listen("tcp", fmt.Sprintf("127.0.0.1:%d", mixedPort))
	if err != nil {
		t.Fatalf("mixed listener was not released by Stop: %v", err)
	}
	listener.Close()
	if err := Start(config, home); err != nil {
		t.Fatalf("engine could not start again after Stop: %v", err)
	}
	if err := Stop(); err != nil {
		t.Fatalf("second Stop failed: %v", err)
	}
}

func TestControllerExposesProxyProviderNodesOutsideTopLevelProxies(t *testing.T) {
	mixedPort := freeLocalPort(t)
	controllerPort := freeLocalPort(t)
	home, err := os.MkdirTemp("", "sbc-mihomo-provider-")
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "provider.yaml"), []byte(`proxies:
  - {name: provider-node, type: socks5, server: example.com, port: 1080}
`), 0o600); err != nil {
		t.Fatal(err)
	}
	config := fmt.Sprintf(`mixed-port: %d
allow-lan: false
bind-address: 127.0.0.1
mode: rule
log-level: warning
ipv6: false
external-controller: 127.0.0.1:%d
secret: provider-test
proxies: []
proxy-providers:
  airport:
    type: file
    path: provider.yaml
proxy-groups:
  - {name: manual, type: select, use: [airport]}
rules:
  - MATCH,manual
tun:
  enable: false
`, mixedPort, controllerPort)
	if err = Start(config, home); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() {
		_ = Stop()
		_ = os.RemoveAll(home)
	})
	deadline := time.Now().Add(3 * time.Second)
	for {
		request, _ := http.NewRequest(
			"GET",
			fmt.Sprintf("http://127.0.0.1:%d/version", controllerPort),
			nil,
		)
		request.Header.Set("Authorization", "Bearer provider-test")
		response, requestErr := http.DefaultClient.Do(request)
		if requestErr == nil {
			response.Body.Close()
			if response.StatusCode == http.StatusOK {
				break
			}
		}
		if time.Now().After(deadline) {
			t.Fatalf("controller did not become ready: %v", requestErr)
		}
		time.Sleep(25 * time.Millisecond)
	}

	proxies := readControllerJSON(t, controllerPort, "provider-test", "/proxies")
	if _, exists := proxies["proxies"].(map[string]any)["provider-node"]; exists {
		t.Fatal("provider node unexpectedly appeared in top-level /proxies")
	}
	providers := readControllerJSON(t, controllerPort, "provider-test", "/providers/proxies")
	provider := providers["providers"].(map[string]any)["airport"].(map[string]any)
	nodes := provider["proxies"].([]any)
	node := nodes[0].(map[string]any)
	if node["name"] != "provider-node" || node["type"] != "Socks5" {
		t.Fatalf("unexpected provider node payload: %#v", node)
	}
}

func readControllerJSON(t *testing.T, port int, secret string, path string) map[string]any {
	t.Helper()
	request, err := http.NewRequest("GET", fmt.Sprintf("http://127.0.0.1:%d%s", port, path), nil)
	if err != nil {
		t.Fatal(err)
	}
	request.Header.Set("Authorization", "Bearer "+secret)
	response, err := http.DefaultClient.Do(request)
	if err != nil {
		t.Fatal(err)
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		t.Fatalf("controller %s returned %s", path, response.Status)
	}
	var payload map[string]any
	if err = json.NewDecoder(response.Body).Decode(&payload); err != nil {
		t.Fatal(err)
	}
	return payload
}

func freeLocalPort(t *testing.T) int {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer listener.Close()
	return listener.Addr().(*net.TCPAddr).Port
}

func TestPrepareProfileOverridesAndroidOwnedSettings(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	imported := `mixed-port: 7890
port: 7891
allow-lan: true
external-controller: 0.0.0.0:9090
secret: user-secret
ipv6: true
external-ui: public
proxies:
  - {name: local, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [local]}
rules:
  - MATCH,proxy
dns:
  enable: true
  ipv6: true
  fake-ip-range6: "fc00::/18"
tun:
  enable: false
  include-package: [com.example]
  auto-redirect: true
iptables:
  enable: true
`
	normalized, err := PrepareProfile(
		imported, home, 42, 2080, 19097, "generated-secret", true, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	for _, expected := range []string{
		"mixed-port: 2080",
		"external-controller: 127.0.0.1:19097",
		"secret: generated-secret",
		"file-descriptor: 42",
		"IP-CIDR,::/0,REJECT",
		"auto-redirect: false",
		"iptables:\n    enable: false",
	} {
		if !strings.Contains(normalized, expected) {
			t.Errorf("normalized profile does not contain %q:\n%s", expected, normalized)
		}
	}
	for _, removed := range []string{"0.0.0.0:9090", "user-secret", "7891", "include-package"} {
		if strings.Contains(normalized, removed) {
			t.Errorf("normalized profile retained Android-owned setting %q:\n%s", removed, normalized)
		}
	}
}

func TestPrepareProfileStripsProfileOwnedListeners(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	imported := `mixed-port: 7890
allow-lan: true
external-controller: 0.0.0.0:9090
secret: user-secret
external-controller-tls: 0.0.0.0:9443
external-controller-unix: /data/user/0/io.singbox.compose/shared_prefs/prefs.xml
external-controller-pipe: \\.\pipe\mihomo
external-controller-cors:
  allow-origins: ["*"]
  allow-private-network: true
ss-config: "ss://YWVzLTEyOC1nY206cGFzcw==@0.0.0.0:8388"
vmess-config: "vmess://example"
tuic-server:
  enable: true
  listen: 0.0.0.0:24443
tls:
  certificate: /tmp/cert.pem
  private-key: /tmp/key.pem
proxies:
  - {name: local, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [local]}
rules:
  - MATCH,proxy
dns:
  enable: true
  listen: 0.0.0.0:5353
  ipv6: true
  fake-ip-range6: "fc00::/18"
tun:
  enable: false
`
	normalized, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "generated-secret", true, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	root := decodeYamlMap(t, normalized)
	for _, key := range []string{
		"external-controller-tls",
		"external-controller-unix",
		"external-controller-pipe",
		"external-controller-cors",
		"ss-config",
		"vmess-config",
		"tuic-server",
		"tls",
	} {
		if _, exists := root[key]; exists {
			t.Errorf("normalized profile retained profile-owned listener field %q:\n%s", key, normalized)
		}
	}
	dns, _ := root["dns"].(map[string]any)
	if _, exists := dns["listen"]; exists {
		t.Errorf("normalized profile retained dns.listen:\n%s", normalized)
	}
}

func TestPrepareProfileRejectsProvidersTargetingBundledAssets(t *testing.T) {
	for _, path := range []string{
		"GeoSite.dat",
		"./rules/mrs/geosite-youtube.mrs",
		"rules/mrs/geosite-youtube.mrs",
		"rules/fakeipfilter-cn.list",
		"country.mmdb",
	} {
		t.Run(path, func(t *testing.T) {
			home := t.TempDir()
			installBundledYoutubeRule(t, home)
			imported := fmt.Sprintf(`proxies:
  - {name: local, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [local]}
proxy-providers:
  shadow:
    type: http
    interval: 3600
    url: "https://provider.example/sub.yaml"
    path: %q
rules:
  - MATCH,proxy
`, path)
			_, err := PrepareProfile(
				imported, home, 1, 2080, 19097, "generated-secret", true, false, false,
				false, "", false, "", "gvisor",
			)
			if err == nil || !strings.Contains(err.Error(), "bundled read-only resource") {
				t.Fatalf("provider path %q was not rejected as a bundled asset: %v", path, err)
			}
		})
	}
}

func TestPrepareProfileAllowsNonReservedProviderPaths(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	imported := `proxies:
  - {name: local, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [local]}
proxy-providers:
  keep:
    type: http
    interval: 3600
    url: "https://provider.example/sub.yaml"
    path: "providers/keep.yaml"
rules:
  - MATCH,proxy
`
	if _, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "generated-secret", true, false, false,
		false, "", false, "", "gvisor",
	); err != nil {
		t.Fatalf("non-reserved provider path was rejected: %v", err)
	}
}

func TestPrepareProfileInjectsYoutubeQuicRuleBeforeYoutubeRules(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	imported := `proxies:
  - {name: upstream, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: Proxy, type: select, proxies: [upstream]}
rule-providers:
  mhbox-youtube:
    type: http
    behavior: domain
    format: mrs
    url: "https://untrusted.example/youtube.mrs"
    path: "untrusted/youtube.mrs"
rules:
  - DOMAIN-SUFFIX,example.com,DIRECT
  - DOMAIN-SUFFIX,youtube.com,Proxy
  - DOMAIN-SUFFIX,googlevideo.com,DIRECT
  - "AND,((RULE-SET,mhbox-youtube),(NETWORK,UDP),(DST-PORT,443)),REJECT"
  - MATCH,Proxy
`
	normalized, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", true, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	root := decodeYamlMap(t, normalized)
	rules := stringList(root["rules"])
	if len(rules) < 4 || rules[0] != ipv6RejectRule {
		t.Fatalf("IPv6 capture rule is not first: %v", rules)
	}
	youtubeIndex := -1
	builtinIndex := -1
	builtinCount := 0
	for index, rule := range rules {
		if strings.EqualFold(rule, builtinYoutubeQuicRule) {
			builtinIndex = index
			builtinCount++
		}
		if strings.Contains(strings.ToLower(rule), "youtube.com") {
			youtubeIndex = index
		}
	}
	if builtinCount != 1 {
		t.Fatalf("expected one deduplicated built-in YouTube QUIC rule, got %d: %v", builtinCount, rules)
	}
	if youtubeIndex < 0 || builtinIndex >= youtubeIndex {
		t.Fatalf("built-in YouTube QUIC rule (%d) must precede profile YouTube rule (%d): %v", builtinIndex, youtubeIndex, rules)
	}

	providers, _ := root["rule-providers"].(map[string]any)
	provider, _ := providers[builtinYoutubeProvider].(map[string]any)
	for field, expected := range map[string]string{
		"type":     "file",
		"behavior": "domain",
		"format":   "mrs",
		"path":     "rules/mrs/geosite-youtube.mrs",
	} {
		if got, _ := provider[field].(string); got != expected {
			t.Fatalf("built-in provider %s=%q, want %q", field, got, expected)
		}
	}
	if strings.Contains(normalized, "untrusted.example") {
		t.Fatalf("imported profile was allowed to replace the bundled YouTube provider:\n%s", normalized)
	}

	reapplied, err := PrepareProfile(
		normalized, home, 1, 2080, 19097, "secret", true, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	reappliedRules := stringList(decodeYamlMap(t, reapplied)["rules"])
	count := 0
	for _, rule := range reappliedRules {
		if strings.EqualFold(rule, builtinYoutubeQuicRule) {
			count++
		}
	}
	if count != 1 {
		t.Fatalf("reapplying PrepareProfile duplicated the built-in rule: %v", reappliedRules)
	}
}

func TestPrepareProfileOverridesOnlyNamedProxyProvider(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	imported := `proxies:
  - {name: local, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [local]}
proxy-providers:
  订阅:
    type: http
    interval: 60
    url: "https://old.example/subscription"
  keep:
    type: http
    interval: 3600
    url: "https://keep.example/providers.yaml"
    path: "providers/keep.yaml"
rules:
  - MATCH,proxy
`
	normalized, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", true, false, false,
		false, "", true, `{"订阅":"https://sub.example/download/%E8%87%AA%E5%BB%BA?target=ClashMeta"}`, "mips",
	)
	if err != nil {
		t.Fatal(err)
	}
	root := decodeYamlMap(t, normalized)
	providers, _ := root["proxy-providers"].(map[string]any)
	overridden, _ := providers["订阅"].(map[string]any)
	if overridden["type"] != "http" || fmt.Sprint(overridden["interval"]) != "1800" {
		t.Fatalf("unexpected overridden provider: %#v", overridden)
	}
	if overridden["url"] != "https://sub.example/download/%E8%87%AA%E5%BB%BA?target=ClashMeta" {
		t.Fatalf("unexpected provider URL: %#v", overridden["url"])
	}
	if overridden["proxy"] != "DIRECT" {
		t.Fatalf("provider proxy=%v, want DIRECT", overridden["proxy"])
	}
	health, _ := overridden["health-check"].(map[string]any)
	if fmt.Sprint(health["enable"]) != "true" ||
		health["url"] != "https://www.gstatic.com/generate_204" ||
		fmt.Sprint(health["interval"]) != "300" {
		t.Fatalf("unexpected provider health-check: %#v", health)
	}
	if _, ok := providers["keep"]; !ok {
		t.Fatalf("override removed unrelated proxy provider: %#v", providers)
	}
}

func TestPrepareProfileDnsOverrideIsOptional(t *testing.T) {
	home := t.TempDir()
	copyTree(t, filepath.Join("..", "..", "..", "app", "src", "main", "assets", "rules"), home)
	geoSite, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "GeoSite.dat"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "GeoSite.dat"), geoSite, 0o600); err != nil {
		t.Fatal(err)
	}
	country, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "country.mmdb"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "country.mmdb"), country, 0o600); err != nil {
		t.Fatal(err)
	}
	imported := `proxies:
  - {name: upstream, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: manual, type: select, proxies: [upstream]}
rules:
  - MATCH,manual
dns:
  enable: true
  nameserver: ["https://dns.example/dns-query"]
`
	preserved, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", false, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(preserved, "dns.example") {
		t.Fatalf("DNS override was off but imported DNS was replaced:\n%s", preserved)
	}
	overrideJSON := `{
	  "dns": {
	    "enable": true,
	    "listen": ":53",
	    "enhanced-mode": "fake-ip",
	    "fake-ip-range": "198.18.0.1/16",
	    "ipv6": true,
	    "nameserver": ["https://8.8.8.8/dns-query"],
	    "default-nameserver": ["223.6.6.6"],
	    "proxy-server-nameserver": ["223.6.6.6"],
	    "fallback": ["1.1.1.1"],
	    "respect-rules": true
	  },
	  "hosts": {"router.local": "192.168.1.1"}
	}`
	overridden, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", false, false, false,
		true, overrideJSON, false, "", "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	for _, expected := range []string{
		"https://8.8.8.8/dns-query#manual",
		"1.1.1.1#manual",
		"geosite:cn",
		"respect-rules: true",
		"router.local: 192.168.1.1",
	} {
		if !strings.Contains(overridden, expected) {
			t.Errorf("built-in DNS override does not contain %q:\n%s", expected, overridden)
		}
	}
	if strings.Contains(overridden, "dns.example") {
		t.Fatalf("built-in DNS override retained imported nameserver:\n%s", overridden)
	}
}

func TestPrepareProfileKeepsPrivateNetworksAndDomainsOutsideProxy(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	geoSite, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "GeoSite.dat"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "GeoSite.dat"), geoSite, 0o600); err != nil {
		t.Fatal(err)
	}
	for _, tc := range []struct {
		mode string
		rule string
	}{
		{"blacklist", "geosite:private"},
		{"rule", "GEOSITE,private,real-ip"},
	} {
		t.Run(tc.mode, func(t *testing.T) {
			imported := fmt.Sprintf(`proxies:
  - {name: upstream, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: manual, type: select, proxies: [upstream]}
rules:
  - MATCH,manual
dns:
  enable: true
  enhanced-mode: fake-ip
  fake-ip-filter-mode: %s
  fake-ip-filter: ["DOMAIN-KEYWORD,time,real-ip"]
  nameserver: [223.5.5.5]
tun:
  enable: true
`, tc.mode)
			normalized, err := PrepareProfile(
				imported, home, 1, 2080, 19097, "secret", true, false, true,
				false, "", false, "", "gvisor",
			)
			if err != nil {
				t.Fatal(err)
			}
			var root map[string]any
			if err = yaml.Unmarshal([]byte(normalized), &root); err != nil {
				t.Fatal(err)
			}
			dns, _ := root["dns"].(map[string]any)
			if !containsString(stringList(dns["fake-ip-filter"]), tc.rule) {
				t.Fatalf("private domain bypass rule %q missing from %v", tc.rule, dns["fake-ip-filter"])
			}
			tun, _ := root["tun"].(map[string]any)
			excluded := stringList(tun["route-exclude-address"])
			for _, expected := range []string{"10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "fe80::/10"} {
				if !containsString(excluded, expected) {
					t.Fatalf("TUN exclusion %q missing from %v", expected, excluded)
				}
			}
		})
	}
}

func TestPrepareProfileDnsOverrideAcceptsChinaGeoSiteInFakeIpFilter(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	geoSite, err := os.ReadFile(filepath.Join("..", "..", "..", "app", "src", "main", "assets", "geodata", "GeoSite.dat"))
	if err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(filepath.Join(home, "GeoSite.dat"), geoSite, 0o600); err != nil {
		t.Fatal(err)
	}
	imported := `proxies:
  - {name: upstream, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: manual, type: select, proxies: [upstream]}
rules:
  - MATCH,manual
`
	overrideJSON := `{
	  "dns": {
	    "enable": true,
	    "enhanced-mode": "fake-ip",
	    "fake-ip-filter-mode": "blacklist",
	    "fake-ip-filter": ["geosite:cn"],
	    "fake-ip-range": "198.18.0.1/16",
	    "nameserver": ["223.5.5.5"],
	    "default-nameserver": ["223.5.5.5"]
	  },
	  "hosts": {}
	}`
	normalized, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", true, false, false,
		true, overrideJSON, false, "", "gvisor",
	)
	if err != nil {
		t.Fatalf("pinned mihomo rejected geosite:cn FakeIP filter: %v", err)
	}
	if !strings.Contains(normalized, "geosite:cn") || !strings.Contains(normalized, "geosite:private") {
		t.Fatalf("expected China and private GeoSite FakeIP bypasses:\n%s", normalized)
	}
}

func TestTunRouteAddressesKeepsFakeIpAndExcludesPrivateNetworks(t *testing.T) {
	config := `ipv6: true
dns:
  enable: true
  ipv6: true
  enhanced-mode: fake-ip
  fake-ip-range: 198.18.0.1/16
  fake-ip-range6: fdfe:dcba:9876::1/64
`
	encoded, err := TunRouteAddresses(config)
	if err != nil {
		t.Fatal(err)
	}
	var routes struct {
		Inet4 []string `json:"inet4"`
		Inet6 []string `json:"inet6"`
	}
	if err = json.Unmarshal([]byte(encoded), &routes); err != nil {
		t.Fatal(err)
	}
	if !routeSetContains(t, routes.Inet4, "198.18.0.1") {
		t.Fatalf("IPv4 capture routes %v do not preserve the FakeIP range", routes.Inet4)
	}
	for _, excluded := range []string{"10.0.0.1", "172.16.0.1", "192.168.1.1"} {
		if routeSetContains(t, routes.Inet4, excluded) {
			t.Fatalf("IPv4 capture routes unexpectedly include private %s: %v", excluded, routes.Inet4)
		}
	}
	if !routeSetContains(t, routes.Inet6, "fdfe:dcba:9876::1234") {
		t.Fatalf("IPv6 capture routes %v do not preserve FakeIP range", routes.Inet6)
	}
	for _, excluded := range []string{"fc00::1", "fe80::1", "ff02::1"} {
		if routeSetContains(t, routes.Inet6, excluded) {
			t.Fatalf("IPv6 capture routes unexpectedly include private %s: %v", excluded, routes.Inet6)
		}
	}
}

func TestPrepareProfileAcceptsReviewedRuleAnchorMetadata(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	content, err := os.ReadFile(filepath.Join("..", "testdata", "valid-rule-anchor.yaml"))
	if err != nil {
		t.Fatal(err)
	}
	normalized, err := PrepareProfile(
		string(content), home, 1, 2080, 19097, "secret", true, false, false,
		false, "", false, "", "gvisor",
	)
	if err != nil {
		t.Fatalf("reviewed YAML anchor metadata was rejected: %v", err)
	}
	if strings.Contains(normalized, "rule-anchor") {
		t.Fatalf("template-only rule-anchor leaked into runtime config:\n%s", normalized)
	}
}

func TestPrepareProfileAcceptsMipsTunStack(t *testing.T) {
	home := t.TempDir()
	installBundledYoutubeRule(t, home)
	content := `proxies:
  - {name: fixture, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [fixture]}
rules:
  - MATCH,proxy
`
	normalized, err := PrepareProfile(
		content, home, 1, 2080, 19097, "secret", true, false, false,
		false, "", false, "", "mips",
	)
	if err != nil {
		t.Fatalf("mips TUN stack was rejected: %v", err)
	}
	if !strings.Contains(normalized, "stack: mips") {
		t.Fatalf("normalized profile did not preserve mips stack:\n%s", normalized)
	}
}

func TestWaitForProviderStartCompletesWithoutCancellation(t *testing.T) {
	done := make(chan struct{})
	close(done)
	canceled := false
	completed, pending := waitForProviderStart(
		done,
		func() { canceled = true },
		20*time.Millisecond,
		20*time.Millisecond,
	)
	if !completed || pending || canceled {
		t.Fatalf("completed=%v pending=%v canceled=%v", completed, pending, canceled)
	}
}

func TestWaitForProviderStartCancelsStalledProvidersWithinGrace(t *testing.T) {
	done := make(chan struct{})
	canceled := make(chan struct{})
	completed, pending := waitForProviderStart(
		done,
		func() {
			close(canceled)
			close(done)
		},
		10*time.Millisecond,
		100*time.Millisecond,
	)
	if completed || pending {
		t.Fatalf("timeout path reported completed=%v pending=%v", completed, pending)
	}
	select {
	case <-canceled:
	default:
		t.Fatal("provider cancellation was not invoked")
	}
}

func TestWaitForProviderStartHandsOffStubbornCleanup(t *testing.T) {
	done := make(chan struct{})
	completed, pending := waitForProviderStart(
		done,
		func() {},
		10*time.Millisecond,
		10*time.Millisecond,
	)
	if completed || !pending {
		t.Fatalf("stubborn provider reported completed=%v pending=%v", completed, pending)
	}
	close(done)
}

func TestPinnedMihomoRejectsUnknownReference(t *testing.T) {
	home := t.TempDir()
	content, err := os.ReadFile(filepath.Join("..", "testdata", "invalid-reference.yaml"))
	if err != nil {
		t.Fatal(err)
	}
	if _, err = parse(string(content), home); err == nil {
		t.Fatal("mihomo unexpectedly accepted a rule that references a missing policy")
	}
}

func TestPinnedMihomoRejectsUnknownTopLevelField(t *testing.T) {
	home := t.TempDir()
	content, err := os.ReadFile(filepath.Join("..", "testdata", "invalid-unknown-field.yaml"))
	if err != nil {
		t.Fatal(err)
	}
	if _, err = parse(string(content), home); err == nil {
		t.Fatal("mihomo validation unexpectedly accepted an unknown top-level field")
	}
}

func TestProxyGroupOrderKeepsManualGroupsFirstThenActualRuleOrder(t *testing.T) {
	content := `proxies:
  - {name: node, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: manual-a, type: select, proxies: [node]}
  - {name: auto-first, type: url-test, proxies: [node], url: "https://example.com", interval: 60}
  - {name: manual-b, type: select, proxies: [node]}
  - {name: fallback-second, type: fallback, proxies: [node], url: "https://example.com", interval: 60}
  - {name: auto-tail, type: url-test, proxies: [node], url: "https://example.com", interval: 60}
rules:
  - DOMAIN,first.example,auto-first
  - DOMAIN,second.example,fallback-second
  - MATCH,auto-tail
`
	cfg, err := executor.ParseWithBytes([]byte(content))
	if err != nil {
		t.Fatal(err)
	}
	got := strings.Join(computeProxyGroupOrder(content, cfg), ",")
	want := "manual-a,manual-b,auto-first,fallback-second,auto-tail"
	if got != want {
		t.Fatalf("unexpected group order: got %s want %s", got, want)
	}
}

func TestProxyGroupOrderUsesManualRuleRegionFallbackHierarchy(t *testing.T) {
	content := `proxies:
  - {name: node-hk, type: socks5, server: hk.example.com, port: 1080}
  - {name: node-us, type: socks5, server: us.example.com, port: 1080}
proxy-groups:
  - {name: "🇺🇸 美国节点", type: select, proxies: [node-us]}
  - {name: "🐟 漏网之鱼", type: select, proxies: ["🚀 节点选择", DIRECT]}
  - {name: "📺 油管视频", type: select, proxies: ["🚀 节点选择", node-hk]}
  - {name: "🍎 苹果服务", type: select, proxies: ["🚀 节点选择", node-us]}
  - {name: "🇭🇰 香港节点", type: select, proxies: [node-hk]}
  - {name: "♻️ 自动选择", type: url-test, proxies: [node-hk, node-us], url: "https://example.com", interval: 60}
  - {name: "🚀 节点选择", type: select, proxies: ["♻️ 自动选择", "🇭🇰 香港节点", "🇺🇸 美国节点"]}
  - {name: "🤖 AI", type: select, proxies: ["🚀 节点选择", node-us]}
rules:
  - DOMAIN-SUFFIX,openai.com,🤖 AI
  - DOMAIN-SUFFIX,apple.com,🍎 苹果服务
  - DOMAIN-SUFFIX,youtube.com,📺 油管视频
  - MATCH,🐟 漏网之鱼
`
	cfg, err := executor.ParseWithBytes([]byte(content))
	if err != nil {
		t.Fatal(err)
	}
	got := strings.Join(computeProxyGroupOrder(content, cfg), ",")
	want := "🚀 节点选择,🤖 AI,🍎 苹果服务,📺 油管视频,🇺🇸 美国节点,🇭🇰 香港节点,♻️ 自动选择,🐟 漏网之鱼"
	if got != want {
		t.Fatalf("unexpected group hierarchy: got %s want %s", got, want)
	}
}

func copyTree(t *testing.T, source string, dest string) {
	t.Helper()
	err := filepath.Walk(source, func(path string, info os.FileInfo, walkErr error) error {
		if walkErr != nil {
			return walkErr
		}
		relative, err := filepath.Rel(source, path)
		if err != nil {
			return err
		}
		target := filepath.Join(dest, "rules", relative)
		if info.IsDir() {
			return os.MkdirAll(target, 0o700)
		}
		if err = os.MkdirAll(filepath.Dir(target), 0o700); err != nil {
			return err
		}
		input, err := os.Open(path)
		if err != nil {
			return err
		}
		defer input.Close()
		output, err := os.Create(target)
		if err != nil {
			return err
		}
		defer output.Close()
		_, err = io.Copy(output, input)
		return err
	})
	if err != nil {
		t.Fatal(err)
	}
}

func installBundledYoutubeRule(t *testing.T, home string) {
	t.Helper()
	source := filepath.Join(
		"..", "..", "..", "app", "src", "main", "assets",
		"rules", "mrs", "geosite-youtube.mrs",
	)
	content, err := os.ReadFile(source)
	if err != nil {
		t.Fatal(err)
	}
	target := filepath.Join(home, "rules", "mrs", "geosite-youtube.mrs")
	if err = os.MkdirAll(filepath.Dir(target), 0o700); err != nil {
		t.Fatal(err)
	}
	if err = os.WriteFile(target, content, 0o600); err != nil {
		t.Fatal(err)
	}
}

func decodeYamlMap(t *testing.T, content string) map[string]any {
	t.Helper()
	var root map[string]any
	if err := yaml.Unmarshal([]byte(content), &root); err != nil {
		t.Fatal(err)
	}
	return root
}

func containsString(values []string, wanted string) bool {
	for _, value := range values {
		if value == wanted {
			return true
		}
	}
	return false
}

func routeSetContains(t *testing.T, routes []string, address string) bool {
	t.Helper()
	ip := netip.MustParseAddr(address)
	for _, raw := range routes {
		prefix, err := netip.ParsePrefix(raw)
		if err != nil {
			t.Fatalf("invalid generated route %q: %v", raw, err)
		}
		if prefix.Contains(ip) {
			return true
		}
	}
	return false
}
