import test from 'node:test'
import assert from 'node:assert/strict'
import { apiFetch, apiFetchResponse, changePassword, initializeTokenRefresh, logout, saveSession, scheduleTokenRefresh, stopTokenRefresh, SESSION_EXPIRED_MESSAGE } from '../src/api/auth.js'

const jwt = (expSeconds) => `header.${btoa(JSON.stringify({ exp: expSeconds })).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_')}.signature`

function setup(token = 'expired-token') {
    const values = new Map([['token', token]])
    globalThis.localStorage = {
        getItem: key => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, value),
        removeItem: key => values.delete(key),
    }
    return values
}

test('renews an expired access token and retries the API request', async () => {
    const values = setup()
    const calls = []
    globalThis.fetch = async (url, options = {}) => {
        calls.push({ url, authorization: options.headers?.Authorization })
        if (url.endsWith('/refresh')) return Response.json({ token: 'new-access-token' })
        if (options.headers?.Authorization === 'Bearer expired-token') return new Response('', { status: 401 })
        return Response.json({ ok: true })
    }

    assert.deepEqual(await apiFetch('/api/admin/users'), { ok: true })
    assert.equal(values.get('token'), 'new-access-token')
    assert.equal(calls.filter(call => call.url.endsWith('/refresh')).length, 1)
    assert.equal(calls.at(-1).authorization, 'Bearer new-access-token')
})

test('shares a single refresh across concurrent expired requests', async () => {
    setup()
    let refreshCount = 0
    globalThis.fetch = async (url, options = {}) => {
        if (url.endsWith('/refresh')) {
            refreshCount++
            await new Promise(resolve => setTimeout(resolve, 10))
            return Response.json({ token: 'rotated-token' })
        }
        if (options.headers?.Authorization === 'Bearer expired-token') return new Response('', { status: 401 })
        return Response.json({ ok: true })
    }

    const results = await Promise.all([
        apiFetch('/api/admin/users'),
        apiFetch('/api/admin/activity'),
    ])
    assert.deepEqual(results, [{ ok: true }, { ok: true }])
    assert.equal(refreshCount, 1)
})

test('schedules renewal five minutes before access-token expiry', () => {
    setup()
    const originalSetTimeout = globalThis.setTimeout
    const originalClearTimeout = globalThis.clearTimeout
    let scheduledDelay
    globalThis.setTimeout = (_callback, delay) => {
        scheduledDelay = delay
        return 123
    }
    globalThis.clearTimeout = () => {}
    try {
        const exp = Math.floor(Date.now() / 1000) + 3600
        scheduleTokenRefresh(jwt(exp))
        assert.ok(scheduledDelay >= 54 * 60 * 1000 && scheduledDelay <= 55 * 60 * 1000)
    } finally {
        stopTokenRefresh()
        globalThis.setTimeout = originalSetTimeout
        globalThis.clearTimeout = originalClearTimeout
    }
})

test('preserves multipart request headers while using shared auth handling', async () => {
    setup('current-token')
    let requestHeaders
    globalThis.fetch = async (_url, options = {}) => {
        requestHeaders = options.headers
        return new Response('ok', { status: 200 })
    }
    const form = new FormData()
    form.append('file', new Blob(['data']), 'note.txt')
    await apiFetchResponse('/api/admin/files', { method: 'POST', body: form })
    assert.equal(requestHeaders['Content-Type'], undefined)
    assert.equal(requestHeaders.Authorization, 'Bearer current-token')
})

test('clears an expired session and shows a readable message when refresh fails', async () => {
    const values = setup()
    values.set('userName', 'tester')
    const session = new Map()
    globalThis.sessionStorage = { getItem: k => session.get(k) ?? null, setItem: (k, v) => session.set(k, v), removeItem: k => session.delete(k) }
    const events = []
    globalThis.window = { dispatchEvent: e => events.push(e.type) }
    globalThis.fetch = async (url) => {
        if (url.endsWith('/refresh')) return new Response('', { status: 401 })
        return Response.json({ status: 401, error: 'Unauthorized', path: '/api/notices' }, { status: 401 })
    }
    try {
        await assert.rejects(apiFetch('/api/notices'), { message: SESSION_EXPIRED_MESSAGE, status: 401 })
        assert.equal(values.get('token'), undefined)
        assert.equal(values.get('userName'), undefined)
        assert.equal(session.get('sessionExpiredNotice'), 'true')
        assert.ok(events.includes('boardspring:session-expired'))
    } finally {
        delete globalThis.window
        delete globalThis.sessionStorage
    }
})

test('logout revokes the refresh cookie on the server without needing an access token', async () => {
    const values = setup()
    values.set('role', 'USER')
    const calls = []
    globalThis.fetch = async (url, options = {}) => {
        calls.push({ url, ...options })
        return new Response(null, { status: 204 })
    }
    assert.equal(await logout(), true)
    assert.equal(calls.length, 1)
    assert.ok(calls[0].url.endsWith('/api/users/logout'))
    assert.equal(calls[0].method, 'POST')
    assert.equal(calls[0].credentials, 'include')
    assert.equal(calls[0].headers?.Authorization, undefined)
    assert.equal(values.size, 0)
})

test('logout still clears this browser when the server is unreachable', async () => {
    const values = setup()
    globalThis.fetch = async () => { throw new TypeError('offline') }
    assert.equal(await logout(), false)
    assert.equal(values.get('token'), undefined)
})

const tick = () => new Promise(resolve => setTimeout(resolve, 5))

test('logout during a refresh clears at once, revokes afterwards and does not sign back in', async () => {
    const values = setup()
    const calls = []
    let finishRefresh
    globalThis.fetch = async (url) => {
        calls.push(url.split('/').at(-1))
        if (url.endsWith('/refresh')) return new Promise(resolve => { finishRefresh = () => resolve(Response.json({ token: 'revived' })) })
        if (url.endsWith('/logout')) return new Response(null, { status: 204 })
        return new Response('', { status: 401 })
    }
    const request = apiFetch('/api/me/notes').catch(error => error)
    await tick()
    const loggingOut = logout()
    assert.equal(values.get('token'), undefined)
    finishRefresh()
    assert.equal(await loggingOut, true)
    assert.equal((await request).status, 401)
    assert.deepEqual(calls, ['notes', 'refresh', 'logout'])
    assert.equal(values.get('token'), undefined)
})

test('a refresh queued behind a failed logout does not sign the browser back in', async () => {
    const values = setup()
    const original = Object.getOwnPropertyDescriptor(globalThis, 'navigator')
    let release
    const held = new Promise(resolve => { release = resolve })
    Object.defineProperty(globalThis, 'navigator', { configurable: true, value: { locks: {
        request: async (_name, ...rest) => { await held; return rest.at(-1)() },
    } } })
    const calls = []
    globalThis.fetch = async (url) => {
        calls.push(url.split('/').at(-1))
        if (url.endsWith('/logout')) return new Response('', { status: 502 })
        if (url.endsWith('/refresh')) return Response.json({ token: 'revived' })
        return new Response('', { status: 401 })
    }
    try {
        const request = apiFetch('/api/me/notes').catch(error => error)
        await tick()
        const loggingOut = logout()
        release()
        assert.equal(await loggingOut, false)
        await request
        assert.equal(calls.includes('refresh'), false)
        assert.equal(values.get('token'), undefined)
    } finally {
        if (original) Object.defineProperty(globalThis, 'navigator', original)
        else delete globalThis.navigator
    }
})

test('repeated logout clicks share one request and a new login waits for it', async () => {
    setup()
    const calls = []
    let finishLogout
    globalThis.fetch = async (url) => {
        calls.push(url.split('/').at(-1))
        if (url.endsWith('/logout')) return new Promise(resolve => { finishLogout = () => resolve(new Response(null, { status: 204 })) })
        return Response.json({ token: 'new-login' })
    }
    const first = logout()
    const second = logout()
    const login = apiFetch('/api/users/login', { method: 'POST' })
    await tick()
    assert.deepEqual(calls, ['logout'])
    finishLogout()
    assert.deepEqual(await Promise.all([first, second]), [true, true])
    assert.equal((await login).token, 'new-login')
    assert.deepEqual(calls, ['logout', 'login'])
})

test('a temporary refresh failure keeps the login', async () => {
    for (const refresh of [() => { throw new TypeError('offline') }, () => new Response('', { status: 502 })]) {
        const values = setup()
        globalThis.fetch = async (url) => url.endsWith('/refresh') ? refresh() : new Response('', { status: 401 })
        await assert.rejects(apiFetch('/api/me/notes'), /서버에 연결하지 못했습니다/)
        assert.equal(values.get('token'), 'expired-token')
    }
})

test('a failed logout leaves a retry flag and a new login removes it', async () => {
    const values = setup()
    const session = new Map()
    globalThis.sessionStorage = { getItem: k => session.get(k) ?? null, setItem: (k, v) => session.set(k, v), removeItem: k => session.delete(k) }
    const seen = []
    globalThis.window = { dispatchEvent: e => seen.push([e.type, session.get('logoutIncomplete')]) }
    globalThis.fetch = async () => new Response('', { status: 502 })
    try {
        assert.equal(await logout(), false)
        assert.deepEqual(seen, [['boardspring:logout-finished', 'true']])
        saveSession({ token: 'new-token', id: 1, name: 'tester', email: 'tester@example.test', role: 'USER' })
        assert.equal(session.has('logoutIncomplete'), false)
        assert.equal(values.get('token'), 'new-token')
    } finally {
        stopTokenRefresh()
        delete globalThis.window
        delete globalThis.sessionStorage
    }
})

test('a logout in another tab sends this tab to the login page, a token renewal does not', () => {
    const values = setup()
    const events = []
    const handlers = {}
    globalThis.window = { dispatchEvent: e => events.push(e.type), addEventListener: (name, fn) => { handlers[name] = fn }, removeEventListener() {} }
    globalThis.document = { addEventListener() {}, removeEventListener() {} }
    const cleanup = initializeTokenRefresh()
    try {
        values.set('token', 'renewed')
        handlers.storage({ key: 'token', newValue: 'renewed' })
        assert.deepEqual(events, [])
        values.delete('token')
        handlers.storage({ key: 'token', newValue: null })
        assert.deepEqual(events, ['boardspring:session-expired'])
    } finally {
        cleanup()
        delete globalThis.window
        delete globalThis.document
    }
})

test('a password change stores the new token, renewing an expired one first', async () => {
    const values = setup()
    globalThis.fetch = async (url, options) => {
        if (url.endsWith('/refresh')) return Response.json({ token: 'renewed' })
        return options.headers.Authorization === 'Bearer renewed' ? Response.json({ token: 'after-change' }) : new Response('', { status: 401 })
    }
    await changePassword('old', 'new-password')
    assert.equal(values.get('token'), 'after-change')
})

test('a rejected password change keeps the login and shows the server message', async () => {
    const values = setup('valid')
    globalThis.fetch = async () => Response.json({ message: '지금 비밀번호가 올바르지 않습니다.' }, { status: 400 })
    await assert.rejects(changePassword('x', 'new-password'), { message: '지금 비밀번호가 올바르지 않습니다.', status: 400 })
    assert.equal(values.get('token'), 'valid')
})

test('logging out during a password change revokes afterwards and does not sign back in', async () => {
    const values = setup('valid')
    const calls = []
    let finish
    globalThis.fetch = async url => {
        calls.push(url.split('/').at(-1))
        if (url.endsWith('/password')) return new Promise(resolve => { finish = () => resolve(Response.json({ token: 'revived' })) })
        return new Response(null, { status: 204 })
    }
    const changing = changePassword('old', 'new-password')
    await new Promise(resolve => setTimeout(resolve, 10))
    const leaving = logout()
    await new Promise(resolve => setTimeout(resolve, 10))
    assert.deepEqual(calls, ['password'])
    finish()
    await Promise.all([changing, leaving])
    assert.deepEqual(calls, ['password', 'logout'])
    assert.equal(values.has('token'), false)
})

const unreached = () => new Response('An error occurred with this application.\n\nDNS_HOSTNAME_NOT_FOUND', {
    status: 502, headers: { 'x-vercel-error': 'DNS_HOSTNAME_NOT_FOUND' },
})

test('retries when the request never reached our server, including writes', async () => {
    setup('current-token')
    const methods = []
    globalThis.fetch = async (_url, options) => {
        methods.push(options.method)
        return methods.length < 3 ? unreached() : Response.json({ ok: true })
    }
    assert.deepEqual(await apiFetch('/api/posts', { method: 'POST', body: '{}' }), { ok: true })
    assert.deepEqual(methods, ['POST', 'POST', 'POST'])
})

test('gives up with a readable message, and never resends an ambiguous failure', async () => {
    setup('current-token')
    const message = '서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.'
    let calls = 0
    globalThis.fetch = async () => { calls++; return unreached() }
    await assert.rejects(apiFetch('/api/posts'), { message, status: 502 })
    assert.equal(calls, 4)
    calls = 0
    globalThis.fetch = async () => { calls++; return new Response('<html>Bad Gateway</html>', { status: 502 }) }
    await assert.rejects(apiFetch('/api/posts', { method: 'POST' }), { message, status: 502 })
    assert.equal(calls, 1)
})

test('shows a readable reason instead of raw JSON or a browser error', async () => {
    const values = setup()
    values.clear()
    const reply = (status, body) => { globalThis.fetch = async () => new Response(body, { status }) }
    const raw = status => JSON.stringify({ timestamp: 'x', status, error: 'x', path: '/x' })
    const messageOf = () => apiFetch('/api/x').then(() => assert.fail('must fail'), error => error.message)

    reply(403, raw(403))
    assert.match(await messageOf(), /^로그인이 필요합니다/)
    values.set('token', 'x')
    assert.match(await messageOf(), /권한이 없습니다/)
    values.clear()
    for (const [status, body] of [[400, raw(400)], [404, '{}'], [413, '<html>Too Large</html>'], [429, ''], [500, raw(500)], [502, raw(502)], [400, 'null']]) {
        reply(status, body)
        const message = await messageOf()
        assert.match(message, /[가-힣]/)
        assert.doesNotMatch(message, /[{<]/)
    }
    reply(429, JSON.stringify({ message: '3초 후 다시 시도하세요.' }))
    assert.equal(await messageOf(), '3초 후 다시 시도하세요.')

    globalThis.fetch = async () => { throw new TypeError('Failed to fetch') }
    await assert.rejects(apiFetch('/api/x'), { message: /^서버에 연결하지 못했습니다/, status: 0 })
    const aborted = new DOMException('stop', 'AbortError')
    globalThis.fetch = async () => { throw aborted }
    await assert.rejects(apiFetch('/api/x'), error => error === aborted)
})
