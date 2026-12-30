import assert from 'node:assert/strict'
import test from 'node:test'
import { describeNotification, timeAgo } from '../src/utils/notification.js'

test('describes every kind and falls back for an unknown one', () => {
    for (const type of ['POST_COMMENT', 'SHARED_NOTE_COMMENT', 'MEETUP_CREATED', 'SIGNUP_REQUEST']) {
        assert.match(describeNotification({ type, actorName: '민지' }).text, /^민지님이 /)
    }
    assert.equal(describeNotification({ type: 'MEETUP_CANCELED' }).text, '일정이 취소되었습니다.')
    assert.match(describeNotification({ type: 'SHARED_NOTE_TAKEN_DOWN' }).text, /내렸습니다/)
    assert.match(describeNotification({ type: 'SHARED_NOTE_ALLOWED' }).text, /다시 공유/)
    assert.equal(describeNotification({ type: 'ADMIN_MESSAGE' }).icon, '📣')
    assert.equal(describeNotification({ type: 'LATER' }).text, '새 알림이 있습니다.')
})

test('shows how long ago, then the Korean date', () => {
    const now = Date.parse('2026-12-23T12:00:00Z')
    const ago = minutes => timeAgo(new Date(now - minutes * 60000).toISOString(), now)
    assert.deepEqual([-1, 0, 1, 59, 60, 1439, 1440, 10079].map(ago),
        ['방금', '방금', '1분 전', '59분 전', '1시간 전', '23시간 전', '1일 전', '6일 전'])
    assert.equal(timeAgo('2026-12-01T16:00:00Z', now), '12월 2일')
})
