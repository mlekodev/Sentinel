// Local test clients for Sentinel. Only point these at servers you run yourself.
//
// Usage: node bot.js <join|flood|chat|captcha> [--host 127.0.0.1] [--port 25599] [--count 1] [--version 1.20.6]
//        captcha mode also takes [--dump <dir>] to save raw map frames.
//
// Every mode prints one JSON line per bot with its outcome, so results are easy to assert on.

import { writeFileSync } from 'node:fs'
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

const dumpDir = option('dump', '')

if (!['join', 'flood', 'chat', 'captcha'].includes(mode)) {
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

    // Captcha mode: record what the limbo shows, answer wrongly every time and report what happened.
    const seen = { slots: [], mapIds: new Set(), frames: 0, distinctFrames: new Set(), prompts: [], wrong: 0 }
    if (mode === 'captcha') {
      bot._client.on('set_slot', (packet) => seen.slots.push(packet.slot))
      bot._client.on('map', (packet) => {
        seen.mapIds.add(packet.itemDamage ?? packet.mapId)
        if (!packet.data) return
        seen.frames++
        const key = Buffer.from(packet.data).toString('base64')
        if (!seen.distinctFrames.has(key) && dumpDir) {
          writeFileSync(`${dumpDir}/${name}-${seen.distinctFrames.size}.bin`, Buffer.from(packet.data))
        }
        seen.distinctFrames.add(key)
      })
      bot._client.on('system_chat', (packet) => {
        const text = String(packet.content ?? packet.formattedMessage ?? '')
        seen.prompts.push(text.slice(0, 160))
        // Answer wrongly a moment after every prompt; the server should draw a new challenge each time.
        setTimeout(() => {
          seen.wrong++
          bot.chat('WRONG')
        }, 1500)
      })
    }
    const summary = () =>
      JSON.stringify({
        slots: seen.slots,
        mapIds: [...seen.mapIds],
        mapPackets: seen.frames,
        distinctFrames: seen.distinctFrames.size,
        prompts: seen.prompts,
        wrongAnswers: seen.wrong
      })

    bot.once('spawn', () => {
      const elapsed = Date.now() - started
      if (mode === 'captcha') {
        // Keep listening until the server disconnects us after the last attempt.
        return
      } else if (mode === 'join') {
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
    const withSummary = (detail) => (mode === 'captcha' ? `${detail} | ${summary()}` : detail)
    bot.on('kicked', (reason) =>
      finish('kicked', withSummary(typeof reason === 'string' ? reason : JSON.stringify(reason))))
    bot.on('end', (reason) => finish('disconnected', withSummary(reason)))
    bot.on('error', (error) => finish('error', error.message))
  })
}

const outcomes = await Promise.all(Array.from({ length: count }, (_, i) => run(i)))
process.exit(outcomes.every((o) => o === 'spawned') ? 0 : 1)
