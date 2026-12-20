# Sentinel

Modern, open-source antibot for Paper servers. Bots are stopped before they ever become a player, and the ones that slip through are found and banned in game.

- **Virtual limbo.** New connections wait in a tiny virtual world outside your server while Sentinel checks that they behave like a real Minecraft client. No player object is created until they pass.
- **Map captcha.** Four captcha types shown on a map, random for every player, with a secret style that changes every hour, so a solver trained on old captchas stops working.
- **Network filter.** Only home broadband and mobile networks get in. Datacenters, VPNs, proxies and Tor are rejected. No account or API key needed.
- **Packet limiter.** Floods and oversized packets are cut off on raw network frames, before the server spends any work on them.
- **In-game detection.** Chat waves, copied movement (replay bots) and generated nickname series are detected and banned automatically.
- **Attack mode.** A sudden wave of joins switches it on by itself and draws a fresh captcha style at once.
- **Kid-simple messages** in English and Polish.

## Requirements

- Paper **1.20.6** or newer
- Java **21**
- [PacketEvents](https://modrinth.com/plugin/packetevents) **2.15.1** or newer, installed as a separate plugin

## Installation

1. Download `Sentinel-<version>.jar` from [Releases](https://github.com/mlekodev/Sentinel/releases).
2. Put it and PacketEvents into `plugins/`.
3. Start the server.

That's it. The defaults are the strictest settings that still let real players in: every join goes through the limbo and a captcha, and every detected bot is banned (account and IP).

Behind BungeeCord or Velocity, turn on IP forwarding so Sentinel sees each player's real address, and set `packet-limiter.throttle-seconds: 0`.

## Commands

| Command | What it does |
|---|---|
| `/sentinel status` | Attack mode, verified and blocked connections in the last minute, connections in the limbo. |
| `/sentinel reload` | Reload the config and language files. |
| `/sentinel attack on\|off` | Turn attack mode on or off by hand. |
| `/sentinel verify <player>` | Let a stuck player skip the checks on their next join. |
| `/sentinel lookup <ip>` | Show how the network filter classifies an address. |

Staff with `sentinel.alerts` see every ban and every attack in chat. All permissions default to operators. See [docs/commands.md](docs/commands.md).

## Documentation

- [Configuration](docs/configuration.md): every option and its default
- [Verification (limbo)](docs/verification.md): how the limbo and its checks work
- [Captcha](docs/captcha.md): the captcha types and why solvers do not carry over
- [Network filter](docs/network-filter.md): categories, data sources, allow and deny lists
- [In-game detection](docs/detection.md): what is detected and what happens to a bot
- [Commands and permissions](docs/commands.md)

## Building

```
./gradlew build
```

The plugin jar is written to `sentinel-paper/build/libs/Sentinel-<version>.jar`. `./gradlew :sentinel-paper:runServer` starts a local Paper test server with Sentinel and PacketEvents. Test bots for local load and detection tests are in [tools/test-bots](tools/test-bots).

The project has three modules: `sentinel-api` (events and extension points), `sentinel-common` (platform-free logic) and `sentinel-paper` (the Paper plugin).

## License

[GPL-3.0](LICENSE)
