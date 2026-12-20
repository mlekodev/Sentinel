// Replay-bot test for Sentinel's movement detector. Only point this at servers you run yourself.
//
// A leader walks around at random; every follower sends the leader's movement again, lagTicks later.
// Usage: node replay.js [--port 25599] [--lag 40] [--seconds 45] [--names A,B,C]

import mineflayer from 'mineflayer'

const args = process.argv.slice(2)
const option = (name, fallback) => {
  const i = args.indexOf(`--${name}`)
  return i >= 0 ? args[i + 1] : fallback
}
const port = Number(option('port', '25599'))
const lag = Number(option('lag', '40'))
const seconds = Number(option('seconds', '45'))
const followers = option('names', 'Bot_4821,Bot_1937,Bot_6604').split(',')
const events = []
const log = (who, what) => events.push({ who, what })

const history = []
const current = {}
const leader = mineflayer.createBot({ host: '127.0.0.1', port, username: 'Walker', version: '1.20.6', auth: 'offline' })
const write = leader._client.write.bind(leader._client)
leader._client.write = (name, params) => {
  if (name === 'position' || name === 'position_look') Object.assign(current, { x: params.x, y: params.y, z: params.z })
  if (name === 'look' || name === 'position_look') Object.assign(current, { yaw: params.yaw, pitch: params.pitch })
  if (params && 'onGround' in params) current.onGround = params.onGround
  return write(name, params)
}
leader.once('spawn', () => {
  log('Walker', 'spawned')
  leader.setControlState('forward', true)
  setInterval(() => {
    leader.look(Math.random() * Math.PI * 2, (Math.random() - 0.5) * 0.6, true)
    leader.setControlState('jump', Math.random() < 0.3)
    leader.setControlState('sprint', Math.random() < 0.5)
  }, 700)
  setInterval(() => {
    if (current.x !== undefined && current.yaw !== undefined) history.push({ ...current })
  }, 50)
})
leader.on('kicked', (r) => log('Walker', 'kicked ' + JSON.stringify(r).slice(0, 80)))

for (const name of followers) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port, username: name, version: '1.20.6', auth: 'offline' })
  bot.once('spawn', () => {
    log(name, 'spawned')
    const pos = bot.entity.position.clone()
    bot.physicsEnabled = false
    // When the server rejects a move it teleports the bot back; continue from where the server put it.
    bot.on('forcedMove', () => pos.set(bot.entity.position.x, bot.entity.position.y, bot.entity.position.z))
    setInterval(() => {
      const i = history.length - 1 - lag
      if (i < 0) return
      const h = history[i]
      const prev = history[i - 1] ?? h
      pos.x += h.x - prev.x
      pos.y += h.y - prev.y
      pos.z += h.z - prev.z
      bot._client.write('position_look', {
        x: pos.x,
        y: pos.y,
        z: pos.z,
        yaw: h.yaw,
        pitch: h.pitch,
        onGround: h.onGround ?? true
      })
    }, 50)
  })
  bot.on('kicked', (r) => log(name, 'kicked: ' + (JSON.stringify(r).match(/"value":"([^"]{8,})"/g) || []).slice(-1).join('')))
  bot.on('error', () => {})
}

setTimeout(() => {
  console.log(JSON.stringify({ samples: history.length, events }, null, 1))
  process.exit(0)
}, seconds * 1000)
