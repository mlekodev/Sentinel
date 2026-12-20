<div align="center">

<a href="README.md"><img src="../.github/assets/logo-128.png" alt="Sentinel" width="56"></a>

# In-game detection

<sub>[Docs home](README.md) · [Configuration](configuration.md) · [Verification](verification.md) · [Captcha](captcha.md) · [Network filter](network-filter.md) · [In-game detection](detection.md) · [Commands](commands.md)</sub>

</div>

---

Some bots pass the limbo and the captcha, for example when a person solves captchas for a bot farm. Sentinel keeps watching players who joined in the last **10 minutes** for the signs of a bot wave. Anything recognised as a bot is banned at once. There is no "alert only" mode.

Only new players are judged, because bot waves join and act together. Regulars who have been online longer are never judged.

## What is detected

### Chat waves

Many bots post the same advert or spam. When `chat.cluster-size` (default 3) new players send the same or nearly the same message within `chat.cluster-window-seconds` (default 20), all of them are banned.

Messages are normalised before comparing: case, common character swaps (`0` for `o`, `1` or `l` for `i`), punctuation and repeated letters are ignored, so small changes per bot do not hide the wave. Longer messages are compared by shared letter groups, short ones by edit distance.

### Copied movement

Replay bots record one real player and play that movement back on many accounts, a little later. Sentinel compares every new player's last 10 seconds of movement (`movement.window-ticks`, 200 ticks) with everyone else's, shifted by up to 5 seconds (`movement.max-lag-ticks`, 100 ticks). A close match (`movement.correlation-threshold`, default `0.8`) counts as a copy.

- Small network delays and the server pulling a bot back do not hide the copy.
- Players standing still are never compared.
- The head must turn as well, so players carried together by water, pistons, vehicles or a mob farm never match.

In a local test, three bots copying a player with a 2-second delay were all found, with matches between 0.85 and 0.98.

### Generated names

Bot tools generate names from a pattern. One strange name alone adds only a little risk, because many real players have strange names. A ban needs a pattern across recent joins (`nicknames.window`, default 200):

- several names with the same shape that share a beginning or ending, such as `Bot_1234`, `Bot_5521`, `Bot_9013`;
- several random-looking names with the same shape, ignoring case.

## What happens to a bot

When a finding reaches `ban-threshold` (default `0.6`):

1. The account is banned (`ban-minutes`, default `0` = forever).
2. Its IP is banned on this server (`ban-ip: true`). Local and private addresses are never IP-banned, so a shared network or a proxy cannot lock everyone out.
3. The player is kicked.
4. Staff with `sentinel.alerts` see a message such as `Banned Bot_1234 [nickname] ... (0.90)`.
5. `BotDetectedEvent` is fired for other plugins.

Bans go into the server's normal ban list, with `Sentinel (...)` and the reason as the source. Undo a wrong ban with `/pardon <player>` and `/pardon-ip <ip>`.

IP bans are local to your server. Sentinel never shares them with other servers.

## Settings

All options are in the `detection` section; see [configuration.md](configuration.md#detection). This section is read at startup, so restart the server after changing it.

---

<div align="center">

<sub>← [Network filter](network-filter.md) · [Docs home](README.md) · [Commands](commands.md) →</sub>

<sub>Need help? [Discord](https://discord.gg/getsentinel) · [getsentinel.xyz](https://getsentinel.xyz/)</sub>

</div>
