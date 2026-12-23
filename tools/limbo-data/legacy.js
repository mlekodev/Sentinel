/*
 * Builds the registry codecs the Velocity limbo sends to 1.16-1.20.4 clients, which need full registry data instead
 * of the names 1.20.5+ clients get. Source: the login packets recorded in PrismarineJS minecraft-data (MIT).
 *
 * The limbo has one dimension and one biome, so every other dimension and biome is dropped. The biome gets id 0,
 * the id the limbo's empty chunks use.
 *
 * Usage: NODE_PATH=<node_modules with minecraft-data and prismarine-nbt> node tools/limbo-data/legacy.js <output dir>
 */
const fs = require('fs')
const path = require('path')
const zlib = require('zlib')
const nbt = require('prismarine-nbt')

// Protocol -> release whose recorded login packet is used. 1.19.3 and 1.20.3 have none of their own.
const SOURCES = {
  735: '1.16', 736: '1.16', 751: '1.16.2', 753: '1.16.2', 754: '1.16.2', 755: '1.17', 756: '1.17', 757: '1.18',
  758: '1.18.2', 759: '1.19', 760: '1.19.2', 761: '1.19.2', 762: '1.19.4', 763: '1.20', 764: '1.20.2', 765: '1.20.2'
}
const KEEP = {
  dimension: 'minecraft:overworld',
  'minecraft:dimension_type': 'minecraft:overworld',
  'minecraft:worldgen/biome': 'minecraft:plains'
}

const root = path.join(path.dirname(require.resolve('minecraft-data/package.json')), 'minecraft-data/data/pc')
const output = process.argv[2]
fs.mkdirSync(output, { recursive: true })

for (const [protocol, release] of Object.entries(SOURCES)) {
  const login = JSON.parse(fs.readFileSync(path.join(root, release, 'loginPacket.json')))
  const codec = { type: 'compound', name: '', value: login.dimensionCodec.value }
  for (const [registry, wanted] of Object.entries(KEEP)) {
    const tag = codec.value[registry]
    if (!tag) continue
    // 1.16 holds the entries directly in a list; later versions wrap them in {type, value}.
    const list = tag.type === 'list' ? tag.value : tag.value.value.value
    list.value = list.value.filter((entry) => entry.name.value === wanted)
    if (list.value.length !== 1) throw new Error(`${release}: ${registry} has no ${wanted}`)
    if (list.value[0].id) list.value[0].id.value = 0
  }
  const file = path.join(output, `${protocol}.nbt.gz`)
  fs.writeFileSync(file, zlib.gzipSync(nbt.writeUncompressed(codec), { level: 9 }))
  console.log(`${protocol} from ${release}: ${fs.statSync(file).size} bytes`)
}
