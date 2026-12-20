<div align="center">

<a href="README.md"><img src="../.github/assets/logo-128.png" alt="Sentinel" width="56"></a>

# Network filter

<sub>[Docs home](README.md) · [Configuration](configuration.md) · [Verification](verification.md) · [Captcha](captcha.md) · [Network filter](network-filter.md) · [In-game detection](detection.md) · [Commands](commands.md)</sub>

</div>

---

Bots usually connect from rented servers, VPNs or Tor, because those are cheap and easy to rotate. Real players connect from home broadband or a mobile network. The network filter lets in only the second kind.

It needs no account and no API key. Sentinel downloads public datasets in the background and answers every lookup from memory, so a check costs almost nothing and no player data ever leaves your server.

## Categories

Every address gets one category. `/sentinel lookup <ip>` shows it.

| Category | Meaning | Allowed |
|---|---|---|
| `RESIDENTIAL` | Home broadband: fibre, cable, DSL. | yes |
| `MOBILE` | Mobile carrier (LTE/5G). | yes |
| `HOSTING` | Datacenter, cloud or hosting provider. | no |
| `VPN` | Commercial VPN or proxy service. | no |
| `TOR` | Tor exit node. | no |
| `UNKNOWN` | No data for this address. | only with `allow-unknown: true` (the default) |

Local and private addresses (127.x, 10.x, 192.168.x and similar) are always allowed.

## Data sources

| Data | Source |
|---|---|
| IP to ASN and organisation | [iptoasn.com](https://iptoasn.com) `ip2asn-combined.tsv.gz` (public domain) |
| Datacenter ranges (IPv4) | [X4BNet/lists_vpn](https://github.com/X4BNet/lists_vpn) `datacenter/ipv4.txt` |
| VPN ranges (IPv4) | [X4BNet/lists_vpn](https://github.com/X4BNet/lists_vpn) `vpn/ipv4.txt` |
| Tor exit nodes | [check.torproject.org](https://check.torproject.org/torbulkexitlist) |
| Known hosting and mobile networks | `asns.txt`, a curated list bundled with the plugin |

Networks not on any list are classified by their ASN name, for example names containing "hosting", "cloud" or "server" count as hosting.

The files are stored in `plugins/Sentinel/data/` and refreshed every `network.refresh-hours` (default 24). The server log shows when they are loaded:

```
[Sentinel] Network database loaded in 3842 ms: 579 379 ASN ranges, 34 192 datacenter ranges, 7 181 VPN ranges, 1 351 Tor exits, 28 curated ASNs
```

**On the very first start**, until the download finishes (a few seconds), there is no data yet. Every address is `UNKNOWN` then, so with the default `allow-unknown: true` nobody is rejected by the filter during that time. The limbo and captcha still run.

## Allowing or blocking addresses

Use `network.allow` and `network.deny` in `config.yml`. Both accept single IPs, CIDR ranges and ASNs:

```yaml
network:
  allow:
    - 203.0.113.7        # a player on a hosting IP you trust
    - AS12345            # a whole ISP the filter gets wrong
  deny:
    - 198.51.100.0/24
```

`allow` wins over everything, including `deny`: an address on both lists is let in. `deny` comes next, then the category. Apply changes with `/sentinel reload`.

## Behind a proxy

If players connect through BungeeCord or Velocity, the backend server only sees the proxy's address unless IP forwarding is set up. Enable forwarding (Velocity modern forwarding or BungeeCord `ip_forward`) so Sentinel sees each player's real address.

---

<div align="center">

<sub>← [Captcha](captcha.md) · [Docs home](README.md) · [In-game detection](detection.md) →</sub>

<sub>Need help? [Discord](https://discord.gg/getsentinel) · [getsentinel.xyz](https://getsentinel.xyz/)</sub>

</div>
