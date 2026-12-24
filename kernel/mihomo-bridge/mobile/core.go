// Package mobile is the gomobile-facing boundary for the mihomo engine.
//
// The Android VpnService owns the VPN lifecycle, routes, package filtering and
// TUN descriptor. This package only validates or applies a native mihomo
// configuration to the engine and tears that engine down again.
package mobile

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/netip"
	neturl "net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"github.com/metacubex/mihomo/config"
	"github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/hub"
	"github.com/metacubex/mihomo/hub/executor"
	"github.com/metacubex/mihomo/hub/route"
	LC "github.com/metacubex/mihomo/listener/config"
	"github.com/metacubex/mihomo/listener/sing_tun"
	"github.com/metacubex/mihomo/tunnel"
	"go.yaml.in/yaml/v3"
)

var lifecycle struct {
	sync.Mutex
	running    bool
	home       string
	tun        io.Closer
	groupOrder []string
}

const shutdownConfig = `
mixed-port: 0
allow-lan: false
bind-address: 127.0.0.1
mode: direct
log-level: warning
ipv6: false
proxies: []
proxy-groups: []
rules:
  - MATCH,DIRECT
tun:
  enable: false
dns:
  enable: false
`

const (
	builtinYoutubeProvider = "mhbox-youtube"
	builtinYoutubeQuicRule = "AND,((RULE-SET,mhbox-youtube),(NETWORK,UDP),(DST-PORT,443)),REJECT"
	ipv6RejectRule         = "IP-CIDR,::/0,REJECT"
	providerStartBudget    = 20 * time.Second
	providerCancelGrace    = 3 * time.Second
)

// Version reports the exact engine version linked into the generated AAR.
func Version() string {
	return constant.Version
}

// CheckConfig asks the linked mihomo parser to resolve all providers, proxies,
// policies, rules and native configuration fields. It does not start listeners.
func CheckConfig(configText string, home string) error {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	if lifecycle.running {
		return errors.New("mihomo is running; stop it before validating another configuration")
	}
	_, err := parse(configText, home)
	return err
}

// Start applies a previously validated native configuration. The caller must
// Stop it before releasing or closing the Android VpnService TUN descriptor.
func Start(configText string, home string) (returnErr error) {
	lifecycle.Lock()
	lockOwned := true
	defer func() {
		if recovered := recover(); recovered != nil {
			returnErr = fmt.Errorf("mihomo start recovered a native panic: %v", recovered)
			_ = stopLocked()
		}
		if lockOwned {
			lifecycle.Unlock()
		}
	}()
	if lifecycle.running {
		return errors.New("mihomo is already running")
	}
	cfg, err := parse(configText, home)
	if err != nil {
		return err
	}
	tunOptions := cfg.General.Tun
	lifecycle.groupOrder = computeProxyGroupOrder(configText, cfg)
	manualAndroidTun := tunOptions.Enable && tunOptions.FileDescriptor > 0
	if manualAndroidTun {
		// Match ClashMetaForAndroid's JNI bridge: apply the profile with its
		// built-in TUN disabled, then attach sing-tun directly to VpnService's
		// descriptor using the addresses actually configured on that interface.
		// Letting executor.ApplyConfig start TUN derives addresses from the
		// DNS FakeIP range and may not match Android's tun device.
		tunOptions.Device = sing_tun.InterfaceName
		tunOptions.Stack = cfg.General.Tun.Stack
		tunOptions.AutoRoute = false
		tunOptions.AutoRedirect = false
		tunOptions.AutoDetectInterface = false
		tunOptions.DNSMode = ""
		tunOptions.DNSHijack = []string{"172.19.0.2:53", "[fdfe:dcba:9876::2]:53"}
		tunOptions.Inet4Address = []netip.Prefix{netip.MustParsePrefix("172.19.0.1/30")}
		tunOptions.Inet6Address = []netip.Prefix{netip.MustParsePrefix("fdfe:dcba:9876::1/126")}
		cfg.General.Tun = LC.Tun{Enable: false}
	}
	lifecycle.home = home
	lifecycle.running = true
	applyDone := make(chan struct{})
	applyPanic := make(chan any, 1)
	go func() {
		defer func() {
			if recovered := recover(); recovered != nil {
				applyPanic <- recovered
			}
			close(applyDone)
		}()
		hub.ApplyConfig(cfg)
	}()
	completed, pendingCleanup := waitForProviderStart(
		applyDone,
		func() { cancelProviderLoads(cfg) },
		providerStartBudget,
		providerCancelGrace,
	)
	if pendingCleanup {
		// hub.ApplyConfig is still unwinding after its provider downloads were
		// cancelled. Hand ownership of the lifecycle lock to a background
		// cleanup so the Android caller gets a bounded failure instead of
		// remaining in "connecting" forever. Stop/Start wait on this same lock.
		lockOwned = false
		go func() {
			<-applyDone
			_ = stopLocked()
			lifecycle.Unlock()
		}()
		return providerStartTimeoutError()
	}
	if !completed {
		_ = stopLocked()
		return providerStartTimeoutError()
	}
	select {
	case recovered := <-applyPanic:
		_ = stopLocked()
		return fmt.Errorf("mihomo apply recovered a native panic: %v", recovered)
	default:
	}
	if manualAndroidTun {
		// sing-tun closes the descriptor it receives when it stops or fails
		// after creating its interface. Duplicate the caller's descriptor so
		// the Android side always closes its own copy exactly once.
		engineFd, err := duplicateFileDescriptor(tunOptions.FileDescriptor)
		if err != nil {
			_ = stopLocked()
			return fmt.Errorf("duplicate Android TUN descriptor: %w", err)
		}
		tunOptions.FileDescriptor = engineFd
		closer, err := sing_tun.New(tunOptions, tunnel.Tunnel)
		if err != nil {
			_ = stopLocked()
			return fmt.Errorf("attach Android TUN: %w", err)
		}
		lifecycle.tun = closer
	}
	return nil
}

func waitForProviderStart(
	done <-chan struct{},
	cancel func(),
	budget time.Duration,
	grace time.Duration,
) (completed bool, pendingCleanup bool) {
	timer := time.NewTimer(budget)
	defer timer.Stop()
	select {
	case <-done:
		return true, false
	case <-timer.C:
		cancel()
	}
	graceTimer := time.NewTimer(grace)
	defer graceTimer.Stop()
	select {
	case <-done:
		return false, false
	case <-graceTimer.C:
		return false, true
	}
}

func cancelProviderLoads(cfg *config.Config) {
	closeProvider := func(provider any) {
		if closer, ok := provider.(interface{ Close() error }); ok {
			_ = closer.Close()
		}
	}
	for _, provider := range cfg.Providers {
		closeProvider(provider)
	}
	for _, provider := range cfg.RuleProviders {
		closeProvider(provider)
	}
}

func providerStartTimeoutError() error {
	return fmt.Errorf(
		"mihomo 启动超时：远程规则或代理提供者在 %d 秒内未完成加载，请检查订阅链接或规则缓存",
		int(providerStartBudget/time.Second),
	)
}

// Stop closes the controller, inbound listeners and the engine's reference to
// the TUN descriptor. It is idempotent so Android service cleanup can call it
// from both error and normal shutdown paths.
func Stop() error {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	if !lifecycle.running {
		return nil
	}
	return stopLocked()
}

func stopLocked() error {
	if lifecycle.tun != nil {
		_ = lifecycle.tun.Close()
		lifecycle.tun = nil
	}
	// mihomo's executor.Shutdown closes the TUN but intentionally leaves
	// general inbounds alive for process-level SIGHUP reloads. Applying an
	// empty configuration first closes Mixed/SOCKS/HTTP listeners, old proxies
	// and the controller, which is required because Android reuses its service
	// process for subsequent connections.
	if cfg, err := executor.ParseWithBytes([]byte(shutdownConfig)); err == nil {
		hub.ApplyConfig(cfg)
	} else {
		route.ReCreateServer(&route.Config{})
	}
	executor.Shutdown()
	lifecycle.running = false
	lifecycle.home = ""
	lifecycle.groupOrder = nil
	return nil
}

// ProxyGroupOrder presents groups in a stable, rule-oriented order:
// manual selectors, rule-referenced functional groups in actual rule order,
// region groups, remaining support groups, and catch-all groups last.
func ProxyGroupOrder() string {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	encoded, _ := json.Marshal(lifecycle.groupOrder)
	return string(encoded)
}

func computeProxyGroupOrder(configText string, cfg *config.Config) []string {
	var document struct {
		ProxyGroups []struct {
			Name    string   `yaml:"name"`
			Type    string   `yaml:"type"`
			Proxies []string `yaml:"proxies"`
		} `yaml:"proxy-groups"`
		Rules []string `yaml:"rules"`
	}
	if err := yaml.Unmarshal([]byte(configText), &document); err != nil {
		return nil
	}
	groups := make(map[string]struct {
		kind    string
		proxies []string
	}, len(document.ProxyGroups))
	for _, group := range document.ProxyGroups {
		groups[group.Name] = struct {
			kind    string
			proxies []string
		}{kind: group.Type, proxies: group.Proxies}
	}
	fallback := make(map[string]bool)
	for _, raw := range document.Rules {
		parts := strings.Split(raw, ",")
		if len(parts) < 2 {
			continue
		}
		kind := strings.ToUpper(strings.TrimSpace(parts[0]))
		if kind != "MATCH" && kind != "FINAL" {
			continue
		}
		if target := strings.TrimSpace(parts[1]); target != "" {
			fallback[target] = true
		}
	}
	referenced := make(map[string]bool)
	ruleOrder := make([]string, 0)
	for _, rule := range cfg.Rules {
		adapter := rule.Adapter()
		if _, ok := groups[adapter]; !ok || fallback[adapter] {
			continue
		}
		if !referenced[adapter] {
			referenced[adapter] = true
			ruleOrder = append(ruleOrder, adapter)
		}
	}
	classification := make(map[string]int, len(document.ProxyGroups))
	for _, group := range document.ProxyGroups {
		info := groups[group.Name]
		switch {
		case fallback[group.Name]:
			classification[group.Name] = 4
		case strings.EqualFold(info.kind, "select") &&
			(isManualGroupName(group.Name) ||
				(!isRegionGroup(group.Name) &&
					!referenced[group.Name] &&
					countChildGroups(info.proxies, groups) >= 2)):
			classification[group.Name] = 0
		case isRegionGroup(group.Name):
			classification[group.Name] = 2
		case referenced[group.Name]:
			classification[group.Name] = 1
		default:
			classification[group.Name] = 3
		}
	}
	order := make([]string, 0, len(document.ProxyGroups))
	seen := make(map[string]bool, len(document.ProxyGroups))
	appendGroup := func(name string) {
		if _, ok := groups[name]; ok && !seen[name] {
			seen[name] = true
			order = append(order, name)
		}
	}
	for _, group := range document.ProxyGroups {
		if classification[group.Name] == 0 {
			appendGroup(group.Name)
		}
	}
	for _, name := range ruleOrder {
		if classification[name] == 1 {
			appendGroup(name)
		}
	}
	for _, group := range document.ProxyGroups {
		if classification[group.Name] == 2 {
			appendGroup(group.Name)
		}
	}
	for _, group := range document.ProxyGroups {
		if classification[group.Name] == 3 {
			appendGroup(group.Name)
		}
	}
	for _, group := range document.ProxyGroups {
		if classification[group.Name] == 4 {
			appendGroup(group.Name)
		}
	}
	for _, group := range document.ProxyGroups {
		appendGroup(group.Name)
	}
	return order
}

func countChildGroups(
	proxies []string,
	groups map[string]struct {
		kind    string
		proxies []string
	},
) int {
	count := 0
	seen := make(map[string]bool)
	for _, proxy := range proxies {
		if _, ok := groups[proxy]; ok && !seen[proxy] {
			seen[proxy] = true
			count++
		}
	}
	return count
}

func isManualGroupName(name string) bool {
	lower := strings.ToLower(strings.TrimSpace(name))
	for _, marker := range []string{
		"手动", "节点选择", "代理选择", "选择节点", "主策略", "manual", "select", "proxy",
	} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	return false
}

func isRegionGroup(name string) bool {
	for _, r := range name {
		if r >= 0x1F1E6 && r <= 0x1F1FF {
			return true
		}
	}
	lower := strings.ToLower(name)
	for _, marker := range []string{
		"香港", "澳门", "台湾", "日本", "韩国", "新加坡", "美国", "英国", "德国",
		"法国", "荷兰", "加拿大", "澳大利亚", "澳洲", "俄罗斯", "印度", "土耳其",
		"阿根廷", "巴西", "马来西亚", "泰国", "越南", "菲律宾", "印尼", "迪拜",
		"阿联酋", "以色列", "波兰", "瑞典", "芬兰", "挪威", "丹麦", "瑞士",
	} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	regionCodes := map[string]bool{
		"hk": true, "mo": true, "tw": true, "jp": true, "kr": true, "sg": true,
		"us": true, "uk": true, "gb": true, "de": true, "fr": true, "nl": true,
		"ca": true, "au": true, "ru": true, "in": true, "tr": true, "br": true,
		"my": true, "th": true, "vn": true, "ph": true, "id": true, "ae": true,
		"il": true, "pl": true, "se": true, "fi": true, "no": true, "dk": true,
		"ch": true,
	}
	for _, token := range strings.FieldsFunc(lower, func(r rune) bool {
		return r < 'a' || r > 'z'
	}) {
		if regionCodes[token] {
			return true
		}
	}
	return false
}

// IsRunning is used by the Android adapter as a final lifecycle assertion.
func IsRunning() bool {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	return lifecycle.running
}

// PrepareProfile adapts a complete user-supplied mihomo YAML profile to this
// Android process. Routing, groups, providers, DNS and sniffer settings remain
// owned by the profile. Listener exposure, controller credentials, TUN
// descriptor and IPv6 routing are owned by Android and are therefore replaced.
func PrepareProfile(
	configText string,
	home string,
	tunFd int,
	proxyPort int,
	controllerPort int,
	secret string,
	vpnMode bool,
	allowLan bool,
	ipv6 bool,
	overrideDns bool,
	dnsOverrideJSON string,
	overrideProxyProviders bool,
	proxyProviderOverrideJSON string,
	stack string,
) (string, error) {
	if controllerPort < 1 || controllerPort > 65535 {
		return "", errors.New("invalid controller port")
	}
	if proxyPort < 1 || proxyPort > 65535 {
		return "", errors.New("invalid mixed proxy port")
	}
	if secret == "" {
		return "", errors.New("controller secret must not be empty")
	}
	if stack != "gvisor" && stack != "system" && stack != "mixed" && stack != "mips" {
		return "", fmt.Errorf("unsupported TUN stack %q", stack)
	}
	var root map[string]any
	if err := yaml.Unmarshal([]byte(configText), &root); err != nil {
		return "", fmt.Errorf("invalid mihomo YAML profile: %w", err)
	}
	var original yaml.Node
	if err := yaml.Unmarshal([]byte(configText), &original); err != nil {
		return "", fmt.Errorf("invalid mihomo YAML profile: %w", err)
	}
	originalDns := mappingNodeValue(documentRoot(&original), "dns")
	if root == nil {
		return "", errors.New("mihomo profile is empty")
	}
	// YAML authors commonly keep reusable provider anchors under the top-level
	// "rule-anchor" key. Aliases have already been expanded by yaml.Unmarshal;
	// the key itself is UI/template metadata and has no mihomo runtime meaning.
	// It is widely emitted by Clash Verge and rule generators, so removing this
	// one reviewed metadata key is safe while all real unknown fields stay strict.
	delete(root, "rule-anchor")

	// Only the app-controlled mixed listener and an authenticated loopback
	// controller may be opened by an imported profile.
	if _, exists := root["listeners"]; exists {
		return "", errors.New("imported profile uses listeners; Android supports only the app-controlled mixed listener")
	}
	if tunnels := stringList(root["tunnels"]); len(tunnels) > 0 {
		return "", errors.New("imported profile uses tunnels; they are not supported by the Android lifecycle")
	}
	root["mixed-port"] = proxyPort
	delete(root, "port")
	delete(root, "socks-port")
	delete(root, "redir-port")
	delete(root, "tproxy-port")
	delete(root, "external-ui")
	delete(root, "external-ui-url")
	delete(root, "external-doh-server")
	delete(root, "external-controller-tls")
	delete(root, "external-controller-unix")
	delete(root, "external-controller-pipe")
	delete(root, "external-controller-cors")
	delete(root, "ss-config")
	delete(root, "vmess-config")
	delete(root, "tuic-server")
	delete(root, "tls")
	root["external-controller"] = fmt.Sprintf("127.0.0.1:%d", controllerPort)
	root["secret"] = secret
	root["allow-lan"] = allowLan
	if allowLan {
		root["bind-address"] = "0.0.0.0"
	} else {
		root["bind-address"] = "127.0.0.1"
	}
	root["ipv6"] = ipv6
	root["geodata-mode"] = false
	root["geo-auto-update"] = false
	root["iptables"] = map[string]any{"enable": false}
	if err := applyBuiltinYoutubeQuicRule(root, ipv6); err != nil {
		return "", err
	}
	if overrideProxyProviders {
		if err := applyProxyProviderOverrides(root, proxyProviderOverrideJSON); err != nil {
			return "", err
		}
	}

	resources, err := managedResourcePaths(root, home)
	if err != nil {
		return "", err
	}
	_ = resources // validation happens before returning; paths stay in the managed home.

	dns, _ := root["dns"].(map[string]any)
	if dns == nil {
		dns = map[string]any{}
		root["dns"] = dns
	}
	// Android supplies DNS through the VpnService/TUN portal; never bind the
	// profile-authored listen address on the device.
	delete(dns, "listen")
	dns["ipv6"] = ipv6
	if !ipv6 {
		delete(dns, "fake-ip-range6")
	}
	if overrideDns {
		if err = applyDnsOverride(root, dnsOverrideJSON, ipv6); err != nil {
			return "", err
		}
		if vpnMode {
			if effectiveDns, ok := root["dns"].(map[string]any); ok {
				ensurePrivateDomainBypass(effectiveDns)
			}
		}
	} else if originalDns != nil {
		// nameserver-policy is an ordered map. Re-encoding through map[string]any
		// would alphabetically reorder it, so restore the original YAML node and
		// only apply the Android IPv6 safety fields to it.
		setNodeScalar(originalDns, "ipv6", ipv6)
		deleteNodeMapping(originalDns, "listen")
		if !ipv6 {
			deleteNodeMapping(originalDns, "fake-ip-range6")
		}
		if vpnMode {
			ensurePrivateDomainBypassNode(originalDns)
		}
	} else {
		if vpnMode {
			ensurePrivateDomainBypass(dns)
		}
	}

	profile, _ := root["profile"].(map[string]any)
	if profile == nil {
		profile = map[string]any{}
		root["profile"] = profile
	}
	profile["store-selected"] = false
	profile["store-fake-ip"] = vpnMode

	tun, _ := root["tun"].(map[string]any)
	if tun == nil {
		tun = map[string]any{}
		root["tun"] = tun
	}
	tun["enable"] = vpnMode
	tun["stack"] = stack
	tun["auto-route"] = false
	tun["auto-redirect"] = false
	tun["auto-detect-interface"] = false
	routePlan, err := buildTunRoutePlan(root)
	if err != nil {
		return "", err
	}
	// Keep any profile-authored exclusions, then add the Android-owned
	// private/reserved ranges while preserving configured FakeIP ranges.
	tun["route-exclude-address"] = mergeTunExcludeAddresses(
		tun["route-exclude-address"],
		routePlan.exclude,
	)
	delete(tun, "include-package")
	delete(tun, "exclude-package")
	delete(tun, "include-android-user")
	if vpnMode {
		if tunFd <= 0 {
			return "", errors.New("VPN profile requires a TUN file descriptor")
		}
		tun["file-descriptor"] = tunFd
		tun["dns-mode"] = "disabled"
		tun["dns-hijack"] = []string{"any:53"}
	} else {
		delete(tun, "file-descriptor")
		delete(tun, "dns-hijack")
		delete(tun, "dns-mode")
	}

	normalized, err := yaml.Marshal(root)
	if err != nil {
		return "", fmt.Errorf("encode normalized mihomo profile: %w", err)
	}
	if !overrideDns && originalDns != nil {
		var encoded yaml.Node
		if err = yaml.Unmarshal(normalized, &encoded); err != nil {
			return "", fmt.Errorf("decode normalized mihomo profile: %w", err)
		}
		setNodeValue(documentRoot(&encoded), "dns", originalDns)
		normalized, err = yaml.Marshal(&encoded)
		if err != nil {
			return "", fmt.Errorf("encode normalized mihomo profile: %w", err)
		}
	}
	if _, err = parse(string(normalized), home); err != nil {
		return "", err
	}
	return string(normalized), nil
}

// applyBuiltinYoutubeQuicRule keeps one app-owned, immutable rule in user
// profiles. It must run before the first YouTube rule so an existing proxy
// rule cannot route QUIC/443 around the TCP fallback. The provider is a
// bundled .mrs snapshot, not a remote value from the imported profile.
func applyBuiltinYoutubeQuicRule(root map[string]any, ipv6 bool) error {
	providers := map[string]any{}
	if raw, exists := root["rule-providers"]; exists && raw != nil {
		var ok bool
		providers, ok = raw.(map[string]any)
		if !ok {
			return errors.New("rule-providers must be a mapping")
		}
	}
	providers[builtinYoutubeProvider] = map[string]any{
		"type":     "file",
		"behavior": "domain",
		"format":   "mrs",
		"path":     "rules/mrs/geosite-youtube.mrs",
	}
	root["rule-providers"] = providers

	rules := removeExactRule(stringList(root["rules"]), builtinYoutubeQuicRule)
	if !ipv6 {
		rules = append([]string{ipv6RejectRule}, removeIPv6Reject(rules)...)
	}
	insertAt := 0
	if len(rules) > 0 &&
		strings.EqualFold(strings.TrimSpace(rules[0]), ipv6RejectRule) {
		insertAt = 1
	}
	for index := insertAt; index < len(rules); index++ {
		if isYoutubeRule(rules[index]) {
			insertAt = index
			break
		}
	}
	updated := make([]string, 0, len(rules)+1)
	updated = append(updated, rules[:insertAt]...)
	updated = append(updated, builtinYoutubeQuicRule)
	updated = append(updated, rules[insertAt:]...)
	root["rules"] = updated
	return nil
}

func isYoutubeRule(rule string) bool {
	lower := strings.ToLower(strings.TrimSpace(rule))
	if lower == "" || lower == strings.ToLower(builtinYoutubeQuicRule) {
		return false
	}
	for _, marker := range []string{
		"youtube",
		"googlevideo",
		"youtu.be",
		"ytimg",
	} {
		if strings.Contains(lower, marker) {
			return true
		}
	}
	return false
}

func removeExactRule(rules []string, target string) []string {
	result := make([]string, 0, len(rules))
	for _, rule := range rules {
		if strings.EqualFold(strings.TrimSpace(rule), target) {
			continue
		}
		result = append(result, rule)
	}
	return result
}

// applyProxyProviderOverrides replaces only the named proxy-providers while
// preserving every other provider in the imported profile. The transport,
// intervals, health check and DIRECT bootstrap match the reviewed
// subscription override block and are intentionally not taken from arbitrary
// user input.
func applyProxyProviderOverrides(root map[string]any, rawJSON string) error {
	var overrides map[string]string
	if err := json.Unmarshal([]byte(rawJSON), &overrides); err != nil {
		return fmt.Errorf("decode proxy-provider override: %w", err)
	}
	if len(overrides) == 0 {
		return nil
	}
	providers := map[string]any{}
	if raw, exists := root["proxy-providers"]; exists && raw != nil {
		var ok bool
		providers, ok = raw.(map[string]any)
		if !ok {
			return errors.New("proxy-providers must be a mapping")
		}
	}
	for rawName, rawURL := range overrides {
		name := strings.TrimSpace(rawName)
		subscriptionURL := strings.TrimSpace(rawURL)
		if name == "" || len([]rune(name)) > 64 || strings.ContainsAny(name, "\r\n\x00") {
			return errors.New("proxy-provider override has an invalid name")
		}
		parsed, err := neturl.Parse(subscriptionURL)
		if err != nil || !strings.EqualFold(parsed.Scheme, "https") ||
			parsed.Host == "" || parsed.User != nil {
			return fmt.Errorf("proxy-provider override %q must use a valid HTTPS URL", name)
		}
		providers[name] = map[string]any{
			"type":     "http",
			"interval": 1800,
			"health-check": map[string]any{
				"enable":   true,
				"url":      "https://www.gstatic.com/generate_204",
				"interval": 300,
			},
			"proxy": "DIRECT",
			"url":   subscriptionURL,
		}
	}
	root["proxy-providers"] = providers
	return nil
}

func applyDnsOverride(root map[string]any, rawJSON string, ipv6 bool) error {
	var payload struct {
		DNS   map[string]any `json:"dns"`
		Hosts map[string]any `json:"hosts"`
	}
	if err := json.Unmarshal([]byte(rawJSON), &payload); err != nil {
		return fmt.Errorf("decode DNS override: %w", err)
	}
	if payload.DNS == nil {
		return errors.New("DNS override does not contain a dns mapping")
	}
	payload.DNS["enable"] = true
	payload.DNS["ipv6"] = ipv6
	// Android supplies DNS through the VpnService/TUN portal. Never bind the
	// desktop listen address from the Clash Verge form on the device.
	delete(payload.DNS, "listen")
	if !ipv6 {
		delete(payload.DNS, "fake-ip-range6")
	}
	proxyName, err := dnsOverrideProxy(root)
	if err != nil {
		return err
	}
	nameservers, err := routeDnsServersThroughProxy(
		stringList(payload.DNS["nameserver"]),
		proxyName,
	)
	if err != nil {
		return err
	}
	payload.DNS["nameserver"] = nameservers
	fallback, err := routeDnsServersThroughProxy(
		stringList(payload.DNS["fallback"]),
		proxyName,
	)
	if err != nil {
		return err
	}
	payload.DNS["fallback"] = fallback
	bootstrap := directBootstrapServers(stringList(payload.DNS["default-nameserver"]))
	if len(bootstrap) == 0 {
		bootstrap = []string{"223.6.6.6", "8.8.8.8"}
	}
	payload.DNS["default-nameserver"] = bootstrap
	proxyServerDns := stringList(payload.DNS["proxy-server-nameserver"])
	if len(proxyServerDns) == 0 {
		proxyServerDns = append([]string(nil), bootstrap...)
	}
	payload.DNS["proxy-server-nameserver"] = proxyServerDns
	policy, _ := payload.DNS["nameserver-policy"].(map[string]any)
	if len(policy) == 0 {
		// Preserve smart DNS intent while keeping foreign/default queries on
		// the proxy path: Chinese domains resolve through domestic DoH only.
		payload.DNS["nameserver-policy"] = map[string]any{
			"geosite:cn": []string{
				"https://doh.pub/dns-query",
				"https://dns.alidns.com/dns-query",
			},
		}
	}
	root["dns"] = payload.DNS
	if payload.Hosts == nil {
		payload.Hosts = map[string]any{}
	}
	root["hosts"] = payload.Hosts
	return nil
}

func dnsOverrideProxy(root map[string]any) (string, error) {
	validName := func(value string) bool {
		value = strings.TrimSpace(value)
		return value != "" && !strings.EqualFold(value, "GLOBAL") &&
			!strings.ContainsAny(value, "#&")
	}
	if groups, ok := root["proxy-groups"].([]any); ok {
		for _, raw := range groups {
			group, _ := raw.(map[string]any)
			name, _ := group["name"].(string)
			if validName(name) {
				return name, nil
			}
		}
	}
	if proxies, ok := root["proxies"].([]any); ok {
		for _, raw := range proxies {
			proxy, _ := raw.(map[string]any)
			name, _ := proxy["name"].(string)
			if validName(name) {
				return name, nil
			}
		}
	}
	return "", errors.New("DNS override requires at least one proxy or proxy group for leak-safe resolution")
}

func routeDnsServersThroughProxy(servers []string, proxyName string) ([]string, error) {
	result := make([]string, 0, len(servers))
	for _, raw := range servers {
		server := strings.TrimSpace(raw)
		if server == "" {
			continue
		}
		if strings.EqualFold(server, "system") || strings.EqualFold(server, "local") {
			return nil, fmt.Errorf("main/fallback DNS server %q would bypass the proxy", server)
		}
		if index := strings.LastIndex(server, "#"); index >= 0 {
			fragment := server[index+1:]
			hasProxy := false
			for _, part := range strings.Split(fragment, "&") {
				if part != "" && !strings.Contains(part, "=") {
					hasProxy = true
					break
				}
			}
			if !hasProxy {
				server += "&" + proxyName
			}
		} else {
			server += "#" + proxyName
		}
		result = append(result, server)
	}
	return result, nil
}

func directBootstrapServers(servers []string) []string {
	result := make([]string, 0, len(servers))
	for _, raw := range servers {
		server := strings.TrimSpace(raw)
		lower := strings.ToLower(server)
		if server == "" || lower == "system" || lower == "local" ||
			strings.HasPrefix(lower, "dhcp://") || strings.HasPrefix(lower, "system://") {
			continue
		}
		result = append(result, server)
	}
	return result
}

func ensurePrivateDomainBypass(dns map[string]any) {
	enhanced, _ := dns["enhanced-mode"].(string)
	filterMode, _ := dns["fake-ip-filter-mode"].(string)
	rule, ok := privateDomainBypassRule(enhanced, filterMode)
	if !ok {
		return
	}
	filters := stringList(dns["fake-ip-filter"])
	for _, existing := range filters {
		if strings.EqualFold(strings.TrimSpace(existing), rule) {
			return
		}
	}
	dns["fake-ip-filter"] = append(filters, rule)
}

func ensurePrivateDomainBypassNode(dns *yaml.Node) {
	enhanced := ""
	if node := mappingNodeValue(dns, "enhanced-mode"); node != nil {
		enhanced = node.Value
	}
	filterMode := ""
	if node := mappingNodeValue(dns, "fake-ip-filter-mode"); node != nil {
		filterMode = node.Value
	}
	rule, ok := privateDomainBypassRule(enhanced, filterMode)
	if !ok {
		return
	}
	filters := mappingNodeValue(dns, "fake-ip-filter")
	if filters == nil {
		filters = &yaml.Node{Kind: yaml.SequenceNode, Tag: "!!seq"}
		setNodeValue(dns, "fake-ip-filter", filters)
	}
	if filters.Kind != yaml.SequenceNode {
		// Let the pinned mihomo parser report the profile's invalid field type.
		return
	}
	for _, item := range filters.Content {
		if strings.EqualFold(strings.TrimSpace(item.Value), rule) {
			return
		}
	}
	filters.Content = append(filters.Content, &yaml.Node{
		Kind:  yaml.ScalarNode,
		Tag:   "!!str",
		Value: rule,
	})
}

func privateDomainBypassRule(enhancedMode string, filterMode string) (string, bool) {
	if !strings.EqualFold(strings.TrimSpace(enhancedMode), "fake-ip") {
		return "", false
	}
	switch strings.ToLower(strings.TrimSpace(filterMode)) {
	case "", "blacklist":
		return "geosite:private", true
	case "rule":
		return "GEOSITE,private,real-ip", true
	default:
		// Whitelist mode already resolves every unlisted domain without
		// FakeIP, including private domains.
		return "", false
	}
}

func documentRoot(document *yaml.Node) *yaml.Node {
	if document.Kind == yaml.DocumentNode && len(document.Content) > 0 {
		return document.Content[0]
	}
	return document
}

func mappingNodeValue(mapping *yaml.Node, key string) *yaml.Node {
	if mapping == nil || mapping.Kind != yaml.MappingNode {
		return nil
	}
	for index := 0; index+1 < len(mapping.Content); index += 2 {
		if mapping.Content[index].Value == key {
			return mapping.Content[index+1]
		}
	}
	return nil
}

func setNodeValue(mapping *yaml.Node, key string, value *yaml.Node) {
	if mapping == nil || mapping.Kind != yaml.MappingNode {
		return
	}
	for index := 0; index+1 < len(mapping.Content); index += 2 {
		if mapping.Content[index].Value == key {
			mapping.Content[index+1] = value
			return
		}
	}
	mapping.Content = append(mapping.Content, &yaml.Node{Kind: yaml.ScalarNode, Value: key}, value)
}

func setNodeScalar(mapping *yaml.Node, key string, value any) {
	if mapping == nil || mapping.Kind != yaml.MappingNode {
		return
	}
	encoded, _ := yaml.Marshal(value)
	var node yaml.Node
	_ = yaml.Unmarshal(encoded, &node)
	setNodeValue(mapping, key, documentRoot(&node))
}

func deleteNodeMapping(mapping *yaml.Node, key string) {
	if mapping == nil || mapping.Kind != yaml.MappingNode {
		return
	}
	for index := 0; index+1 < len(mapping.Content); index += 2 {
		if mapping.Content[index].Value == key {
			mapping.Content = append(mapping.Content[:index], mapping.Content[index+2:]...)
			return
		}
	}
}

func parse(configText string, home string) (*config.Config, error) {
	if len(configText) == 0 {
		return nil, errors.New("mihomo configuration is empty")
	}
	if home == "" {
		return nil, errors.New("mihomo home directory is empty")
	}
	absoluteHome, err := filepath.Abs(home)
	if err != nil {
		return nil, fmt.Errorf("resolve mihomo home: %w", err)
	}
	if err = os.MkdirAll(absoluteHome, 0o700); err != nil {
		return nil, fmt.Errorf("create mihomo home: %w", err)
	}
	if err = validateLocalRuleProviders(configText, absoluteHome); err != nil {
		return nil, err
	}
	var strict config.RawConfig
	strictDecoder := yaml.NewDecoder(strings.NewReader(configText))
	strictDecoder.KnownFields(true)
	if err = strictDecoder.Decode(&strict); err != nil {
		return nil, fmt.Errorf("mihomo rejected unknown or mistyped configuration field: %w", err)
	}
	constant.SetHomeDir(absoluteHome)
	cfg, err := executor.ParseWithBytes([]byte(configText))
	if err != nil {
		return nil, fmt.Errorf("mihomo rejected configuration: %w", err)
	}
	return cfg, nil
}

func validateLocalRuleProviders(configText string, home string) error {
	var root map[string]any
	if err := yaml.Unmarshal([]byte(configText), &root); err != nil {
		return fmt.Errorf("decode mihomo YAML: %w", err)
	}
	providers, _ := root["rule-providers"].(map[string]any)
	for name, raw := range providers {
		mapping, _ := raw.(map[string]any)
		if mapping == nil || fmt.Sprint(mapping["type"]) != "file" {
			continue
		}
		path := fmt.Sprint(mapping["path"])
		if path == "" || path == "<nil>" {
			return fmt.Errorf("rule provider %q has no local path", name)
		}
		if !filepath.IsAbs(path) {
			path = filepath.Join(home, path)
		}
		info, err := os.Stat(path)
		if err != nil || info.IsDir() {
			return fmt.Errorf("rule provider %q local file is missing: %s", name, path)
		}
	}
	return nil
}

// bundledAssetPaths are the read-only snapshots installed into the managed
// home by MihomoAssets.ensure(). Profile providers must never overwrite them.
var bundledAssetPaths = map[string]struct{}{
	"GeoSite.dat":                            {},
	"country.mmdb":                           {},
	"rules/.version":                         {},
	"rules/mrs/geosite-category-ads-all.mrs": {},
	"rules/mrs/geosite-cn.mrs":               {},
	"rules/mrs/geoip-cn.mrs":                 {},
	"rules/mrs/geosite-private.mrs":          {},
	"rules/mrs/geosite-microsoft@cn.mrs":     {},
	"rules/mrs/geosite-bilibili.mrs":         {},
	"rules/mrs/geosite-youtube.mrs":          {},
	"rules/mrs/geosite-geolocation-!cn.mrs":  {},
	"rules/mrs/geosite-category-ai-!cn.mrs":  {},
	"rules/mrs/geosite-google.mrs":           {},
	"rules/mrs/geosite-github.mrs":           {},
	"rules/mrs/geosite-onedrive.mrs":         {},
	"rules/mrs/geosite-microsoft.mrs":        {},
	"rules/mrs/geosite-telegram.mrs":         {},
	"rules/mrs/geoip-telegram.mrs":           {},
	"rules/fakeipfilter-cn.list":             {},
	"rules/fakeipfilter-!cn.list":            {},
}

func managedResourcePaths(root map[string]any, home string) ([]string, error) {
	var result []string
	for _, section := range []string{"rule-providers", "proxy-providers"} {
		providers, _ := root[section].(map[string]any)
		for name, raw := range providers {
			mapping, _ := raw.(map[string]any)
			if mapping == nil {
				return nil, fmt.Errorf("%s.%s must be a mapping", section, name)
			}
			rawPath, exists := mapping["path"]
			if !exists {
				if fmt.Sprint(mapping["type"]) == "file" {
					return nil, fmt.Errorf("%s.%s has no path", section, name)
				}
				continue
			}
			path := fmt.Sprint(rawPath)
			if path == "" || filepath.IsAbs(path) {
				return nil, fmt.Errorf("%s.%s path must be relative to the managed home directory", section, name)
			}
			clean := filepath.Clean(path)
			if clean == "." || clean == ".." || strings.HasPrefix(clean, ".."+string(filepath.Separator)) {
				return nil, fmt.Errorf("%s.%s path escapes the managed home directory", section, name)
			}
			if _, reserved := bundledAssetPaths[filepath.ToSlash(clean)]; reserved {
				builtinYoutube := section == "rule-providers" &&
					name == builtinYoutubeProvider &&
					filepath.ToSlash(clean) == "rules/mrs/geosite-youtube.mrs"
				if !builtinYoutube {
					return nil, fmt.Errorf("%s.%s path conflicts with a bundled read-only resource: %s", section, name, clean)
				}
			}
			result = append(result, clean)
		}
	}
	return result, nil
}

func stringList(value any) []string {
	switch values := value.(type) {
	case []any:
		result := make([]string, 0, len(values))
		for _, item := range values {
			result = append(result, fmt.Sprint(item))
		}
		return result
	case []string:
		return append([]string(nil), values...)
	default:
		return []string{}
	}
}

func removeIPv6Reject(rules []string) []string {
	result := rules[:0]
	for _, rule := range rules {
		if strings.EqualFold(strings.TrimSpace(rule), "IP-CIDR,::/0,REJECT") {
			continue
		}
		result = append(result, rule)
	}
	return result
}
