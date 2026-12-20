<div align="center">

<img src=".github/assets/banner.png" alt="Sentinel" width="100%">

### The modern antibot for Paper servers

Stop bot attacks before they become players. Catch the ones that slip through.

[![Build](https://img.shields.io/github/actions/workflow/status/mlekodev/Sentinel/build.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=build&color=DC181B)](https://github.com/mlekodev/Sentinel/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/mlekodev/Sentinel?include_prereleases&style=for-the-badge&logo=github&color=DC181B)](https://github.com/mlekodev/Sentinel/releases)
[![Paper](https://img.shields.io/badge/Paper-1.20.6%2B-DC181B?style=for-the-badge)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-DC181B?style=for-the-badge&logo=openjdk&logoColor=white)](https://adoptium.net)
[![License](https://img.shields.io/github/license/mlekodev/Sentinel?style=for-the-badge&color=DC181B)](LICENSE)

[![Discord](https://img.shields.io/badge/Discord-Join%20us-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/getsentinel)
[![Website](https://img.shields.io/badge/Website-getsentinel.xyz-111111?style=for-the-badge&logo=googlechrome&logoColor=white)](https://getsentinel.xyz/)

[**Website**](https://getsentinel.xyz/) · [**Discord**](https://discord.gg/getsentinel) · [**Download**](https://github.com/mlekodev/Sentinel/releases) · [**Docs**](docs/README.md)

</div>

---

## Why Sentinel

Sentinel protects a **Paper server directly**, without a proxy, and covers the whole path of a bot: from the first packet, through verification, to what it does after joining.

|   |   |
|---|---|
| <img src=".github/assets/icons/image.svg" width="18" height="18" alt=""> **Captcha you cannot memorise** | Every captcha is drawn fresh for one player, never taken from a fixed pool. Four types (text with a task, animation, counting, upright pictures), and a secret style that changes every hour, on every restart and at the start of every attack. Collecting and labelling captchas from your server stops paying off. |
| <img src=".github/assets/icons/globe.svg" width="18" height="18" alt=""> **Private network filter** | Datacenters, VPNs, proxies and Tor are rejected using public data kept on your server. No account, no API key, and players' IPs are never sent to anyone. |
| <img src=".github/assets/icons/search.svg" width="18" height="18" alt=""> **Detection after joining** | Bots that pass verification (for example with humans solving captchas) are still caught: chat waves, movement copied from another player, and generated name series. They are banned automatically. |
| <img src=".github/assets/icons/shield.svg" width="18" height="18" alt=""> **Virtual limbo** | New connections wait in a tiny virtual world outside your server while Sentinel checks they behave like a real Minecraft client. |
| <img src=".github/assets/icons/zap.svg" width="18" height="18" alt=""> **Packet limiter** | Floods and oversized packets are cut off on raw network frames, before the server spends any work on them. |
| <img src=".github/assets/icons/alert.svg" width="18" height="18" alt=""> **Attack mode** | A sudden wave of joins switches it on by itself and gives the captcha a fresh look at once. |
| <img src=".github/assets/icons/message.svg" width="18" height="18" alt=""> **Simple messages** | Short, clear texts in Polish and English that a child understands. |

### Tested, not promised

<sub>Local tests on Paper 1.20.6 with scripted bots, default settings.</sub>

| Test | Result |
|---|---|
| 150 bots joining within 4 seconds | **150 / 150** rejected in the limbo, no lag, +55 MB memory |
| 3 replay bots copying a player with a 2 s delay | **3 / 3** detected and banned |
| Bot name series (`Bot_4821`, `Bot_1937`, …) | detected and banned |
| Attack wave of 20 joins | attack mode on at once, off by itself after 60 s |

### How it compares

Other good free antibots exist, and each one does some of this. Here is what their source code showed when we checked (December 2026):

| | [Sonar](https://github.com/jonesdevelopment/sonar) | [LimboFilter](https://github.com/Elytrium/LimboFilter) | [EpicGuard](https://github.com/4Drian3d/EpicGuard) | **Sentinel** |
|---|---|---|---|---|
| Runs on Paper without a proxy | yes | no (Velocity) | yes | **yes** |
| Virtual world before joining | yes | yes | no | **yes** |
| Captcha | text, from a pool of pre-made images | text, from a pre-made pool | no | **4 types, made fresh per player, rotating secret style** |
| VPN / datacenter filter | no | no | yes, sends IPs to proxycheck.io | **yes, offline, no API key** |
| Detection after joining | no | no | similar names at login | **chat waves, copied movement, name series** |

Sonar checks gravity, collisions and vehicles in its virtual world, which Sentinel does not. If you run a Velocity or BungeeCord network, Sonar or LimboFilter on the proxy is a strong choice.

## Quick start

> [!IMPORTANT]
> Sentinel needs **Paper 1.20.6+** and **Java 21**. Nothing else to install: PacketEvents is built in.

1. Download `Sentinel-<version>.jar` from **[Releases](https://github.com/mlekodev/Sentinel/releases)**.
2. Drop it into `plugins/`.
3. Start the server. Done.

The defaults are the strictest settings that still let real players in: every join goes through the limbo and a captcha, and every detected bot is banned (account and IP).

> [!TIP]
> Behind **BungeeCord** or **Velocity**? Turn on IP forwarding and set `packet-limiter.throttle-seconds: 0`. See [Configuration](docs/configuration.md#packet-limiter).

## Commands

| Command | What it does |
|---|---|
| `/sentinel status` | Attack mode, players let in and blocked in the last minute, connections being checked now |
| `/sentinel reload` | Reload the config and language files |
| `/sentinel attack on\|off` | Turn attack mode on or off by hand |
| `/sentinel verify <player>` | Let a stuck player skip the checks on their next join |
| `/sentinel lookup <ip>` | Show how the network filter sees an address |

Staff with `sentinel.alerts` see every ban and every attack in chat. → [All commands and permissions](docs/commands.md)

## Documentation

| | |
|---|---|
| <img src=".github/assets/icons/sliders.svg" width="18" height="18" alt=""> [**Configuration**](docs/configuration.md) | Every option and its default |
| <img src=".github/assets/icons/shield-check.svg" width="18" height="18" alt=""> [**Verification**](docs/verification.md) | How the limbo and its checks work |
| <img src=".github/assets/icons/image.svg" width="18" height="18" alt=""> [**Captcha**](docs/captcha.md) | The captcha types and why solvers do not carry over |
| <img src=".github/assets/icons/globe.svg" width="18" height="18" alt=""> [**Network filter**](docs/network-filter.md) | Categories, data sources, allow and deny lists |
| <img src=".github/assets/icons/search.svg" width="18" height="18" alt=""> [**In-game detection**](docs/detection.md) | What is detected and what happens to a bot |
| <img src=".github/assets/icons/terminal.svg" width="18" height="18" alt=""> [**Commands**](docs/commands.md) | Commands and permissions |

## Building from source

```bash
git clone https://github.com/mlekodev/Sentinel.git
cd Sentinel
./gradlew build
```

The jar is written to `sentinel-paper/build/libs/Sentinel-<version>.jar`. `./gradlew :sentinel-paper:runServer` starts a local Paper test server with Sentinel and ViaVersion. Bots for local load and detection tests live in [`tools/test-bots`](tools/test-bots).

| Module | Contents |
|---|---|
| `sentinel-api` | Events and extension points for other plugins |
| `sentinel-common` | Platform-free logic: captcha, detection, network data |
| `sentinel-paper` | The Paper plugin |

## Community

Questions, ideas or a bot attack you want help with? Join us on **[Discord](https://discord.gg/getsentinel)** or visit **[getsentinel.xyz](https://getsentinel.xyz/)**.

Found a bug? [Open an issue](https://github.com/mlekodev/Sentinel/issues).

---

<div align="center">

<img src=".github/assets/logo-128.png" alt="" width="64">

**Sentinel** is free and open source under the [GPL-3.0](LICENSE) license.

<sub>Not affiliated with Mojang or Microsoft.</sub>

</div>
