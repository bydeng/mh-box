package mobile

import (
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/metacubex/mihomo/hub/executor"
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
		false, "", "gvisor",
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

func TestPrepareProfileDnsOverrideIsOptional(t *testing.T) {
	home := t.TempDir()
	copyTree(t, filepath.Join("..", "..", "..", "app", "src", "main", "assets", "rules"), home)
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
		false, "", "gvisor",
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
	    "fallback": [],
	    "respect-rules": true
	  },
	  "hosts": {"router.local": "192.168.1.1"}
	}`
	overridden, err := PrepareProfile(
		imported, home, 1, 2080, 19097, "secret", false, false, false,
		true, overrideJSON, "gvisor",
	)
	if err != nil {
		t.Fatal(err)
	}
	for _, expected := range []string{
		"https://8.8.8.8/dns-query",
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

func TestPrepareProfileAcceptsReviewedRuleAnchorMetadata(t *testing.T) {
	home := t.TempDir()
	content, err := os.ReadFile(filepath.Join("..", "testdata", "valid-rule-anchor.yaml"))
	if err != nil {
		t.Fatal(err)
	}
	normalized, err := PrepareProfile(
		string(content), home, 1, 2080, 19097, "secret", true, false, false,
		false, "", "gvisor",
	)
	if err != nil {
		t.Fatalf("reviewed YAML anchor metadata was rejected: %v", err)
	}
	if strings.Contains(normalized, "rule-anchor") {
		t.Fatalf("template-only rule-anchor leaked into runtime config:\n%s", normalized)
	}
}

func TestPrepareProfileAcceptsMipsTunStack(t *testing.T) {
	content := `proxies:
  - {name: fixture, type: socks5, server: example.com, port: 1080}
proxy-groups:
  - {name: proxy, type: select, proxies: [fixture]}
rules:
  - MATCH,proxy
`
	normalized, err := PrepareProfile(
		content, t.TempDir(), 1, 2080, 19097, "secret", true, false, false,
		false, "", "mips",
	)
	if err != nil {
		t.Fatalf("mips TUN stack was rejected: %v", err)
	}
	if !strings.Contains(normalized, "stack: mips") {
		t.Fatalf("normalized profile did not preserve mips stack:\n%s", normalized)
	}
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

func TestProxyGroupOrderPutsManualGroupsFirstThenRuleOrder(t *testing.T) {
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
