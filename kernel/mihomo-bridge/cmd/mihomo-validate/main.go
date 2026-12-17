// Command mihomo-validate validates a configuration using the exact mihomo
// version linked by the Android bridge. It never starts listeners or the VPN.
package main

import (
	"fmt"
	"os"

	"github.com/metacubex/mihomo/constant"
	"github.com/metacubex/mihomo/hub/executor"
)

func main() {
	if len(os.Args) != 3 {
		fmt.Fprintln(os.Stderr, "usage: mihomo-validate <native-config.yaml> <home-directory>")
		os.Exit(2)
	}
	home := os.Args[2]
	if err := os.MkdirAll(home, 0o700); err != nil {
		fmt.Fprintf(os.Stderr, "prepare home: %v\n", err)
		os.Exit(1)
	}
	content, err := os.ReadFile(os.Args[1])
	if err != nil {
		fmt.Fprintf(os.Stderr, "read config: %v\n", err)
		os.Exit(1)
	}
	constant.SetHomeDir(home)
	if _, err = executor.ParseWithBytes(content); err != nil {
		fmt.Fprintf(os.Stderr, "mihomo %s rejected configuration: %v\n", constant.Version, err)
		os.Exit(1)
	}
	fmt.Printf("mihomo %s accepted configuration\n", constant.Version)
}
