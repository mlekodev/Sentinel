<div align="center">

<img src=".github/assets/banner.png" alt="Sentinel" width="100%">

# Sentinel

**Antibot for Paper that stops bots before they become players, and bans the ones that get through.**

[![Build](https://img.shields.io/github/actions/workflow/status/mlekodev/Sentinel/build.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=build&color=DC181B)](https://github.com/mlekodev/Sentinel/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/mlekodev/Sentinel?include_prereleases&style=flat-square&logo=github&color=DC181B)](https://github.com/mlekodev/Sentinel/releases)
[![Paper](https://img.shields.io/badge/Paper-1.20.6%2B-DC181B?style=flat-square)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-DC181B?style=flat-square&logo=openjdk&logoColor=white)](https://adoptium.net)
[![License](https://img.shields.io/github/license/mlekodev/Sentinel?style=flat-square&color=DC181B)](LICENSE)

<a href="https://discord.gg/getsentinel"><img src="https://img.shields.io/badge/Join%20the%20Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Join the Discord"></a>
<a href="https://getsentinel.xyz/"><img src="https://img.shields.io/badge/getsentinel.xyz-111111?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website"></a>
<a href="https://github.com/mlekodev/Sentinel/releases"><img src="https://img.shields.io/badge/Download-DC181B?style=for-the-badge&logo=github&logoColor=white" alt="Download"></a>

</div>

<br>

Sentinel runs on the Paper server itself, no proxy required. Every new connection waits in a virtual world, passes protocol checks and a captcha drawn just for it, and only then reaches your server. After joining, Sentinel keeps watching for chat waves, copied movement and generated names, and bans what it finds.

## How a connection gets in

```mermaid
flowchart LR
    A([New connection]) --> B{Packet limiter}
    B -- flood or oversized frame --> X1[Closed]
    B --> C{Network filter}
    C -- datacenter, VPN, proxy, Tor --> X2[Rejected]
    C --> D[Virtual limbo<br/>protocol checks]
    D -- risk too high --> X3[Rejected]
    D --> E[Captcha]
    E -- failed or timed out --> X4[Kicked]
    E --> F([Player joins])
    F --> G{In-game detection}
    G -- bot --> X5[Banned: account + IP]
```

## Features

<table>
<tr>
<td width="50%" valign="top">

<img src=".github/assets/icons/image.svg" width="20" height="20" alt=""> **Captcha you cannot memorise**<br>
Four types: text with a task, animation, counting and upright pictures. Each one is drawn fresh for one player, never taken from a pool. A secret style changes every hour, on every restart and when an attack starts, so labelled captchas from your server go stale.

</td>
<td width="50%" valign="top">

<img src=".github/assets/icons/globe.svg" width="20" height="20" alt=""> **Private network filter**<br>
Datacenters, VPNs, proxies and Tor are rejected using public datasets stored on your server. No account, no API key, and player IPs never leave the machine.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/shield.svg" width="20" height="20" alt=""> **Virtual limbo**<br>
New connections wait in a tiny world inside Netty and never touch a Bukkit world until they pass. Four random checks per connection confirm it behaves like a real Minecraft client.

</td>
<td valign="top">

<img src=".github/assets/icons/search.svg" width="20" height="20" alt=""> **Detection after joining**<br>
Bots that get through, for example with humans solving the captcha, are still caught by chat waves, movement copied from another player and name series like `Bot_4821`.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/zap.svg" width="20" height="20" alt=""> **Packet limiter**<br>
Floods and oversized frames are cut off on raw network data, before Paper spends any work on them.

</td>
<td valign="top">

<img src=".github/assets/icons/alert.svg" width="20" height="20" alt=""> **Attack mode**<br>
15 joins per second switch it on by itself and give the captcha a new look at once. It switches off after 60 quiet seconds.

</td>
</tr>
<tr>
<td colspan="2" valign="top">

<img src=".github/assets/icons/message.svg" width="20" height="20" alt=""> **Messages a child understands**<br>
Short, plain texts in Polish and English. Every player sees the server language (`pl_PL` by default), so nobody gets a wall of jargon.

</td>
</tr>
</table>

## Quick start

> [!IMPORTANT]
> Sentinel needs **Paper 1.20.6+** and **Java 21**. PacketEvents is built in, so there is nothing else to install.

1. Download `Sentinel-<version>.jar` from [Releases](https://github.com/mlekodev/Sentinel/releases).
2. Put it in `plugins/`.
3. Start the server.

The defaults are the strictest settings that still let real players in: every join goes through the limbo and a captcha, and every detected bot gets a permanent account and IP ban. Verified players are kept only in memory, so after a restart everyone verifies again.

> [!TIP]
> Behind BungeeCord or Velocity? Turn on IP forwarding and set `packet-limiter.throttle-seconds: 0`. Older clients can join through ViaVersion.

## Tested locally

<sub>Paper 1.20.6, default settings, scripted bots from <a href="tools/test-bots"><code>tools/test-bots</code></a>.</sub>

| Test | Result |
|---|---|
| 150 bots joining within 4 seconds | 150 / 150 rejected in the limbo, no lag, +55 MB memory |
| 3 replay bots copying a player with a 2 s delay | 3 / 3 detected and banned |
| Bot name series (`Bot_4821`, `Bot_1937`, ...) | detected and banned |
| Wave of 20 joins | attack mode on at once, off by itself after 60 s |

## Compared with other free antibots

What their source code showed when we checked in December 2026:

| | [Sonar](https://github.com/jonesdevelopment/sonar) | [LimboFilter](https://github.com/Elytrium/LimboFilter) | [EpicGuard](https://github.com/4Drian3d/EpicGuard) | **Sentinel** |
|---|---|---|---|---|
| Runs on Paper without a proxy | yes | no (Velocity) | yes | **yes** |
| Virtual world before joining | yes | yes | no | **yes** |
| Captcha | text, pre-made image pool | text, pre-made pool | no | **4 types, fresh per player, rotating style** |
| VPN / datacenter filter | no | no | yes, sends IPs to proxycheck.io | **yes, offline, no API key** |
| Detection after joining | no | no | similar names at login | **chat waves, copied movement, name series** |

Sonar checks gravity, collisions and vehicles in its virtual world, which Sentinel does not. On a Velocity or BungeeCord network, Sonar or LimboFilter on the proxy is a strong choice.

## Commands

| Command | What it does |
|---|---|
| `/sentinel status` | Attack mode, players let in and blocked in the last minute, connections being checked now |
| `/sentinel reload` | Reload the config and language files |
| `/sentinel attack on\|off` | Turn attack mode on or off by hand |
| `/sentinel verify <player>` | Let a stuck player skip the checks on their next join |
| `/sentinel lookup <ip>` | Show how the network filter sees an address |

Each subcommand has its own permission, `sentinel.command.<name>`. Staff with `sentinel.alerts` see every ban and attack in chat. All default to op.

## Configuration

`plugins/Sentinel/config.yml` is created on first start with a comment above every option. The main switches:

<details>
<summary><b>Language</b></summary>

| Option | Default | |
|---|---|---|
| `default-language` | `pl_PL` | Language of every message, a file from `lang/` |
| `use-player-language` | `false` | Use each player's game language instead |

</details>

<details>
<summary><b>Packet limiter</b></summary>

| Option | Default | |
|---|---|---|
| `packet-limiter.enabled` | `true` | |
| `packet-limiter.max-frame-bytes` | `131072` | Largest single frame, compressed |
| `packet-limiter.packets-per-second` | `500` | Same as Paper's own limiter |
| `packet-limiter.bytes-per-second` | `1048576` | |
| `packet-limiter.burst-seconds` | `2.0` | Traffic allowed above the rates at once |
| `packet-limiter.throttle-seconds` | `30` | IP refusal after tripping; `0` behind a proxy |

</details>

<details>
<summary><b>Network filter</b></summary>

| Option | Default | |
|---|---|---|
| `network.enabled` | `true` | Reject datacenter, VPN, proxy and Tor addresses |
| `network.allow-unknown` | `true` | Let in addresses with no data |
| `network.refresh-hours` | `24` | How often public datasets refresh |
| `network.allow` / `network.deny` | `[]` | IPs, CIDR ranges (`1.2.3.0/24`) or ASNs (`AS12345`) |

</details>

<details>
<summary><b>Limbo</b></summary>

| Option | Default | |
|---|---|---|
| `limbo.enabled` | `true` | |
| `limbo.checks-per-connection` | `4` | Checks drawn at random per connection |
| `limbo.disabled-checks` | `[]` | Check ids to never run |
| `limbo.reject-threshold` | `0.8` | Risk at which a connection is rejected |
| `limbo.timeout-seconds` | `15` | |

</details>

<details>
<summary><b>Captcha</b></summary>

| Option | Default | |
|---|---|---|
| `captcha.mode` | `ALWAYS` | `NEVER`, `SUSPICIOUS`, `ATTACK` or `ALWAYS` |
| `captcha.attempts` | `3` | |
| `captcha.timeout-seconds` | `45` | |
| `captcha.seed-rotation-minutes` | `60` | How often the secret style changes |
| `captcha.min-difficulty` | `1.0` | Risk and attack mode can only raise it |
| `captcha.families` | `glyphs, temporal, counting, rotation` | Remove one to disable it |

</details>

<details>
<summary><b>In-game detection and bans</b></summary>

| Option | Default | |
|---|---|---|
| `detection.ban-threshold` | `0.6` | Risk at which a player counts as a bot |
| `detection.ban-minutes` | `0` | `0` bans forever |
| `detection.ban-ip` | `true` | Local and private addresses are never IP-banned |
| `detection.chat.cluster-size` | `3` | Fresh players sending the same message |
| `detection.chat.cluster-window-seconds` | `20` | |
| `detection.movement.correlation-threshold` | `0.8` | How closely movement must match to count as copied |
| `detection.nicknames.window` | `200` | Recent joins checked for name patterns |

Bans stay on your server. Sentinel keeps no shared ban list.

</details>

<details>
<summary><b>Attack mode</b></summary>

| Option | Default | |
|---|---|---|
| `attack-mode.joins-per-second` | `15` | Turns attack mode on |
| `attack-mode.cooldown-seconds` | `60` | Quiet time before it turns off |

</details>

## Building from source

```bash
git clone https://github.com/mlekodev/Sentinel.git
cd Sentinel
./gradlew build
```

The jar lands in `sentinel-paper/build/libs/`. `./gradlew :sentinel-paper:runServer` starts a local Paper server with Sentinel and ViaVersion.

| Module | Contents |
|---|---|
| `sentinel-api` | Events and extension points for other plugins |
| `sentinel-common` | Platform-free logic: captcha, detection, network data |
| `sentinel-paper` | The Paper plugin |

## Community

<div align="center">

<a href="https://discord.gg/getsentinel"><img src="https://img.shields.io/badge/Discord-discord.gg%2Fgetsentinel-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord"></a>

Questions, ideas, or a bot attack happening right now? Ask on [Discord](https://discord.gg/getsentinel).<br>
Found a bug? [Open an issue](https://github.com/mlekodev/Sentinel/issues).

<br>

<img src=".github/assets/logo-128.png" alt="" width="56">

Sentinel is free software under the [GPL-3.0](LICENSE).<br>
<sub>Not affiliated with Mojang or Microsoft.</sub>

</div>
