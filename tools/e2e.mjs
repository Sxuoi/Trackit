// End-to-end check on an emulator or a phone with a debug build: posts fake notifications, then reads the app's database.
// Usage: node tools/e2e.mjs [path to adb]   (installs app-debug.apk and CLEARS the debug app's data)
import { execFileSync } from 'node:child_process'
import { mkdtempSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { DatabaseSync } from 'node:sqlite'

const ADB = process.argv[2] ?? 'adb'
const PKG = 'id.trackit'
const LISTENER = `${PKG}/${PKG}.capture.TransactionListenerService`
const adb = (...a) => execFileSync(ADB, a, { maxBuffer: 1 << 26 })
const sh = (c) => adb('shell', c).toString().trim()
const q = (s) => `'${s.replaceAll("'", `'\\''`)}'`
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const post = (tag, app, title, text) => sh(`cmd notification post -S bigtext -t ${q(title)} ${q(`${app}#${tag}`)} ${q(text)}`)

function read(sql) {
  const dir = mkdtempSync(join(tmpdir(), 'trackit-'))
  for (const f of ['trackit.db', 'trackit.db-wal']) {
    try { writeFileSync(join(dir, f), adb('exec-out', `run-as ${PKG} cat databases/${f}`)) } catch { /* no WAL yet */ }
  }
  const db = new DatabaseSync(join(dir, 'trackit.db'))
  const rows = db.prepare(sql).all(); db.close(); return rows
}
let failed = 0
// Notifications left over from an earlier run are captured again, correctly, so only rows from this run are checked.
const start = Number(sh('date +%s%3N'))
const check = (name, actual, expected) => {
  const ok = JSON.stringify(actual) === JSON.stringify(expected)
  if (!ok) failed++
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${ok ? '' : `\n      expected ${JSON.stringify(expected)}\n      actual   ${JSON.stringify(actual)}`}`)
}
const tx = () => read('SELECT sourcePackage s, amountIdr a, direction d, merchant m, type t, duplicateOfId IS NOT NULL dup, excludedFromTotals ex FROM transactions WHERE occurredAtMillis >= ' + start + ' ORDER BY id').map((r) => Object.values(r).join('|'))

adb('install', '-r', '-g', 'app/build/outputs/apk/debug/app-debug.apk')
sh(`cmd notification disallow_listener ${LISTENER}`); sh(`pm clear ${PKG}`)
// Android 15+ hides texts that look like one-time codes unless this is allowed (survives clearing app data).
const hides = Number(sh(`getprop ro.build.version.sdk`)) >= 35
const allowHidden = (mode) => hides && sh(`cmd appops set ${PKG} RECEIVE_SENSITIVE_NOTIFICATIONS ${mode}`)
allowHidden(`ignore`)
const reviews = () => read(`SELECT sourcePackage s, reason r, suggestedAmountIdr a FROM reviews WHERE occurredAtMillis >= ${start} ORDER BY id`).map((r) => Object.values(r).join(`|`))

// Posted before access is granted: must be picked up when the listener connects.
post('early', 'id.dana', 'DANA', 'Pembayaran Rp11.000 ke Alfamart berhasil.')
sh(`cmd notification allow_listener ${LISTENER}`); await sleep(4000)
check('notification that was already showing is captured on connect', tx(), ['id.dana|11000|OUT|Alfamart|PAYMENT|0|0'])

post('t1', 'com.jago.digitalBanking', 'Pembayaran berhasil', 'Pembayaran ke KOPI KENANGAN sebesar Rp25.000 dari Kantong Utama berhasil.')
post('t2', 'id.co.bri.brimo', 'BRImo', '08/12/2022 11:23:48 - Transaksi Top Up OVO 08999999999 sebesar Rp20.000,00 BERHASIL. Info lebih lanjut hubungi Call Center BRI 14017')
post('t3', 'com.krom.android', 'Uang masuk', 'Kamu menerima Rp75.000 dari BUDI SANTOSO.')
post('t4', 'com.gojek.gopay', 'GoPay', 'Pembayaran ke Sate Senayan berhasil Rp31.000')
post('t5', 'com.gojek.app', 'GoPay', 'Pembayaran ke Sate Senayan berhasil Rp31.000')
post('t6', 'com.shopeepay.id', 'ShopeePay', 'Pembayaran Rp18.500 ke Indomaret berhasil dengan ShopeePay.')
post('t7', 'com.shopeepay.id', 'ShopeePay', 'Pembayaran Rp18.500 ke Indomaret berhasil dengan ShopeePay.')
post('n1', 'com.shopee.id', 'Promo 12.12', 'Diskon s/d Rp100.000 pakai ShopeePay hari ini!')
post('n2', 'id.dana', 'DANA', 'Kode OTP 482913 untuk transaksi Rp120.000')
post('r1', 'id.dana', 'DANA', 'Transaksi Rp50.000 tercatat di akun kamu')
sh(`cmd notification post -t 'Mom' chat 'Transfer Rp999.000 berhasil'`)
await sleep(4000)
const BRI = 'id.co.bri.brimo|20000|OUT|OVO|WALLET_TOP_UP|0|1'
const expected = [
  'id.dana|11000|OUT|Alfamart|PAYMENT|0|0',
  'com.jago.digitalBanking|25000|OUT|KOPI KENANGAN|PAYMENT|0|0',
  ...(hides ? [] : [BRI]),
  'com.krom.android|75000|IN|BUDI SANTOSO|TRANSFER|0|0',
  'com.gojek.gopay|31000|OUT|Sate Senayan|PAYMENT|0|0',
  'com.gojek.app|31000|OUT|Sate Senayan|PAYMENT|1|0',
  'com.shopeepay.id|18500|OUT|Indomaret|PAYMENT|0|0',
  'com.shopeepay.id|18500|OUT|Indomaret|PAYMENT|0|0',
]
check('payments, top-up, sibling duplicate and two equal payments', tx(), expected)
const isHidden = (r) => r.includes(`HIDDEN_BY_ANDROID`)
check('unclear notification goes to review', reviews().filter((r) => !isHidden(r)), ['id.dana|NO_DIRECTION|50000'])
// Android also hides some OTPs and promotions. The app cannot see what they were, so they are listed too.
if (hides) check('hidden BRI notification goes to review', reviews().includes('id.co.bri.brimo|HIDDEN_BY_ANDROID|'), true)
const all = JSON.stringify([read('SELECT * FROM transactions'), read('SELECT * FROM reviews')])
check('OTP, promo and unrelated apps are not stored; phone number is masked', ['482913', 'Diskon', '999.000', '08999999999'].filter((s) => all.includes(s)), [])

sh(`cmd notification disallow_listener ${LISTENER}`); await sleep(1500)
sh(`cmd notification allow_listener ${LISTENER}`); await sleep(4000)
check('reconnecting does not record anything twice', tx(), expected)
if (hides) {
  allowHidden(`allow`)
  sh(`cmd notification disallow_listener ${LISTENER}`); await sleep(1000)
  sh(`cmd notification allow_listener ${LISTENER}`); await sleep(4000)
  check('once allowed, the hidden BRI notification is read in full', tx(), [...expected, BRI])
}

sh(`am force-stop ${PKG}`)
sh(`cmd notification disallow_listener ${LISTENER}`); sh(`cmd notification allow_listener ${LISTENER}`); await sleep(3000)
post('t8', 'id.dana', 'DANA', 'Pembayaran Rp7.000 ke Parkir berhasil.'); await sleep(3000)
check('captures again after the process was killed', tx().at(-1), 'id.dana|7000|OUT|Parkir|PAYMENT|0|0')
check('app has no internet permission', sh(`dumpsys package ${PKG}`).includes('android.permission.INTERNET'), false)
const crashes = sh(`logcat -d -b crash`).split('\n').filter((l) => l.includes(PKG))
check('no crashes', crashes, [])
console.log(failed ? `${failed} FAILED` : 'ALL PASSED'); process.exit(failed ? 1 : 0)
