<div align="center">

<a href="README.md"><img src="../.github/assets/logo-128.png" alt="Sentinel" width="56"></a>

# Configuration

<sub>[Docs home](README.md) · [Configuration](configuration.md) · [Verification](verification.md) · [Captcha](captcha.md) · [Network filter](network-filter.md) · [In-game detection](detection.md) · [Commands](commands.md)</sub>

</div>

---

Sentinel writes `plugins/Sentinel/config.yml` on first start. Every option has a comment in the file itself; this page explains what each section does and what to change for common setups.

The defaults are the strictest settings that still let real players in. You should not need to change anything on a normal server.

## Reloading

`/sentinel reload` applies these sections at once:

- `default-language`, `use-player-language` and the language files
- `packet-limiter`
- `network`
- `limbo`
- `captcha` (except `seed-rotation-minutes`)

These sections are read once at startup. **Restart the server** after changing them:

- `detection` (chat, movement, nicknames, bans)
- `attack-mode`
- `captcha.seed-rotation-minutes`

## Language

| Option | Default | Meaning |
|---|---|---|
| `default-language` | `pl_PL` | Language of every message, a file from `lang/`. Bundled: `en_US`, `pl_PL`. |
| `use-player-language` | `false` | Show each player messages in their own game language instead. Most players run the game in English, so the server language is usually the better choice. |

Missing keys in your language files are filled from the bundled defaults on startup, so edited files keep working after an update.

## `packet-limiter`

Runs on raw network frames, before decompression and decoding, so a flood costs the server almost nothing.

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turn the limiter on or off. |
| `max-frame-bytes` | `131072` | Largest single frame accepted. |
| `packets-per-second` | `500` | Sustained packets per second per connection. |
| `bytes-per-second` | `1048576` | Sustained bytes per second per connection. |
| `burst-seconds` | `2.0` | Seconds of traffic allowed at once above the sustained rates. |
| `throttle-seconds` | `30` | How long an IP is refused after tripping the limiter. |

Local and private addresses are never throttled. **Behind a proxy** (BungeeCord, Velocity) that connects from a public IP, set `throttle-seconds: 0`, or one flood would lock out everyone coming through the proxy.

## `network`

Rejects datacenter, VPN, proxy and Tor addresses. It uses public datasets downloaded in the background; no account or API key is needed. See [network-filter.md](network-filter.md).

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turn the filter on or off. |
| `allow-unknown` | `true` | Let in addresses with no data. `false` is stricter but may block real players on small ISPs. |
| `refresh-hours` | `24` | How often the datasets are refreshed. |
| `allow` | `[]` | Always allowed: IPs, CIDR ranges (`1.2.3.0/24`) or ASNs (`AS12345`). |
| `deny` | `[]` | Always denied, same formats. |

Use `/sentinel lookup <ip>` to see how an address is classified before adding it to `allow`.

## `limbo`

New connections wait in a small virtual world, outside your real worlds, while Sentinel checks that they behave like a real game client. See [verification.md](verification.md).

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Turn the limbo on or off. |
| `checks-per-connection` | `4` | How many checks are drawn at random for each connection. |
| `disabled-checks` | `[]` | Check ids never run: `teleport-echo`, `chunk-batch`, `rotation-continuity`, `configuration-fingerprint`. |
| `reject-threshold` | `0.8` | Combined risk (0.0–1.0) at which a connection is rejected. |
| `remember-days` | `0` | Days a verified player may rejoin without checks. `0` verifies every join. Verified players are kept in memory only, so a restart always resets this. |
| `timeout-seconds` | `15` | Time allowed in the limbo before the connection counts as failed. |

## `captcha`

Shown in the limbo after the checks pass. See [captcha.md](captcha.md).

| Option | Default | Meaning |
|---|---|---|
| `mode` | `ALWAYS` | `ALWAYS`, `SUSPICIOUS` (only when the limbo risk is high or during an attack), `ATTACK` (only during an attack) or `NEVER`. |
| `suspicious-threshold` | `0.3` | Limbo risk at which `SUSPICIOUS` mode shows a captcha. |
| `attempts` | `3` | Wrong answers allowed before the player is disconnected. |
| `timeout-seconds` | `45` | Time allowed to answer. |
| `families` | all four | Captcha types to draw from: `glyphs`, `temporal`, `counting`, `rotation`. |
| `seed-rotation-minutes` | `60` | Minutes between new secret captcha styles. The seed lives only in memory. |
| `min-difficulty` | `1.0` | Lowest difficulty (0.0–1.0). `1.0` always uses the hardest captchas that stay readable for a person. |

## `detection`

Watches players who joined in the last 10 minutes for signs of a bot wave. Anything recognised as a bot is banned. See [detection.md](detection.md).

| Option | Default | Meaning |
|---|---|---|
| `chat.enabled` | `true` | Detect the same message sent by many new players. |
| `chat.cluster-size` | `3` | How many new players sending near-identical messages count as a wave. |
| `chat.cluster-window-seconds` | `20` | Time window for those messages. |
| `movement.enabled` | `true` | Detect players replaying another player's movement. |
| `movement.window-ticks` | `200` | Ticks of movement compared (20 ticks = 1 second). |
| `movement.max-lag-ticks` | `100` | Largest replay delay searched for. |
| `movement.correlation-threshold` | `0.8` | How closely movement must match to count as a copy. |
| `nicknames.enabled` | `true` | Detect series of generated names. |
| `nicknames.window` | `200` | Recent joins compared. |
| `ban-threshold` | `0.6` | Risk at which a player counts as a bot and is banned. |
| `ban-minutes` | `0` | Ban length. `0` bans forever. |
| `ban-ip` | `true` | Also ban the bot's IP on this server. Local and private addresses are never IP-banned. |

Bans use the server's normal ban list, so `/pardon` and `/pardon-ip` undo them.

## `attack-mode`

| Option | Default | Meaning |
|---|---|---|
| `joins-per-second` | `15` | Join attempts in one second that switch attack mode on. |
| `cooldown-seconds` | `60` | Calm seconds in a row before it switches off. |

When attack mode starts, the captcha seed changes at once and staff with `sentinel.alerts` get a message. It also forces the captcha in `SUSPICIOUS` and `ATTACK` modes and raises difficulty; with the defaults (`ALWAYS`, `min-difficulty: 1.0`) those are already at maximum.

---

<div align="center">

<sub>[Docs home](README.md) · [Verification](verification.md) →</sub>

<sub>Need help? [Discord](https://discord.gg/getsentinel) · [getsentinel.xyz](https://getsentinel.xyz/)</sub>

</div>
