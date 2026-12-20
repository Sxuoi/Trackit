// Builds a release and refuses anything that could cost people their history when they update.
// Usage: node tools/release.mjs             checks, tests, builds and leaves the APK in build/release
//        node tools/release.mjs --publish   the same, then pushes and creates the GitHub release
// Needs JAVA_HOME, ANDROID_HOME, TRACKIT_SIGNING (see README) and release notes in CHANGELOG.md.
import { execFileSync, spawnSync } from 'node:child_process'
import { copyFileSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { createHash } from 'node:crypto'
import { join } from 'node:path'

// Android only updates an app that has the same ID and the same signing key. Neither may ever change.
const APP_ID = 'id.trackit'
const CERTIFICATE = 'fff30cf8e5927bb8072ef0ff2ed0358dd3f884b0284fc708e27441c238de594b'

const stop = (message) => { console.error(`STOPPED  ${message}`); process.exit(1) }
const ok = (message) => console.log(`ok       ${message}`)
const git = (...args) => execFileSync('git', args, { encoding: 'utf8' }).trim()
const windows = process.platform === 'win32'
const gradle = (...args) => spawnSync(windows ? '.\\gradlew.bat' : './gradlew', [...args, '--console=plain'], { stdio: 'inherit', shell: windows }).status === 0
const read = (text, pattern, what) => text.match(pattern)?.[1] ?? stop(`${what} not found in app/build.gradle.kts`)

const build = readFileSync('app/build.gradle.kts', 'utf8')
const name = read(build, /versionName = "([^"]+)"/, 'versionName')
const code = Number(read(build, /versionCode = (\d+)/, 'versionCode'))
const tag = `v${name}`
const changelog = readFileSync('CHANGELOG.md', 'utf8').replaceAll('\r\n', '\n')
const notes = changelog.split(/^## /m).find((part) => part.split('\n')[0].trim() === name)?.split('\n').slice(1).join('\n').trim()

if (read(build, /applicationId = "([^"]+)"/, 'applicationId') !== APP_ID) stop(`applicationId must stay ${APP_ID}`)
if (!process.env.TRACKIT_SIGNING) stop('TRACKIT_SIGNING is not set, so this would be signed with a debug key')
if (git('status', '--porcelain')) stop('commit or undo your changes first')
if (!notes) stop(`add a "## ${name}" section to CHANGELOG.md`)
if (git('tag', '--list', tag)) stop(`${tag} exists already: raise versionName and versionCode`)

const tags = git('tag', '--list', 'v*', '--sort=-creatordate').split('\n').filter(Boolean)
for (const old of tags) {
  const before = Number(git('show', `${old}:app/build.gradle.kts`).match(/versionCode = (\d+)/)[1])
  if (code <= before) stop(`versionCode ${code} must be higher than ${before} (${old})`)
}
if (tags.length) {
  // A released database layout is what people have on their phones: new versions may be added, old ones never edited.
  const changed = git('diff', '--name-status', tags[0], 'HEAD', '--', 'app/schemas').split('\n').filter((line) => line && !line.startsWith('A'))
  if (changed.length) stop(`released database schemas changed:\n${changed.join('\n')}`)
}
const sources = readdirSync('app/src/main/java', { recursive: true, withFileTypes: true }).filter((f) => f.isFile())
if (sources.some((f) => /fallbackToDestructive/i.test(readFileSync(join(f.parentPath, f.name), 'utf8')))) stop('a destructive database fallback deletes people\'s history')
ok(`version ${name} (${code}), after ${tags[0] ?? 'nothing'}`)

if (!gradle(':core:test', ':app:testDebugUnitTest', ':app:assembleRelease')) stop('the tests or the build failed')
ok('tests and build')

const tools = join(process.env.ANDROID_HOME, 'build-tools')
const signer = join(tools, readdirSync(tools).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).at(-1), 'lib', 'apksigner.jar')
const built = 'app/build/outputs/apk/release/app-release.apk'
const certificates = execFileSync(join(process.env.JAVA_HOME, 'bin', 'java'), ['-jar', signer, 'verify', '--print-certs', built], { encoding: 'utf8' })
if (certificates.match(/certificate SHA-256 digest: ([0-9a-f]+)/)?.[1] !== CERTIFICATE) stop('signed with the wrong key: nobody could install this over the version they have')
ok('signed with the release key')

mkdirSync('build/release', { recursive: true })
const apk = `build/release/Trackit-${name}.apk`
copyFileSync(built, apk)
const sha = createHash('sha256').update(readFileSync(apk)).digest('hex')
writeFileSync('build/release/notes.md', `${notes}\n\nInstall it over your current version to keep your transactions.\n\nSHA-256 of the APK: \`${sha}\`\n`)
ok(`${apk}\n         SHA-256 ${sha}`)

if (process.argv.includes('--publish')) {
  execFileSync('git', ['push', 'origin', 'HEAD'], { stdio: 'inherit' })
  execFileSync('gh', ['release', 'create', tag, apk, '--title', `Trackit ${name}`, '--notes-file', 'build/release/notes.md', '--target', git('rev-parse', 'HEAD')], { stdio: 'inherit' })
  execFileSync('git', ['fetch', '--tags', 'origin'], { stdio: 'inherit' })
  ok('published')
} else console.log('Not published. Run it again with --publish when you are happy with it.')
