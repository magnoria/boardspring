import test from 'node:test'
import assert from 'node:assert/strict'
import { apiFetch, apiFetchResponse, scheduleTokenRefresh, stopTokenRefresh } from '../src/api/auth.js'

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
