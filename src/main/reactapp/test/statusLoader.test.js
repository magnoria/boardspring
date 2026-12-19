import test from 'node:test'
import assert from 'node:assert/strict'
import { createStatusLoader } from '../src/pages/statusLoader.js'

const data = { api: {}, db: {}, disk: {}, backup: {}, services: [] }

for (const status of [401, 403]) {
    test(`clear cached data on ${status}`, async () => {
        const state = { data }
        const loader = createStatusLoader(() => Promise.reject({ status }), r => Object.assign(state, r))
        await loader.load()
        assert.equal(state.data, null)
        assert.equal(state.denied, true)
    })
}

test('skip concurrent calls and ignore a cancelled response after restart', async () => {
    const results = []
    const pending = []
    const loader = createStatusLoader(() => new Promise(resolve => pending.push(resolve)), r => results.push(r))
    const old = loader.load()
    await loader.load()
    assert.equal(pending.length, 1)
    loader.cancel()
    const next = loader.load()
    pending[1](data)
    await next
    pending[0]({ ...data, overall: 'DOWN' })
    await old
    assert.deepEqual(results.map(r => r.data), [data])
})

test('timeout preserves last reading and allows recovery', async () => {
    const results = []
    const loader = createStatusLoader((url, { signal }) => results.length ? data :
        new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(signal.reason))),
        r => results.push(r), 5)
    await loader.load()
    assert.match(results[0].error, /초과/)
    assert.equal('data' in results[0], false)
    await loader.load()
    assert.equal(results[1].data, data)
})

test('reject HTML instead of rendering it as status data', async () => {
    const results = []
    await createStatusLoader(() => '<html>', r => results.push(r)).load()
    assert.ok(results[0].error)
})
