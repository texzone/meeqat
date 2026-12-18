// Run with Node and ffmpeg when changing res/raw audio. The app loads these compact
// display levels instantly and uses the original recordings for all playback.
import { execFileSync } from 'node:child_process'
import { mkdirSync, readdirSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const main = fileURLToPath(new URL('../app/src/main/', import.meta.url))
const dest = main + 'assets/waveforms/'
mkdirSync(dest, { recursive: true })
for (const name of readdirSync(main + 'res/raw/').filter(n => n.endsWith('.ogg'))) {
    const source = main + 'res/raw/' + name
    const rate = 16000
    const track = execFileSync('ffmpeg', ['-v', 'error', '-i', source, '-ac', '1', '-ar', String(rate),
        '-f', 's16le', '-'], {maxBuffer: 64 * 1024 * 1024})
    const duration = Math.round(Number(execFileSync('ffprobe', ['-v','error','-show_entries','format=duration',
        '-of','default=nw=1:nk=1',source])) * 1000)
    const samples = track.length / 2
    const bins = Math.max(256, Math.floor(duration / 15))
    const rms = []
    for (let i = 0; i < bins; i++) {
        const start = Math.floor(i * samples / bins)
        const end = Math.floor((i + 1) * samples / bins)
        let squares = 0
        for (let j = start; j < end; j++) squares += track.readInt16LE(j * 2) ** 2
        rms.push(Math.sqrt(squares / (end - start)))
    }
    const high = [...rms].sort((a,b) => a-b)[Math.floor(bins * .98)] || 1
    const output = Buffer.alloc(bins + 4)
    output.writeUInt32BE(duration)
    rms.forEach((v,i) => { output[i + 4] = Math.min(255, Math.round(v * 255 / high)) })
    writeFileSync(dest + name.replace('.ogg', '.wave'), output)
}
