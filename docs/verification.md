<div align="center">

<a href="README.md"><img src="../.github/assets/logo-128.png" alt="Sentinel" width="56"></a>

# Verification

<sub>[Docs home](README.md) · [Configuration](configuration.md) · [Verification](verification.md) · [Captcha](captcha.md) · [Network filter](network-filter.md) · [In-game detection](detection.md) · [Commands](commands.md)</sub>

</div>

---

Every new connection is held in a small virtual world before it reaches your server. Sentinel runs protocol checks there, then shows a captcha. Only a connection that passes both joins the real game.

## How it works

Since Minecraft 1.20.2 a client can be sent back into the configuration phase. Sentinel uses this:

1. The server finishes configuring the client. Sentinel holds back the client's final acknowledgement, so the server keeps waiting and creates no player yet.
2. Sentinel sends the client into its own tiny world: an empty dimension with one chunk under the player. Your worlds, plugins and other players never see the connection.
3. The checks run, then the captcha.
4. On success the client is sent back through configuration and the acknowledgement is passed to the server, which then performs the normal join.
5. On failure the connection is closed. The server never created a player, so nothing reaches your worlds, plugins or logs beyond one line.

Because no player object exists during verification, a bot wave in the limbo costs the server very little. In a local test, 150 bots joining within 4 seconds were all rejected without a single "Can't keep up" warning.

## Checks

The active checks (`teleport-echo`, `chunk-batch`, `rotation-continuity`) run one after another in a random order with randomly jittered timing, so no fixed bot script can predict them. `limbo.checks-per-connection` caps how many run; the default `4` runs all three. `configuration-fingerprint` is passive and always applies. Each check adds risk instead of simply passing or failing. A connection whose combined risk reaches `limbo.reject-threshold` (default `0.8`) is rejected.

| Id | What it checks |
|---|---|
| `teleport-echo` | The client is teleported with a random id and must confirm exactly that id. |
| `chunk-batch` | Empty chunk batches are sent in a random pattern that forces known answers from the vanilla client's chunk-rate calculation. An answer no vanilla client can produce fails; small deviations, which packet loss can cause, only add some risk. |
| `rotation-continuity` | The client is turned to a yaw far outside one full turn, then turned again relative to it. A vanilla client continues from the unbounded value; many bots wrap or reset it. |
| `configuration-fingerprint` | Passive: vanilla clients send their brand and their known resource packs during configuration. Many bot frameworks send the brand only after joining and an empty pack list. Each signal alone stays below the threshold; both together exceed it. |

None of the checks depend on latency, so players with a slow or unstable connection are not rejected for lag.

To turn a check off, add its id to `limbo.disabled-checks`. The server log names the checks a rejected connection failed, for example:

```
Limbo: SomeBot rejected (chunk-batch:impossible-chunk-rate,rotation-continuity:yaw-discontinuity)
```

## Verified players

With the default `remember-days: 0`, every join is verified. A higher value lets a player rejoin without checks for that many days. Verified players are kept in memory only, so a restart always verifies everyone again.

If a real player is stuck on a check, `/sentinel verify <player>` lets their next join skip the limbo and the captcha once.

---

<div align="center">

<sub>← [Configuration](configuration.md) · [Docs home](README.md) · [Captcha](captcha.md) →</sub>

<sub>Need help? [Discord](https://discord.gg/getsentinel) · [getsentinel.xyz](https://getsentinel.xyz/)</sub>

</div>
