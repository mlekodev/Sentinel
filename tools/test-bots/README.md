# Sentinel test bots

Local clients for exercising Sentinel on a development server (`./gradlew :sentinel-spigot:runServer`,
`online-mode=false`, port 25599). Only point them at servers you run yourself.

```sh
npm install
node bot.js join             # one bot joins; expected to be held by the limbo checks
node bot.js flood            # floods packets after joining; expected to be closed by the limiter
node bot.js chat --count 3   # three bots send the same message; expected to be flagged
```

Each bot prints one JSON line with its outcome (`spawned`, `kicked`, `disconnected`, `timeout`, ...).
