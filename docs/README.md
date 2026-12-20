<div align="center">

<img src="../.github/assets/logo-128.png" alt="Sentinel" width="96">

# Sentinel documentation

Everything you need to install, configure and understand Sentinel.

[Website](https://getsentinel.xyz/) · [Discord](https://discord.gg/getsentinel) · [Download](https://github.com/mlekodev/Sentinel/releases) · [Back to README](../README.md)

</div>

---

## Start here

> [!NOTE]
> Sentinel works out of the box. The defaults are the strictest settings that still let real players in, so most servers never need to change anything.

1. Install **Paper 1.20.6+**, **Java 21** and **[PacketEvents](https://modrinth.com/plugin/packetevents) 2.15.1+**.
2. Put `Sentinel-<version>.jar` into `plugins/` and start the server.
3. Read [Configuration](configuration.md) only if you run behind a proxy or want to tune something.

## How a join is checked

```mermaid
flowchart LR
    A[Connection] --> B[Packet limiter]
    B --> C[Network filter]
    C --> D[Virtual limbo]
    D --> E[Captcha]
    E --> F[Player joins]
    F --> G[In-game detection]
    B -. flood .-> X[Blocked]
    C -. VPN / datacenter / Tor .-> X
    D -. not a real client .-> X
    E -. wrong answers .-> X
    G -. bot wave .-> Y[Banned]
```

## Guides

| Guide | What you will learn |
|---|---|
| <img src="../.github/assets/icons/sliders.svg" width="18" height="18" alt=""> [**Configuration**](configuration.md) | Every option, its default, and what `/sentinel reload` applies |
| <img src="../.github/assets/icons/shield-check.svg" width="18" height="18" alt=""> [**Verification**](verification.md) | How the virtual limbo works and what each check looks for |
| <img src="../.github/assets/icons/image.svg" width="18" height="18" alt=""> [**Captcha**](captcha.md) | The four captcha types and why a trained solver does not carry over |
| <img src="../.github/assets/icons/globe.svg" width="18" height="18" alt=""> [**Network filter**](network-filter.md) | Address categories, data sources, allow and deny lists, proxies |
| <img src="../.github/assets/icons/search.svg" width="18" height="18" alt=""> [**In-game detection**](detection.md) | Chat waves, copied movement, generated names and what happens to a bot |
| <img src="../.github/assets/icons/terminal.svg" width="18" height="18" alt=""> [**Commands**](commands.md) | Every command and permission |

## Need help?

Ask on **[Discord](https://discord.gg/getsentinel)** or [open an issue](https://github.com/mlekodev/Sentinel/issues).
