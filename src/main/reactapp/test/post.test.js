import assert from 'node:assert/strict'
import test, { beforeEach } from 'node:test'
import { firstViewToday, groupReplies, shortDate } from '../src/utils/post.js'
import { clearPostDraft, postDraftKey, readPostDraft, writePostDraft } from '../src/utils/postDraft.js'

let values
beforeEach(() => {
    values = new Map()
    globalThis.localStorage = {
        getItem: key => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, value),
        removeItem: key => values.delete(key),
    }
})

test('shows the time today and the date before that', () => {
    assert.equal(shortDate('2026-12-23T09:05:11.12', '2026-12-23'), '09:05')
    assert.equal(shortDate('2026-12-22T09:05:11', '2026-12-23'), '2026.12.22')
    assert.equal(shortDate(null, '2026-12-23'), '-')
})

test('counts a post once a day in this browser', () => {
    assert.deepEqual(['1', '2', 1, '1'].map(id => firstViewToday(id, '2026-12-23')), [true, true, false, false])
    assert.equal(firstViewToday('1', '2026-12-24'), true)
    values.set('boardspring:viewed-posts', '{broken')
    assert.equal(firstViewToday('1', '2026-12-24'), false)
})

test('puts replies under their comment in order', () => {
    const threads = groupReplies([{ id: 1 }, { id: 2, parentId: null }, { id: 3, parentId: 1 }, { id: 4, parentId: 2 }, { id: 5, parentId: 1 }])
    assert.deepEqual(threads.map(t => [t.id, t.replies.map(r => r.id)]), [[1, [3, 5]], [2, [4]]])
})

test('keeps drafts apart by member and post, and reports a full storage', () => {
    const key = postDraftKey('7')
    assert.equal(writePostDraft(key, { title: '제목', content: '내용' }), true)
    assert.equal(readPostDraft(key).content, '내용')
    assert.equal(readPostDraft(postDraftKey('8')), null)
    assert.equal(readPostDraft(postDraftKey('7', '15')), null)
    clearPostDraft(key)
    assert.equal(readPostDraft(key), null)
    values.set(key, '{"title":1}')
    assert.equal(readPostDraft(key), null)
    assert.equal(writePostDraft(postDraftKey(null), {}), false)
    globalThis.localStorage.setItem = () => { throw new Error('full') }
    assert.equal(writePostDraft(key, {}), false)
})
