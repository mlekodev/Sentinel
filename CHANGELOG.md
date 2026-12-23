# Changelog

## 1.1.0

**Update from 1.0.0 and 1.0.1.** Those versions could permanently ban real players for ordinary behaviour.

### Real players are no longer banned by mistake

- **Movement:** standing still and looking around once, or walking the same route as someone else, no longer counts as copied movement.
- **Chat:** several new players writing the same short message, such as "good morning", are no longer treated as a bot wave.
- **Names:** similar names such as `Kuba_PL` and `Maja_PL` are no longer treated as a series.

### New

- **Older servers:** Sentinel now runs on Bukkit, Spigot, Paper and forks from 1.8.8, on Java 17 or newer. Before, it needed Paper 1.20.6.
- **Older players on Velocity:** the limbo and captcha now work for every client version Velocity accepts.
- **`/sentinel unban <player|ip>`:** lifts Sentinel's bans on a player and their address. Bans made by staff stay.
- **Better bot name detection:** catches numbered names (`liproxy1`, `liproxy2`, `liproxy3`), a shared beginning with random characters (`liproxy_rUT`, `liproxy_ogO`), and groups of names made of digits or random characters.
- **IPv6 bans:** a banned bot can no longer come back by switching to another address in its own `/64` range.
- **Repeated failures:** an IP that keeps failing the limbo or captcha has to wait longer each time.

### Fixed

- The captcha accepts look-alike characters, such as `S` where it drew a `9`.
- Players kicked or banned during the check on older servers now see the reason.
- A bot that returns after its temporary ban ran out can be banned again.
- `/sentinel reload` now also applies the detection settings.
- Many smaller fixes to the limbo on Paper and Velocity.

### How to update

1. Stop the server and delete the old `Sentinel-Paper-<version>.jar`. The file is now called `Sentinel-Spigot-<version>.jar`, and having both causes problems.
2. Put the new jar in `plugins/` and start the server. Your settings are kept.
3. Unban players who were banned by mistake with `/sentinel unban <player>`. For bans made by 1.0.0 or 1.0.1, also run `/sentinel unban <ip>`, because those versions did not store which player an address belonged to.

On Velocity, bans made by older versions can only be lifted by address. To clear an account, stop the proxy and delete its line in `plugins/sentinel/bans.tsv`.

### Known limits

- Paper 26.4.1 is not supported yet.
- Paper 1.14.4 does not start on Java 17, so Sentinel cannot run on it. Use Velocity in front of it.
- Paper 1.8.8, 1.13.2, 1.15.2 and 1.16.5 need an extra setting on Java 17. See the [README](https://github.com/mlekodev/Sentinel#requirements).
