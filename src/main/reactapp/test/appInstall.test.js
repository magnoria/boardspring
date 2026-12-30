import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { installGuide, isInstalled, openInstallPrompt, subscribeInstall, watchInstallPrompt } from '../src/utils/appInstall.js'

const browser = standalone => ({ matchMedia: () => ({ matches: standalone }), navigator: {} })

test('설치 신호를 보관했다가 한 번만 설치 창을 띄운다', async () => {
    const target = new EventTarget()
    watchInstallPrompt(target)
    let changes = 0
    const stop = subscribeInstall(() => changes++)
    assert.equal(await openInstallPrompt(), false)

    let prompts = 0
    const event = Object.assign(new Event('beforeinstallprompt', { cancelable: true }), { prompt: async () => { prompts++ } })
    target.dispatchEvent(event)
    assert.equal(event.defaultPrevented, true)
    assert.equal(await openInstallPrompt(), true)
    assert.equal(await openInstallPrompt(), false)
    assert.equal(prompts, 1)

    assert.equal(isInstalled(browser(false)), false)
    target.dispatchEvent(new Event('appinstalled'))
    assert.equal(isInstalled(browser(false)), true)
    // 앱을 지우면 브라우저가 설치 신호를 다시 보낸다 → 버튼도 다시 보인다
    target.dispatchEvent(event)
    assert.equal(isInstalled(browser(false)), false)
    assert.equal(changes, 4)
    stop()
})

test('설치 창이 실패하면 안내로 넘어간다', async () => {
    const target = new EventTarget()
    watchInstallPrompt(target)
    target.dispatchEvent(Object.assign(new Event('beforeinstallprompt'), { prompt: async () => { throw new Error('x') } }))
    assert.equal(await openInstallPrompt(), false)
})

test('앱으로 연 화면을 알아본다', () => {
    assert.equal(isInstalled(browser(true)), true)
    assert.equal(isInstalled({ matchMedia: () => ({ matches: false }), navigator: { standalone: true } }), true)
})

test('브라우저마다 맞는 설치 방법을 안내한다', () => {
    const guide = (userAgent, maxTouchPoints) => installGuide({ userAgent, maxTouchPoints })
    const mac = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/18.0 Safari/605.1.15'
    assert.match(guide('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0) Safari/604.1'), /공유 버튼/)
    assert.match(guide(mac, 5), /공유 버튼/)
    assert.match(guide(mac, 0), /Dock/)
    assert.match(guide('Mozilla/5.0 (Linux; Android 15) Chrome/140 Mobile Safari/537.36'), /홈 화면에 추가/)
    assert.match(guide('Mozilla/5.0 (iPhone) KAKAOTALK 25.0'), /다른 앱 안/)
    assert.match(guide('Mozilla/5.0 (Windows NT 10.0) Chrome/140 Safari/537.36'), /주소창/)
})

test('매니페스트의 아이콘 파일이 실제로 있고 크기가 맞다', () => {
    const read = path => readFileSync(new URL(`../public${path}`, import.meta.url))
    const manifest = JSON.parse(read('/manifest.json'))
    for (const icon of manifest.icons) {
        const png = read(icon.src)
        assert.equal(`${png.readUInt32BE(16)}x${png.readUInt32BE(20)}`, icon.sizes)
    }
    const html = readFileSync(new URL('../index.html', import.meta.url), 'utf8')
    const apple = html.match(/apple-touch-icon" href="([^"]+)"/)[1]
    assert.ok(existsSync(new URL(`../public${apple}`, import.meta.url)))
})
