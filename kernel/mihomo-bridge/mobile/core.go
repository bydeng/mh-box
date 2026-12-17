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
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"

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
	defer lifecycle.Unlock()
	if lifecycle.running {
		return errors.New("mihomo is already running")
	}
	cfg, err := parse(configText, home)
	if err != nil {
		return err
	}
	defer func() {
		if recovered := recover(); recovered != nil {
			returnErr = fmt.Errorf("mihomo start recovered a native panic: %v", recovered)
			_ = stopLocked()
		}
	}()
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
	hub.ApplyConfig(cfg)
	if manualAndroidTun {
		closer, err := sing_tun.New(tunOptions, tunnel.Tunnel)
		if err != nil {
			_ = stopLocked()
			return fmt.Errorf("attach Android TUN: %w", err)
		}
		lifecycle.tun = closer
	}
	return nil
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

// ProxyGroupOrder returns policy groups in UI order: manual Selector groups
// first in profile order, then remaining groups in the order their first rule
// references them. Unreferenced groups follow in profile order.
func ProxyGroupOrder() string {
	lifecycle.Lock()
	defer lifecycle.Unlock()
	encoded, _ := json.Marshal(lifecycle.groupOrder)
	return string(encoded)
}

func computeProxyGroupOrder(configText string, cfg *config.Config) []string {
	var document struct {
		ProxyGroups []struct {
			Name string `yaml:"name"`
			Type string `yaml:"type"`
		} `yaml:"proxy-groups"`
	}
	if err := yaml.Unmarshal([]byte(configText), &document); err != nil {
		return nil
	}
	order := make([]string, 0, len(document.ProxyGroups))
	seen := map[string]bool{}
	for _, group := range document.ProxyGroups {
		if strings.EqualFold(group.Type, "select") && !seen[group.Name] {
			seen[group.Name] = true
			order = append(order, group.Name)
		}
	}
	for _, rule := range cfg.Rules {
		adapter := rule.Adapter()
		if adapter != "" && !seen[adapter] {
			// Only policy groups belong in this order, not DIRECT/REJECT or a
			// proxy node targeted directly by a rule.
			for _, group := range document.ProxyGroups {
				if adapter == group.Name {
					seen[adapter] = true
					order = append(order, adapter)
					break
				}
			}
		}
	}
	for _, group := range document.ProxyGroups {
		if !seen[group.Name] {
			seen[group.Name] = true
			order = append(order, group.Name)
		}
	}
	return order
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

	rules := stringList(root["rules"])
	if !ipv6 {
		rules = append([]string{"IP-CIDR,::/0,REJECT"}, removeIPv6Reject(rules)...)
	}
	root["rules"] = rules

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
	root["dns"] = payload.DNS
	if payload.Hosts == nil {
		payload.Hosts = map[string]any{}
	}
	root["hosts"] = payload.Hosts
	return nil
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

const builtInRuleCommit = "76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08"

func applyBuiltInDns(root map[string]any, directRaw string, remoteRaw string, ipv6 bool) error {
	direct, err := normalizeDnsAddress(directRaw, "")
	if err != nil {
		return fmt.Errorf("invalid direct DNS: %w", err)
	}
	dialProxy, err := firstPolicyProxy(root)
	if err != nil {
		return err
	}
	remote, err := normalizeDnsAddress(remoteRaw, dialProxy)
	if err != nil {
		return fmt.Errorf("invalid remote DNS: %w", err)
	}

	providers, _ := root["rule-providers"].(map[string]any)
	if providers == nil {
		providers = map[string]any{}
		root["rule-providers"] = providers
	}
	type definition struct {
		name, behavior, asset, path string
	}
	definitions := []definition{
		{"sbc-dns-ms-cn", "domain", "geosite-microsoft@cn.mrs", "geo/geosite/microsoft@cn.mrs"},
		{"sbc-dns-bilibili", "domain", "geosite-bilibili.mrs", "geo/geosite/bilibili.mrs"},
		{"sbc-dns-cn", "domain", "geosite-cn.mrs", "geo/geosite/cn.mrs"},
		{"sbc-dns-private", "domain", "geosite-private.mrs", "geo/geosite/private.mrs"},
		{"sbc-dns-not-cn", "domain", "geosite-geolocation-!cn.mrs", "geo/geosite/geolocation-!cn.mrs"},
	}
	for _, item := range definitions {
		providers[item.name] = map[string]any{
			"type":     "http",
			"behavior": item.behavior,
			"format":   "mrs",
			"url":      fmt.Sprintf("https://raw.githubusercontent.com/MetaCubeX/meta-rules-dat/%s/%s", builtInRuleCommit, item.path),
			"path":     "rules/mrs/" + item.asset,
			"interval": 604800,
			"proxy":    dialProxy,
		}
	}
	providers["sbc-dns-fake-cn"] = map[string]any{
		"type": "file", "behavior": "classical", "format": "text",
		"path": "rules/fakeipfilter-cn.list",
	}
	providers["sbc-dns-fake-foreign"] = map[string]any{
		"type": "file", "behavior": "classical", "format": "text",
		"path": "rules/fakeipfilter-!cn.list",
	}

	policy := map[string]any{
		"rule-set:sbc-dns-ms-cn":        direct,
		"rule-set:sbc-dns-bilibili":     direct,
		"rule-set:sbc-dns-cn":           direct,
		"rule-set:sbc-dns-private":      direct,
		"rule-set:sbc-dns-fake-cn":      direct,
		"rule-set:sbc-dns-not-cn":       remote,
		"rule-set:sbc-dns-fake-foreign": remote,
		"+.browserleaks.com":            remote,
		"+.api.github.com":              remote,
		"+.github.com":                  remote,
		"+.githubusercontent.com":       remote,
		"+.googleapis.com":              remote,
		"+.play.google.com":             remote,
		"+.dl.google.com":               remote,
		"+.local":                       "system",
		"+.localhost":                   "system",
		"+.lan":                         "system",
		"+.home.arpa":                   "system",
	}
	builtIn := map[string]any{
		"enable":                  true,
		"ipv6":                    ipv6,
		"enhanced-mode":           "fake-ip",
		"fake-ip-range":           "198.19.0.0/16",
		"fake-ip-filter-mode":     "rule",
		"fake-ip-filter":          []string{"RULE-SET,sbc-dns-fake-cn,real-ip", "RULE-SET,sbc-dns-fake-foreign,real-ip"},
		"default-nameserver":      []string{"223.5.5.5"},
		"proxy-server-nameserver": []string{"223.5.5.5"},
		"nameserver":              []string{remote},
		"nameserver-policy":       policy,
		"cache-max-size":          8192,
		"cache-algorithm":         "arc",
	}
	if ipv6 {
		builtIn["fake-ip-range6"] = "fc00::/18"
	}
	root["dns"] = builtIn
	return nil
}

func normalizeDnsAddress(raw string, proxy string) (string, error) {
	value := strings.TrimSpace(raw)
	if value == "" || strings.EqualFold(value, "local") || strings.EqualFold(value, "system") {
		value = "system"
	} else {
		if !strings.Contains(value, "://") {
			value = "udp://" + value
		}
		parsed, err := url.Parse(value)
		if err != nil || parsed.Host == "" {
			return "", errors.New("DNS address has no valid host")
		}
		switch strings.ToLower(parsed.Scheme) {
		case "https", "tls", "udp", "tcp":
		default:
			return "", fmt.Errorf("unsupported DNS scheme %q", parsed.Scheme)
		}
		value = strings.SplitN(value, "#", 2)[0]
	}
	if proxy != "" {
		value += "#" + proxy
	}
	return value, nil
}

func firstPolicyProxy(root map[string]any) (string, error) {
	if groups, ok := root["proxy-groups"].([]any); ok && len(groups) > 0 {
		if group, ok := groups[0].(map[string]any); ok {
			if name := fmt.Sprint(group["name"]); name != "" && name != "<nil>" {
				return name, nil
			}
		}
	}
	if proxies, ok := root["proxies"].([]any); ok && len(proxies) > 0 {
		if proxy, ok := proxies[0].(map[string]any); ok {
			if name := fmt.Sprint(proxy["name"]); name != "" && name != "<nil>" {
				return name, nil
			}
		}
	}
	return "", errors.New("built-in DNS requires at least one imported proxy or proxy group")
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
