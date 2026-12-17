//go:build tools

package bridge

// gobind imports this package from its generator process. Recording it as a
// build-tagged tool dependency keeps go.mod tidy and reproducible.
import _ "github.com/sagernet/gomobile/bind"
