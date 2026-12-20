# Commands and permissions

All commands live under `/sentinel` and need `sentinel.command`. Each subcommand has its own permission on top.

| Command | Permission | What it does |
|---|---|---|
| `/sentinel status` | `sentinel.command` | Shows whether attack mode is on (and who turned it on), players verified and connections blocked in the last minute, and how many connections are in the limbo right now. |
| `/sentinel reload` | `sentinel.command.reload` | Reloads `config.yml` and the language files. |
| `/sentinel attack on` | `sentinel.command.attack` | Turns attack mode on by hand and draws a new captcha seed at once. It stays on until you turn it off. |
| `/sentinel attack off` | `sentinel.command.attack` | Turns attack mode off. Automatic detection keeps running. |
| `/sentinel verify <player>` | `sentinel.command.verify` | Gives the player a one-time pass: their **next** join skips the limbo and the captcha. Later joins are verified as usual. The pass lives in memory and is lost on restart. Use it for a real player who is stuck on a check. |
| `/sentinel lookup <ip>` | `sentinel.command.lookup` | Shows how the network filter classifies an IP: category (residential, mobile, hosting, VPN, Tor, unknown), ASN and organisation. |

## Other permissions

| Permission | What it does |
|---|---|
| `sentinel.alerts` | Receive staff messages in chat: attack mode started or ended, and every player banned as a bot. |

By default all permissions are given to server operators only.
