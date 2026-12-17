package mobile

import (
	"encoding/json"
	"errors"
	"fmt"
	"net/netip"
	"strings"

	"go.yaml.in/yaml/v3"
	"go4.org/netipx"
)

// Android VpnService normally installs a default route into the TUN device.
// Build the complement of private/reserved ranges instead so those packets
// stay on the underlying LAN/mobile network. FakeIP ranges are added back:
// mihomo must still receive them to preserve FakeIP domain mapping.
var privateIPv4RoutePrefixes = mustRoutePrefixes(
	"0.0.0.0/8",
	"10.0.0.0/8",
	"100.64.0.0/10",
	"127.0.0.0/8",
	"169.254.0.0/16",
	"172.16.0.0/12",
	"192.0.0.0/24",
	"192.0.2.0/24",
	"192.88.99.0/24",
	"192.168.0.0/16",
	"198.51.100.0/24",
	"203.0.113.0/24",
	"224.0.0.0/4",
	"240.0.0.0/4",
)

var privateIPv6RoutePrefixes = mustRoutePrefixes(
	"::/128",
	"::1/128",
	"fc00::/7",
	"fe80::/10",
	"ff00::/8",
)

type tunRoutePlan struct {
	inet4   []netip.Prefix
	inet6   []netip.Prefix
	exclude []netip.Prefix
}

// TunRouteAddresses returns the VpnService routes for a prepared mihomo
// profile. The result is JSON so the Android lifecycle can add these exact
// prefixes to VpnService.Builder without reimplementing FakeIP CIDR handling.
func TunRouteAddresses(configText string) (string, error) {
	var root map[string]any
	if err := yaml.Unmarshal([]byte(configText), &root); err != nil {
		return "", fmt.Errorf("decode prepared mihomo profile: %w", err)
	}
	if root == nil {
		return "", errors.New("prepared mihomo profile is empty")
	}
	plan, err := buildTunRoutePlan(root)
	if err != nil {
		return "", err
	}
	payload := struct {
		Inet4 []string `json:"inet4"`
		Inet6 []string `json:"inet6"`
	}{
		Inet4: prefixStrings(plan.inet4),
		Inet6: prefixStrings(plan.inet6),
	}
	encoded, err := json.Marshal(payload)
	if err != nil {
		return "", fmt.Errorf("encode Android TUN routes: %w", err)
	}
	return string(encoded), nil
}

func buildTunRoutePlan(root map[string]any) (tunRoutePlan, error) {
	fakePrefixes := effectiveFakeIPPrefixes(root)
	var capture4, capture6, exclude netipx.IPSetBuilder

	capture4.AddPrefix(mustRoutePrefix("0.0.0.0/0"))
	for _, prefix := range privateIPv4RoutePrefixes {
		capture4.RemovePrefix(prefix)
		exclude.AddPrefix(prefix)
	}
	capture6.AddPrefix(mustRoutePrefix("::/0"))
	for _, prefix := range privateIPv6RoutePrefixes {
		capture6.RemovePrefix(prefix)
		exclude.AddPrefix(prefix)
	}

	for _, prefix := range fakePrefixes {
		if prefix.Addr().Is4() {
			capture4.AddPrefix(prefix)
		} else {
			capture6.AddPrefix(prefix)
		}
		// A configured FakeIP range must remain inside the VPN even when its
		// documentation range would otherwise be classified as private.
		exclude.RemovePrefix(prefix)
	}

	inet4Set, err := capture4.IPSet()
	if err != nil {
		return tunRoutePlan{}, fmt.Errorf("build IPv4 Android routes: %w", err)
	}
	inet6Set, err := capture6.IPSet()
	if err != nil {
		return tunRoutePlan{}, fmt.Errorf("build IPv6 Android routes: %w", err)
	}
	excludeSet, err := exclude.IPSet()
	if err != nil {
		return tunRoutePlan{}, fmt.Errorf("build excluded Android routes: %w", err)
	}
	return tunRoutePlan{
		inet4:   inet4Set.Prefixes(),
		inet6:   inet6Set.Prefixes(),
		exclude: excludeSet.Prefixes(),
	}, nil
}

func effectiveFakeIPPrefixes(root map[string]any) []netip.Prefix {
	dns, _ := root["dns"].(map[string]any)
	if dns == nil {
		return nil
	}
	mode, _ := dns["enhanced-mode"].(string)
	if !strings.EqualFold(strings.TrimSpace(mode), "fake-ip") {
		return nil
	}
	result := make([]netip.Prefix, 0, 2)
	for _, key := range []string{"fake-ip-range", "fake-ip-range6"} {
		raw, _ := dns[key].(string)
		prefix, err := netip.ParsePrefix(strings.TrimSpace(raw))
		if err == nil && prefix.IsValid() {
			result = append(result, prefix.Masked())
		}
	}
	return result
}

func mergeTunExcludeAddresses(existing any, additions []netip.Prefix) []string {
	result := make([]string, 0, len(additions)+2)
	seen := make(map[string]struct{})
	appendAddress := func(value string) {
		value = strings.TrimSpace(value)
		if value == "" {
			return
		}
		if _, exists := seen[value]; exists {
			return
		}
		seen[value] = struct{}{}
		result = append(result, value)
	}
	for _, value := range stringList(existing) {
		appendAddress(value)
	}
	for _, prefix := range additions {
		appendAddress(prefix.String())
	}
	return result
}

func prefixStrings(prefixes []netip.Prefix) []string {
	result := make([]string, 0, len(prefixes))
	for _, prefix := range prefixes {
		result = append(result, prefix.String())
	}
	return result
}

func mustRoutePrefixes(values ...string) []netip.Prefix {
	result := make([]netip.Prefix, 0, len(values))
	for _, value := range values {
		result = append(result, mustRoutePrefix(value))
	}
	return result
}

func mustRoutePrefix(value string) netip.Prefix {
	prefix, err := netip.ParsePrefix(value)
	if err != nil {
		panic(err)
	}
	return prefix.Masked()
}
