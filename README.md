<div align="center">

<img src=".github/assets/banner.svg" alt="Sentinel" width="100%">

<br>

**Antibot for Paper 1.20.6+ and Velocity. Bots wait in a virtual world, real players get in.**

<br>

[![Build](https://img.shields.io/github/actions/workflow/status/mlekodev/Sentinel/build.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=build&color=DC181B)](https://github.com/mlekodev/Sentinel/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/mlekodev/Sentinel?include_prereleases&style=flat-square&logo=github&color=DC181B)](https://github.com/mlekodev/Sentinel/releases)
[![Paper](https://img.shields.io/badge/Paper-1.20.6%2B-DC181B?style=flat-square)](https://papermc.io)
[![Velocity](https://img.shields.io/badge/Velocity-3.5%2B%20%7C%204.x-DC181B?style=flat-square)](https://papermc.io/software/velocity)
[![Java](https://img.shields.io/badge/Java-21-DC181B?style=flat-square&logo=openjdk&logoColor=white)](https://adoptium.net)
[![License](https://img.shields.io/badge/license-GPL--3.0-DC181B?style=flat-square)](LICENSE)

<a href="https://getsentinel.xyz/"><img src="https://img.shields.io/badge/getsentinel.xyz-111111?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website"></a>
<a href="https://discord.gg/getsentinel"><img src="https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord"></a>
<a href="https://github.com/mlekodev/Sentinel/releases"><img src="https://img.shields.io/badge/Download-DC181B?style=for-the-badge&logo=github&logoColor=white" alt="Download"></a>

</div>

<br>

Sentinel runs inside the Paper server, so you need no proxy. On a network it runs on Velocity instead, and bots never reach a backend. A new connection is held in a virtual limbo while the client answers protocol checks and solves a captcha drawn only for it. After the join, Sentinel watches chat, movement and nicknames, and bans bots that slipped through.

## The path of a connection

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

## What it does

<table>
<tr>
<td width="50%" valign="top">

<img src=".github/assets/icons/zap.svg" width="20" height="20" alt=""> **Packet limiter on raw frames**<br>
Runs in Netty before decompression, ViaVersion and packet decoding. Oversized frames and floods close the connection, and the IP is refused for 30 seconds.

</td>
<td width="50%" valign="top">

<img src=".github/assets/icons/globe.svg" width="20" height="20" alt=""> **Offline network filter**<br>
Datacenter, VPN, proxy and Tor addresses are rejected using public datasets kept on your server. No API key, and player IPs stay on the machine.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/shield-check.svg" width="20" height="20" alt=""> **Virtual limbo**<br>
The server configures the client as usual, then Sentinel holds it in its own world. Four checks are drawn at random per connection, such as an echoed teleport id, yaw continuity past one full turn and chunk batch replies a vanilla client must produce.

</td>
<td valign="top">

<img src=".github/assets/icons/image.svg" width="20" height="20" alt=""> **Captcha drawn on a map**<br>
Four families: distorted text with a task, characters spread across animation frames, counting coloured shapes and picking upright pictures. A secret style seed lives only in memory and changes every hour, on restart and when an attack starts.

</td>
</tr>
<tr>
<td valign="top">

<img src=".github/assets/icons/search.svg" width="20" height="20" alt=""> **Detection after the join**<br>
Near-identical messages from fresh players, movement copied between players with a delay, and series of generated names like `Bot_1234`, `Bot_5521`. One strange name alone never triggers a ban.

</td>
<td valign="top">

<img src=".github/assets/icons/alert.svg" width="20" height="20" alt=""> **Attack mode**<br>
Switches on at 15 joins per second and off after 60 quiet seconds. You can also toggle it by hand. Alerts go to everyone with `sentinel.alerts`.

</td>
</tr>
</table>

## Install

Downloads are on [GitHub Releases](https://github.com/mlekodev/Sentinel/releases). Modrinth is coming soon.

### Paper

1. Run Paper 1.20.6 or newer on Java 21.
2. Download `Sentinel-Paper-<version>.jar` from [Releases](https://github.com/mlekodev/Sentinel/releases) into `plugins/`. PacketEvents is bundled.
3. Start the server. `config.yml` and `lang/` appear in `plugins/Sentinel/`.

ViaVersion and ViaBackwards are supported and optional.

### Velocity

1. Run Velocity 3.5 or newer (Velocity 4.x needs Java 25).
2. Download `Sentinel-Velocity-<version>.jar` from [Releases](https://github.com/mlekodev/Sentinel/releases) into the proxy's `plugins/`. PacketEvents is bundled.
3. Use `player-info-forwarding-mode = "modern"`.
4. Install a permission plugin such as LuckPerms and give staff `sentinel.command`, `sentinel.alerts` and `sentinel.updates`. Velocity has no operators, so without it only the console can use `/sentinel`.

On the proxy Sentinel runs the packet limiter, network filter, limbo and captcha, attack mode, chat-wave and nickname detection and its own ban list (`bans.tsv`, local to the proxy). Clients from 1.20.5 to the newest release go through the limbo. Movement-replay detection needs player positions, so it only runs in Sentinel for Paper.

#### Proxy and backends together

You only need Sentinel on the proxy. If you also run it on the backends, set the same long random `proxy.shared-secret` in both `config.yml` files. Players the proxy verified then skip the check on the backend. Without the secret the backend checks everyone again.

## Commands

| Command | Permission | Does |
| --- | --- | --- |
| `/sentinel` or `/sentinel status` | `sentinel.command` | Attack state, verified and blocked in the last minute, players in limbo |
| `/sentinel reload` | `sentinel.command.reload` | Reloads config and languages |
| `/sentinel attack on\|off` | `sentinel.command.attack` | Forces attack mode; `on` also rotates the captcha seed |
| `/sentinel lookup <ip>` | `sentinel.command.lookup` | Network category, ASN and organisation of an address |
| `/sentinel verify <player>` | `sentinel.command.verify` | Lets a player skip limbo and captcha once |

On Paper all permissions default to op. On Velocity grant them with a permission plugin.

## Configuration

The defaults are the strictest settings. Missing keys are added on load, so new options appear after an update.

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

Behind a proxy that forwards from a public IP, set `packet-limiter.throttle-seconds: 0`.

## API

```java
Sentinel sentinel = SentinelProvider.get();

sentinel.isVerified(player.getUniqueId());
sentinel.isUnderAttack();
sentinel.network().lookup(address);   // residential, mobile, hosting, VPN, Tor
sentinel.checks();                    // register your own limbo checks
sentinel.captchas();                  // register your own captcha families
```

Subscribe to the results on both platforms:

```java
sentinel.events().subscribe(BotDetectedEvent.class, event -> { /* ... */ });
sentinel.events().subscribe(PlayerVerifiedEvent.class, event -> { /* ... */ });
```

## Build

```sh
./gradlew build                          # Sentinel-Paper-<version>.jar and Sentinel-Velocity-<version>.jar
./gradlew :sentinel-paper:runServer      # test server on 1.20.6 with ViaVersion
./gradlew :sentinel-velocity:runVelocity # test proxy
```

`tools/limbo-data` regenerates the registry and tag names the proxy limbo needs from Mojang's server jars; CI checks daily that they cover the newest release.

`tools/test-bots` holds Node.js bots for testing the limbo, limiter and chat detection on your own server.

## License

[GPL-3.0](LICENSE). Questions and bug reports: [Discord](https://discord.gg/23tAVy2ye) or [getsentinel.xyz](https://getsentinel.xyz/).
