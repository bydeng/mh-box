# Third-party notices

## mihomo

This application embeds an arm64 build of
`github.com/metacubex/mihomo` version `v1.19.35`, commit
`af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0`.

The Go bridge is compiled from this repository's
`kernel/mihomo-bridge` source with `with_gvisor,cmfa`. The resulting
`app/libs/mihomo-mobile.aar` is built from source; it is not an upstream
prebuilt AAR.

The upstream license is included in full at
`THIRD_PARTY_NOTICES/mihomo-LICENSE.txt` and
`app/src/main/assets/licenses/mihomo-LICENSE.txt`. mihomo is distributed
under the GNU General Public License version 3 or later. Its Go module graph
also contains third-party packages whose license metadata is retained by the
Go module checksums in `kernel/mihomo-bridge/go.sum`.

## Rule sets

The offline mihomo rule providers are native `.mrs` snapshots from
`https://github.com/MetaCubeX/meta-rules-dat/tree/meta/geo`, fixed at commit
`76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08`.

The FakeIP filter snapshots are derived from domain lists at
`https://github.com/qichiyuhub/rule`, fixed at commit
`0ab739e77758cfafb8a146e7afcd99cb7e146dd7`. They are stored as native mihomo
classical text providers, not as sing-box `.srs` files.

The complete mapping, source paths and SHA-256 digests are recorded in
`docs/MIHOMO_RULE_MAPPING.md`. These bundled snapshots are used only by the
optional built-in intelligent DNS override; normal operation uses whatever
providers the imported mihomo profile declares.

The bundled `app/src/main/assets/geodata/GeoSite.dat` snapshot is the
`geosite.dat` asset published by `MetaCubeX/meta-rules-dat`, pinned by
SHA-256 `efc67820c087c8ab64add55bb659ae8dc539692f799304d817d5a2fc3298937b`.
It lets imported profiles containing `GEOSITE` rules validate and start
offline without waiting for the core's 90-second geodata download timeout.

## Icons

The launcher icon, notification icon, quick settings tile icon and settings
brand icon are a vector redraw of the Clash cat logo from
`https://github.com/MetaCubeX/mihomo/blob/v1.19.35/docs/logo.png`. The source
artwork is part of mihomo and retains the same GPLv3 license notice included
in `THIRD_PARTY_NOTICES/mihomo-LICENSE.txt`.
