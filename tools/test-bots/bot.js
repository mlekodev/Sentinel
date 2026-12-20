// Local test clients for Sentinel. Only point these at servers you run yourself.
//
// Usage: node bot.js <join|flood|chat> [--host 127.0.0.1] [--port 25599] [--count 1] [--version 1.20.6]
//
// Every mode prints one JSON line per bot with its outcome, so results are easy to assert on.

import mineflayer from 'mineflayer'

const args = process.argv.slice(2)
const mode = args[0] ?? 'join'
const option = (name, fallback) => {
  const index = args.indexOf(`--${name}`)
  return index >= 0 ? args[index + 1] : fallback
}

const host = option('host', '127.0.0.1')
const port = Number(option('port', '25599'))
const count = Number(option('count', mode === 'chat' ? '3' : '1'))
const version = option('version', '1.20.6')
const timeoutMs = Number(option('timeout', '30000'))

if (!['join', 'flood', 'chat'].includes(mode)) {
  console.error(`unknown mode: ${mode}`)
  process.exit(2)
}

const report = (name, outcome, detail = '') =>
  console.log(JSON.stringify({ bot: name, mode, outcome, detail: String(detail) }))

function run (index) {
  return new Promise((resolve) => {
    const name = `SentinelTest${index}`
    const started = Date.now()
    let settled = false
    const finish = (outcome, detail) => {
      if (settled) return
      settled = true
      clearTimeout(timer)
      report(name, outcome, detail)
      bot.end()
      resolve(outcome)
    }

    const bot = mineflayer.createBot({ host, port, username: name, version, auth: 'offline' })
    const timer = setTimeout(() => finish('timeout', `${timeoutMs} ms`), timeoutMs)

    bot.once('spawn', () => {
      const elapsed = Date.now() - started
      if (mode === 'join') {
        finish('spawned', `${elapsed} ms`)
      } else if (mode === 'chat') {
        bot.chat('join my server at example dot com for free ranks')
        setTimeout(() => finish('spawned', `${elapsed} ms, message sent`), 2000)
      } else {
        // Raw arm-swing packets: tiny, valid, and easy to send far beyond any human rate.
        for (let i = 0; i < 5000; i++) bot._client.write('arm_animation', { hand: 0 })
        setTimeout(() => finish('survived-flood', 'connection still open'), 3000)
      }
    })
    bot.on('kicked', (reason) => finish('kicked', typeof reason === 'string' ? reason : JSON.stringify(reason)))
    bot.on('end', (reason) => finish('disconnected', reason))
    bot.on('error', (error) => finish('error', error.message))
  })
}

const outcomes = await Promise.all(Array.from({ length: count }, (_, i) => run(i)))
process.exit(outcomes.every((o) => o === 'spawned') ? 0 : 1)
