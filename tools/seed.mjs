// Fills the debug app on an emulator with a realistic month, for looking at the design. REPLACES the debug app's data.
// Usage: node tools/seed.mjs [path to adb]
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readdirSync, readFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { DatabaseSync } from 'node:sqlite'

const ADB = process.argv[2] ?? 'adb'
const adb = (args, input) => execFileSync(ADB, args, { input, maxBuffer: 1 << 26 })
const schemas = 'app/schemas/id.trackit.data.TrackitDatabase'
const version = Math.max(...readdirSync(schemas).map((f) => parseInt(f)))
const { database } = JSON.parse(readFileSync(`${schemas}/${version}.json`, 'utf8'))

const dir = mkdtempSync(join(tmpdir(), 'trackit-seed-'))
const db = new DatabaseSync(join(dir, 'trackit.db'))
for (const e of database.entities) {
  db.exec(e.createSql.replaceAll('${TABLE_NAME}', e.tableName))
  for (const i of e.indices ?? []) db.exec(i.createSql.replaceAll('${TABLE_NAME}', e.tableName))
}
for (const q of database.setupQueries) db.exec(q)
db.exec(`PRAGMA user_version = ${version}`)

const [JAGO, BRI, KROM, DANA, GOPAY, GOJEK, SPAY] = ['com.jago.digitalBanking', 'id.co.bri.brimo', 'com.krom.android', 'id.dana', 'com.gojek.gopay', 'com.gojek.app', 'com.shopeepay.id']
// [days ago, time, app, amount, merchant, direction, type, flag]
const rows = [
  [0, '08:12', JAGO, 25000, 'Kopi Kenangan'], [0, '12:40', SPAY, 18500, 'Indomaret'], [0, '13:05', GOPAY, 31000, 'Sate Senayan'], [0, '13:05', GOJEK, 31000, 'Sate Senayan', 'OUT', 'PAYMENT', 'dup'], [0, '14:30', KROM, 75000, 'Budi Santoso', 'IN', 'TRANSFER'],
  [1, '09:20', BRI, 100000, 'DANA', 'OUT', 'WALLET_TOP_UP', 'out'], [1, '09:21', DANA, 100000, 'BRI', 'IN', 'WALLET_TOP_UP', 'out'], [1, '15:02', DANA, 5000, 'Parkir'], [1, '15:22', BRI, 399000, 'Uniqlo Paragon Semarang'], [1, '19:48', GOPAY, 14000, 'GoRide'],
  [2, '07:55', SPAY, 2000, 'Parkir Kampus'], [2, '12:15', GOPAY, 22000, 'Warung Bu Tini'], [2, '20:10', JAGO, 186000, 'Netflix'],
  [3, '11:32', DANA, 51000, 'Telkomsel'], [3, '18:27', JAGO, 67500, 'Ayam Geprek Bensu'], [4, '10:00', BRI, 250000, 'Siti Aminah', 'OUT', 'TRANSFER'],
  [5, '08:40', SPAY, 12500, 'Alfamart'], [5, '13:10', GOPAY, 28000, 'Mie Gacoan'], [6, '16:45', JAGO, 89000, 'Gramedia'], [7, '12:05', GOPAY, 24000, 'Nasi Padang Sederhana'], [8, '19:30', DANA, 45000, 'Cinema XXI'],
  [9, '09:00', BRI, 149000, 'Indihome'], [10, '12:20', SPAY, 19000, 'Indomaret'], [11, '17:15', KROM, 12841, null, 'IN', 'OTHER'], [11, '18:40', GOPAY, 36000, 'Martabak Orins'], [12, '08:05', JAGO, 27000, 'KOPI KENANGAN'],
  [13, '14:50', BRI, 500000, null, 'OUT', 'CASH_WITHDRAWAL'], [14, '12:30', DANA, 23000, 'Soto Bangkong'], [15, '10:10', BRI, 6500, null, 'OUT', 'FEE'], [16, '09:00', BRI, 5750000, 'PT Maju Bersama', 'IN', 'TRANSFER'], [16, '19:00', JAGO, 112000, 'Superindo'], [17, '07:45', GOPAY, 11000, 'GoRide'],
  ...Array.from({ length: 24 }, (_, i) => [20 + i, '12:00', [JAGO, GOPAY, SPAY, DANA][i % 4], [18000, 42000, 125000, 9000, 64000, 23500][i % 6], ['Indomaret', 'Warteg Bahari', 'Shell', 'Parkir', 'Solaria', 'Kopi Janji Jiwa'][i % 6]]),
]
const at = (days, time) => { const d = new Date(); d.setDate(d.getDate() - days); const [h, m] = time.split(':'); d.setHours(+h, +m, 0, 0); return d.getTime() }
const rp = (n) => 'Rp' + String(n).replace(/\B(?=(\d{3})+$)/g, '.')
const insert = db.prepare('INSERT INTO transactions (fingerprint, notificationKey, sourcePackage, occurredAtMillis, title, text, amountIdr, direction, merchant, type, bankCategory, duplicateOfId, excludedFromTotals) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)')
let last = 0
for (const [i, [days, time, app, amount, merchant, dir = 'OUT', type = 'PAYMENT', flag]] of rows.entries()) {
  const text = dir === 'IN' ? `Kamu menerima ${rp(amount)}${merchant ? ` dari ${merchant}` : ''}.` : `Pembayaran ${rp(amount)}${merchant ? ` ke ${merchant}` : ''} berhasil.`
  const id = insert.run(`seed-${i}`, `k${i}`, app, at(days, time), dir === 'IN' ? 'Uang masuk' : 'Pembayaran berhasil', text, amount, dir, merchant, type, null, flag === 'dup' ? last : null, flag === 'out' ? 1 : 0).lastInsertRowid
  if (flag !== 'dup') last = id
}
const review = db.prepare('INSERT INTO reviews (fingerprint, notificationKey, sourcePackage, occurredAtMillis, title, text, reason, suggestedAmountIdr) VALUES (?,?,?,?,?,?,?,?)')
review.run('r1', 'r1', DANA, at(0, '10:26'), 'DANA', 'Transaksi Rp50.000 tercatat di akun kamu', 'NO_DIRECTION', 50000)
review.run('r2', 'r2', BRI, at(0, '09:14'), 'BRImo', 'Sensitive notification content hidden', 'HIDDEN_BY_ANDROID', null)
review.run('r3', 'r3', SPAY, at(1, '21:03'), 'ShopeePay', 'Tagihan Rp84.000 dan Rp48.000 sudah dibayar', 'AMBIGUOUS_AMOUNT', null)
db.close()

adb(['shell', 'am force-stop id.trackit; run-as id.trackit sh -c "mkdir -p databases; rm -f databases/trackit.db*"'])
adb(['push', join(dir, 'trackit.db'), '/data/local/tmp/trackit-seed.db'])
adb(['shell', 'cat /data/local/tmp/trackit-seed.db | run-as id.trackit sh -c "cat > databases/trackit.db"; rm /data/local/tmp/trackit-seed.db'])
rmSync(dir, { recursive: true, force: true })
console.log(`Seeded ${rows.length} transactions and 3 review items.`)
