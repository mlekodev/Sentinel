<div align="center">

<img src=".github/assets/banner.svg" alt="Sentinel: antibot for Spigot, Paper and Velocity" width="100%">

<br>

**Antibot for Bukkit, Spigot, Paper and Velocity. New connections are verified in a virtual limbo before they join.**

<br>

[![Build](https://img.shields.io/github/actions/workflow/status/mlekodev/Sentinel/build.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=build&color=DC181B)](https://github.com/mlekodev/Sentinel/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/mlekodev/Sentinel?include_prereleases&style=flat-square&logo=github&color=DC181B)](https://github.com/mlekodev/Sentinel/releases)
[![Spigot / Paper](https://img.shields.io/badge/Spigot%20%7C%20Paper-1.8.8%2B-DC181B?style=flat-square)](https://papermc.io)
[![Velocity](https://img.shields.io/badge/Velocity-3.5%2B%20%7C%204.x-DC181B?style=flat-square)](https://papermc.io/software/velocity)
[![Java](https://img.shields.io/badge/Java-17%2B-DC181B?style=flat-square&logo=openjdk&logoColor=white)](https://adoptium.net)
[![License](https://img.shields.io/badge/license-GPL--3.0-DC181B?style=flat-square)](LICENSE)

<a href="https://getsentinel.xyz/"><img src="https://img.shields.io/badge/getsentinel.xyz-111111?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website"></a>
<a href="https://discord.gg/23tAVy2ye"><img src="https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord"></a>
<a href="https://www.spigotmc.org/resources/sentinel.141832/"><img src="https://img.shields.io/badge/Download-Spigot%20%2F%20Paper-DC181B?style=for-the-badge&logo=spigotmc&logoColor=white" alt="Download for Spigot and Paper"></a>
<a href="https://github.com/mlekodev/Sentinel/releases/latest"><img src="https://img.shields.io/badge/Download-Velocity-DC181B?style=for-the-badge&logo=github&logoColor=white" alt="Download for Velocity"></a>

</div>

<br>

Sentinel is an antibot plugin for Minecraft servers and networks. It holds each new connection in a virtual limbo, runs protocol checks on the client and asks the player to solve a captcha. Connections that fail are rejected before they join.

Install it on Bukkit, Spigot or Paper to protect a single server, or on Velocity to stop bots at the proxy before they reach a backend. After the join, Sentinel keeps watching for bot behaviour and bans the accounts it detects.

## Requirements

| Platform | Version | Java | Minecraft clients |
| --- | --- | --- | --- |
| Bukkit, Spigot, Paper and forks | 1.8.8 or newer | 17 or newer | Those your server accepts |
| Velocity | 3.5 or newer | 21 (25 for Velocity 4.x) | Every version Velocity accepts (1.7.2 or newer) |

One jar covers every server version. PacketEvents, Adventure and the other libraries Sentinel needs are bundled in both jars. ViaVersion and ViaBackwards are optional.

Minecraft versions older than 1.20.2 have no configuration phase, so on such a server the player is already in the world when the limbo starts. There Sentinel hides the player, blocks everything except the world itself, runs the checks and the captcha, and then asks the player to join again. That second join, within 10 minutes, goes straight in. On Velocity the same happens to clients older than 1.20.2; they never reach a backend before they pass.

Paper 1.8.8 on Java 17 drops every connection with `Unable to access address of buffer` unless you set `use-native-transport=false` in `server.properties`. This happens without Sentinel too.

Paper 26.4.1 is not supported yet: the bundled PacketEvents knows Minecraft versions up to 26.4.

Some old Paper versions refuse to start on Java 17 by themselves:

- **1.13.2, 1.15.2 and 1.16.5** start with `-DPaper.IgnoreJavaVersion=true` before `-jar`. On 1.13.2 and 1.15.2 the console then shows `Unsupported class file major version 61` while Sentinel loads. Sentinel still works.
- **1.14.4** has no such switch, so Sentinel cannot run on it. Put Sentinel on a Velocity proxy in front of it instead.

## How it works

```mermaid
flowchart LR
    A([Connection]) --> B{Packet limiter}
    B -- flood / oversized frame --> X1[Closed]
    B --> C{Network filter}
    C -- datacenter, VPN, proxy, Tor --> X2[Rejected]
    C --> D[Limbo checks]
    D -- risk ≥ 0.8 --> X3[Rejected]
    D --> E[Captcha]
    E -- failed / timeout --> X4[Kicked]
    E --> F([Player])
    F --> G{In-game detection}
    G -- bot --> X5[Banned: account + IP]
```

## Features

<table>
<tr>
<td width="50%" valign="top">

<img src=".github/assets/icons/zap.svg" width="20" height="20" alt=""> **Packet limiter**<br>
Checks raw frames in Netty, before decompression, ViaVersion and packet decoding. A flood or an oversized frame closes the connection and blocks the IP for 30 seconds.

</td>
<td width="50%" valign="top">

<img src=".github/assets/icons/globe.svg" width="20" height="20" alt=""> **Offline network filter**<br>
Rejects datacenter, VPN, proxy and Tor addresses using public datasets stored on your server. Lookups need no API key and never send player IPs to a third party.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/shield-check.svg" width="20" height="20" alt=""> **Virtual limbo**<br>
Holds the client in an empty world and runs up to four checks in random order. They cover teleport confirmation, rotation handling and chunk batch replies, where a vanilla client always gives a predictable answer.

</td>
<td valign="top">

<img src=".github/assets/icons/image.svg" width="20" height="20" alt=""> **Map captcha**<br>
Offers four types: distorted text, animated characters, shape counting and picture rotation. The visual style comes from a secret seed that changes every hour, on restart and when an attack starts.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/search.svg" width="20" height="20" alt=""> **In-game detection**<br>
Finds near-identical chat messages, movement replayed across accounts and series of generated names such as `Bot_1234` and `Bot_5521`. With the default threshold, an unusual name alone does not lead to a ban. Movement detection requires a Bukkit server.

</td>
<td valign="top">

<img src=".github/assets/icons/alert.svg" width="20" height="20" alt=""> **Attack mode**<br>
Starts at 15 joins per second and ends after 60 seconds below that rate. Staff with `sentinel.alerts` are notified, and you can switch it manually.

</td>
</tr>
</table>

## Installation

Download the Spigot and Paper jar from [SpigotMC](https://www.spigotmc.org/resources/sentinel.141832/) and the Velocity jar from the [latest GitHub release](https://github.com/mlekodev/Sentinel/releases/latest). A Modrinth page is planned.

### Bukkit, Spigot and Paper

1. Put `Sentinel-Spigot-<version>.jar` in the server's `plugins/` folder. The same jar works on Spigot and every fork.
2. Start the server. Sentinel creates `config.yml` and `lang/` in `plugins/Sentinel/`.

### Velocity

1. Put `Sentinel-Velocity-<version>.jar` in the proxy's `plugins/` folder.
2. Set `player-info-forwarding-mode = "modern"` in `velocity.toml`.
3. Start the proxy.
4. Grant staff `sentinel.command`, `sentinel.alerts` and `sentinel.updates` with a permission plugin such as LuckPerms. Velocity has no operators, so without one only the console can use `/sentinel`.

The proxy keeps its own ban list in `bans.tsv`. Movement detection is not available on Velocity because it needs player positions.

### Running on both

Sentinel on the proxy checks every client version, so backends that only accept players from the proxy do not need it. Install it there too for movement detection.

Backends can only skip players the proxy already verified on Paper, which exposes the proxy's proof before login. On Spigot backends, those players go through the limbo again.

When it runs on both, set the same long, random `proxy.shared-secret` in every `config.yml` so that backends accept players the proxy has already verified. Without it, each backend verifies them again.

## Commands

| Command | Permission | Description |
| --- | --- | --- |
| `/sentinel` or `/sentinel status` | `sentinel.command` | Attack state, verified and blocked in the last minute, players in limbo |
| `/sentinel reload` | `sentinel.command.reload` | Reloads config and languages |
| `/sentinel attack on\|off` | `sentinel.command.attack` | Forces attack mode; `on` also rotates the captcha seed |
| `/sentinel lookup <ip>` | `sentinel.command.lookup` | Network category, ASN and organisation of an address |
| `/sentinel verify <player>` | `sentinel.command.verify` | Lets a player skip limbo and captcha once |
| `/sentinel unban <player\|ip>` | `sentinel.command.unban` | Lifts Sentinel's bans on a player and their address, or on an address (IPv6: its whole /64) |

On Paper, operators have every permission by default. On Velocity, grant them with a permission plugin.

## Configuration

Sentinel ships with strict defaults and adds missing keys on load, so new options appear after an update. These are the main settings; the [documentation](https://getsentinel.xyz/docs.html#configuration) covers all of them.

```yaml
default-language: pl_PL        # or en_US
use-player-language: false

limbo:
  checks-per-connection: 4
  reject-threshold: 0.8
  remember-days: 0             # 0 = verify every join
  timeout-seconds: 15

captcha:
  mode: ALWAYS                 # NEVER, SUSPICIOUS, ATTACK, ALWAYS
  attempts: 3
  seed-rotation-minutes: 60
  families: [glyphs, temporal, counting, rotation]

network:
  allow-unknown: true
  allow: []                    # IPs, CIDR (1.2.3.0/24) or ASNs (AS12345)
  deny: []

detection:
  ban-threshold: 0.6
  ban-minutes: 0               # 0 = permanent
  ban-ip: true                 # private and local IPs are never banned

attack-mode:
  joins-per-second: 15
  cooldown-seconds: 60

proxy:
  shared-secret: ""           # same value on the proxy and every backend
```

If Sentinel runs on a backend and the proxy connects from a public IP, set `packet-limiter.throttle-seconds: 0` on that backend. Otherwise one flood can block the proxy for everyone.

## API

```java
Sentinel sentinel = SentinelProvider.get();

sentinel.isVerified(player.getUniqueId());
sentinel.isUnderAttack();
sentinel.network().lookup(address);   // residential, mobile, hosting, VPN, Tor
sentinel.checks();                    // register your own limbo checks
sentinel.captchas();                  // register your own captcha families
```

Events work the same way on both platforms:

```java
sentinel.events().subscribe(BotDetectedEvent.class, event -> { /* ... */ });
sentinel.events().subscribe(PlayerVerifiedEvent.class, event -> { /* ... */ });
```

## Building from source

```sh
./gradlew build                          # Sentinel-Spigot-<version>.jar and Sentinel-Velocity-<version>.jar
./gradlew :sentinel-spigot:runServer      # test server on 1.20.6 with ViaVersion
./gradlew :sentinel-velocity:runVelocity # test proxy
```

`tools/limbo-data` generates the registry and tag names used by the proxy limbo from Mojang's server jars. A daily CI job checks that they cover the newest release.

`tools/test-bots` contains Node.js bots for testing the limbo, packet limiter and chat detection on your own server.

## Support and license

Sentinel is released under the [GPL-3.0](LICENSE) license. For questions and bug reports, use [Discord](https://discord.gg/23tAVy2ye) or [getsentinel.xyz](https://getsentinel.xyz/).
