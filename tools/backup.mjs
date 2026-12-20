// Backs the debug app up on an emulator, reinstalls it and checks that everything came back.
// Usage: node tools/backup.mjs [path to adb]   (run tools/seed.mjs first; needs an emulator image without Google Play, for its local backup storage)
import { execFileSync } from 'node:child_process'
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { DatabaseSync } from 'node:sqlite'

const ADB = process.argv[2] ?? 'adb'
const PKG = 'id.trackit'
const APK = 'app/build/outputs/apk/debug/app-debug.apk'
const LISTENER = `${PKG}/${PKG}.capture.TransactionListenerService`
// This test uninstalls the app, so it must never reach a real phone.
const serial = execFileSync(ADB, ['devices']).toString().match(/^(emulator-\d+)\s+device/m)?.[1]
if (!serial) { console.error('STOPPED: no emulator is running'); process.exit(1) }
const adb = (...a) => execFileSync(ADB, ['-s', serial, ...a], { maxBuffer: 1 << 26 })
const sh = (c) => adb('shell', c).toString().trim()
if (Number(sh('getprop ro.build.version.sdk')) < 31) { console.error('STOPPED: needs an emulator with Android 12 or newer, older ones cannot pretend to encrypt a backup'); process.exit(1) }
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
let failed = 0
const check = (name, ok, detail = '') => { if (!ok) failed++; console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${ok ? '' : `\n      ${detail}`}`) }
const pay = (tag, shop) => sh(`cmd notification post -S bigtext -t 'Pembayaran berhasil' 'com.jago.digitalBanking#${tag}' 'Pembayaran ke ${shop} sebesar Rp25.000 dari Kantong Utama berhasil.'`)

function everything() {
  const dir = mkdtempSync(join(tmpdir(), 'trackit-'))
  try {
    for (const f of sh(`run-as ${PKG} ls databases 2>/dev/null || true`).split(/\s+/).filter((f) => /^trackit\.db(-wal)?$/.test(f))) {
      writeFileSync(join(dir, f), adb('exec-out', `run-as ${PKG} cat databases/${f}`))
    }
    const db = new DatabaseSync(join(dir, 'trackit.db'))
    const tables = db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('transactions','reviews','seen') ORDER BY name").all()
    const rows = Object.fromEntries(tables.map(({ name }) => [name, db.prepare(`SELECT * FROM ${name} ORDER BY 1`).all()]))
    const healthy = db.prepare('PRAGMA integrity_check').get().integrity_check
    db.close()
    const switches = sh(`run-as ${PKG} cat shared_prefs/capture_sources.xml 2>/dev/null || true`)
    return { count: rows.transactions?.length ?? 0, healthy, all: JSON.stringify([rows, switches]) }
  } finally { rmSync(dir, { recursive: true, force: true }) }
}
const backup = () => sh(`bmgr backupnow ${PKG}`)
async function reinstall() {
  adb('uninstall', PKG); adb('install', APK); await sleep(1500)
  sh(`am start -W -n ${PKG}/.ui.MainActivity`); await sleep(1500)
}

const PARAMETERS = 'backup_local_transport_parameters'
const oldParameters = sh(`settings get secure ${PARAMETERS}`)
const encrypted = (on) => sh(`settings put secure ${PARAMETERS} is_encrypted=${on}`)
const wasOn = sh('bmgr enabled').includes('enabled')
sh('bmgr enable true'); sh('bmgr transport com.android.localtransport/.LocalTransport')
adb('install', '-r', APK)
// Switch one bank app off, so the settings have something to bring back.
execFileSync(ADB, ['-s', serial, 'shell', `am force-stop ${PKG}; run-as ${PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/capture_sources.xml'`], { input: '<map><set name="disabled_packages"><string>ovo.id</string></set></map>' })
sh(`cmd notification allow_listener ${LISTENER}`); sh(`am start -W -n ${PKG}/.ui.MainActivity`); await sleep(2500)
check('Android may back the app up while it listens', sh(`dumpsys package ${PKG}`).includes('BACKUP_IN_FOREGROUND'))

pay('b1', 'KOPI CADANGAN'); await sleep(2000)
const before = everything()
check('there is something to back up', before.count > 1 && before.all.includes('ovo.id'), `${before.count} transactions: run tools/seed.mjs first`)
encrypted(true); sh(`bmgr wipe com.android.localtransport/.LocalTransport ${PKG}`)
check('encrypted backup succeeds', /Package id\.trackit with result: Success/.test(backup()))
await sleep(3000); check('the listener is back after the backup', sh('dumpsys notification').split('Live notification listeners')[1]?.split('Snoozed')[0].includes(PKG))

await reinstall(); let after = everything()
check(`all ${before.count} transactions, reviews and settings are back`, after.all === before.all, `${after.count} transactions came back`)
check('the restored database is healthy', after.healthy === 'ok', after.healthy)

// Without a screen lock Android cannot encrypt the backup, so nothing may be uploaded.
encrypted(false); sh(`bmgr wipe com.android.localtransport/.LocalTransport ${PKG}`); backup(); await reinstall(); after = everything()
check('nothing is backed up without encryption', after.count === 0, `${after.count} transactions came back`)

sh(oldParameters === 'null' ? `settings delete secure ${PARAMETERS}` : `settings put secure ${PARAMETERS} '${oldParameters}'`)
if (!wasOn) sh('bmgr enable false')
check('no crashes', !sh('logcat -d -b crash').includes(PKG))
console.log(failed ? `${failed} FAILED` : 'ALL PASSED'); process.exit(failed ? 1 : 0)
