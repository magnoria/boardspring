import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'

// ---------- 서비스 워커 ----------
function worker(windows = []) {
    const handlers = {}, shown = [], opened = []
    const self = {
        addEventListener: (name, handler) => { handlers[name] = handler },
        skipWaiting() {},
        location: { origin: 'https://site.test' },
        registration: { showNotification: async (title, options) => { shown.push({ title, ...options }) } },
        clients: { matchAll: async () => windows, openWindow: async url => { opened.push(url) } },
    }
    new Function('self', readFileSync(new URL('../public/sw.js', import.meta.url), 'utf8'))(self)
    const fire = async (name, event) => {
        let work
        handlers[name]({ ...event, waitUntil: promise => { work = promise } })
        await work
    }
    return { handlers, shown, opened, fire }
}
const page = focused => ({ focused, messages: [], async focus() { return this }, postMessage(message) { this.messages.push(message) } })
const click = data => ({ notification: { data, close() {} } })

test('서비스 워커는 알림을 띄우고 열린 화면에 알리며, 화면 파일은 가로채지 않는다', async () => {
    const open = page(true)
    const sw = worker([open])
    assert.equal(sw.handlers.fetch, undefined)
    await sw.fire('push', { data: { json: () => ({ title: '새 댓글', body: '민지님', path: '/posts/3', id: 7 }) } })
    assert.deepEqual([sw.shown[0].title, sw.shown[0].tag, sw.shown[0].data], ['새 댓글', 'notification-7', { path: '/posts/3', id: 7 }])
    assert.deepEqual(open.messages, [{ type: 'notifications-changed' }])
    // 내용을 읽지 못해도 알림은 띄운다
    await sw.fire('push', { data: { json: () => { throw new SyntaxError() } } })
    await sw.fire('push', {})
    assert.equal(sw.shown.length, 3)
})

test('알림을 누르면 열린 화면을 이동시키고, 없으면 새로 연다', async () => {
    const back = page(false), front = page(true)
    await worker([back, front]).fire('notificationclick', click({ path: '/posts/3', id: 7 }))
    assert.deepEqual([back.messages, front.messages], [[], [{ type: 'open', target: '/posts/3?notification=7' }]])

    const closed = worker()
    for (const path of ['/meetups/2', '//evil.test/a', 'https://evil.test', undefined]) await closed.fire('notificationclick', click({ path }))
    assert.deepEqual(closed.opened, ['/meetups/2', '/', '/', '/'])
})

// ---------- 켜기·끄기 ----------
const KEY = 'BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4'
const store = new Map()
globalThis.localStorage = { getItem: key => store.get(key) ?? null, setItem: (key, value) => store.set(key, String(value)), removeItem: key => store.delete(key) }
globalThis.window = { PushManager: {}, Notification: {}, navigator: {}, addEventListener() {}, dispatchEvent() {} }
let subscription = null, serverKey = KEY, posts = [], permission = 'default', answer = 'granted'
const newSubscription = key => ({
    options: { applicationServerKey: Uint8Array.from(Buffer.from(key, 'base64url')).buffer },
    toJSON: () => ({ endpoint: 'https://push.test/1', keys: { p256dh: 'p', auth: 'a' } }),
    async unsubscribe() { subscription = null },
})
let closed = 0
const registration = { getNotifications: async () => [{ close() { closed++ } }], pushManager: {
    getSubscription: async () => subscription,
    subscribe: async ({ applicationServerKey }) => (subscription = newSubscription(applicationServerKey)),
} }
Object.defineProperty(globalThis, 'navigator', { configurable: true, value: { userAgent: 'Android', serviceWorker: {
    getRegistration: async () => registration, register: async () => registration, ready: Promise.resolve(registration) } } })
globalThis.Notification = { get permission() { return permission }, requestPermission: async () => (permission = answer) }
let onPost = () => {}
globalThis.fetch = async (url, options = {}) => {
    if (options.method === 'POST') { posts.push(JSON.parse(options.body)); onPost(); return new Response(null, { status: 204 }) }
    return new Response(JSON.stringify({ publicKey: serverKey }), { headers: { 'content-type': 'application/json' } })
}
const { pushState, recheckPush, syncPush, turnOffPush, turnOnPush } = await import('../src/utils/push.js')
const login = (userId, email = 'a@example.test') => { store.set('token', 't'); store.set('userId', userId); store.set('email', email) }

test('켜면 서버에 등록하고, 다시 열면 맞추고, 끄면 없앤다', async () => {
    login('1')
    await syncPush()
    assert.equal(pushState(), 'off')
    await turnOnPush()
    assert.equal(pushState(), 'on')
    assert.deepEqual(posts, [{ endpoint: 'https://push.test/1', keys: { p256dh: 'p', auth: 'a' } }])
    await syncPush()
    assert.equal(posts.length, 2)
    await turnOffPush()
    assert.deepEqual([pushState(), subscription], ['off', null])
})

test('다른 회원이나 체험 계정이 로그인하면 앞 회원의 알림을 끊는다', async () => {
    for (const [id, email, state] of [['2', 'b@example.test', 'off'], ['12', 'demo@boardspring.demo', 'hidden']]) {
        login('1')
        await turnOnPush()
        posts = []
        login(id, email)
        await syncPush()
        assert.deepEqual([pushState(), subscription, posts.length], [state, null, 0])
    }
})

const logout = () => { store.delete('token'); store.delete('userId') }

test('등록하는 사이 로그아웃하면 남기지 않는다', async () => {
    login('1')
    let off
    onPost = () => { logout(); off = turnOffPush() }
    await turnOnPush()
    await off
    onPost = () => {}
    assert.deepEqual([pushState(), subscription, store.get('pushOwner'), store.get('pushTurningOff')], ['hidden', null, undefined, undefined])
    assert.ok(closed > 0)   // 떠 있던 알림도 치운다
})

test('끄다가 앱이 닫히면 로그인하지 않았어도 다음에 열 때 마저 끈다', async () => {
    login('1')
    await turnOnPush()
    logout()
    store.set('pushTurningOff', 'true')
    await syncPush()
    assert.deepEqual([pushState(), subscription], ['hidden', null])
})

test('로그인이 만료돼도 알림은 이어지고, 로그인하지 않고 끌 수 있다', async () => {
    login('1')
    await turnOnPush()
    logout()
    await syncPush()
    assert.equal(pushState(), 'on')
    assert.notEqual(subscription, null)
    await turnOffPush()
    assert.deepEqual([pushState(), subscription], ['hidden', null])
})

test('화면으로 돌아오면 권한이 바뀌었을 때만 다시 확인한다', async () => {
    login('1')
    await syncPush()
    assert.equal(recheckPush(), undefined)
    permission = 'denied'
    await recheckPush()
    assert.equal(pushState(), 'denied')
    permission = 'granted'
    await recheckPush()
    assert.equal(pushState(), 'off')
})

test('로그인한 뒤에는 우리 사이트 안의 주소로만 돌아간다', async () => {
    const kept = new Map()
    globalThis.sessionStorage = { getItem: key => kept.get(key) ?? null, setItem: (key, value) => kept.set(key, value), removeItem: key => kept.delete(key) }
    const { rememberAfterLogin, takeAfterLogin } = await import('../src/utils/afterLogin.js')
    const after = path => { rememberAfterLogin(path); return takeAfterLogin() }
    assert.deepEqual(['/posts/3?notification=7', '//evil.test', '/\\evil.test', 'https://evil.test'].map(after), ['/posts/3?notification=7', '/', '/', '/'])
    assert.equal(takeAfterLogin(), '/')
})

test('서버 키가 바뀌면 다시 등록하고, 키가 없거나 막혀 있으면 켜지 않는다', async () => {
    login('1')
    await turnOnPush()
    const old = subscription
    serverKey = 'BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8'
    await syncPush()
    assert.equal(pushState(), 'on')
    assert.notEqual(subscription, old)
    serverKey = null
    await syncPush()
    assert.equal(pushState(), 'hidden')
    serverKey = KEY
    answer = 'denied'
    await turnOnPush()
    assert.equal(pushState(), 'denied')
})
