import test from 'node:test'
import assert from 'node:assert/strict'
import { calendarDays, groupByDay, isDate, shiftMonth, fitWithin, formatDate, formatMonth, formatTime, groupByMonth, joinTime, splitTime, todayInKorea } from '../src/utils/meetup.js'

test('formats date and time as written, whatever the browser time zone is', () => {
    assert.equal(formatDate('2026-12-30T18:30:00'), '2026년 12월 30일 (수)')
    assert.equal(formatTime('2026-12-30T18:30:00'), '오후 6:30')
    assert.equal(formatTime('2026-12-30T00:05'), '오전 12:05')
    assert.equal(formatTime('2026-12-30T12:00'), '오후 12:00')
    assert.equal(formatMonth('2027-01'), '2027년 1월')
})

test('groups by month in the given order', () => {
    const items = ['2027-01-02T10:00', '2026-12-31T10:00', '2026-12-01T10:00'].map(startsAt => ({ startsAt }))
    assert.deepEqual(groupByMonth(items).map(g => [g.month, g.items.length]), [['2027-01', 1], ['2026-12', 2]])
    assert.deepEqual(groupByMonth([]), [])
})

test('uses the Korean date for today', () => {
    assert.equal(todayInKorea(new Date('2026-12-23T14:59:00Z')), '2026-12-23')
    assert.equal(todayInKorea(new Date('2026-12-23T15:00:00Z')), '2026-12-24')
})

test('shrinks only photos larger than the limit', () => {
    assert.deepEqual(fitWithin(4000, 3000, 1920), { width: 1920, height: 1440 })
    assert.deepEqual(fitWithin(800, 600, 1920), { width: 800, height: 600 })
    assert.deepEqual(fitWithin(10000, 1, 1920), { width: 1920, height: 1 })
})

test('splits and joins every minute of the day without changing it', () => {
    assert.deepEqual(splitTime('00:05'), { half: 'am', hour: 12, minute: 5 })
    assert.deepEqual(splitTime('12:00'), { half: 'pm', hour: 12, minute: 0 })
    for (let m = 0; m < 1440; m++) {
        const time = `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
        assert.equal(joinTime(splitTime(time)), time)
    }
})

test('lays out a month from Sunday and rejects days that do not exist', () => {
    const december = calendarDays('2026-12')
    assert.deepEqual(december.slice(0, 3), [null, null, '2026-12-01'])
    assert.equal(december.length, 33)
    assert.equal(calendarDays('2028-02').at(-1), '2028-02-29')
    assert.deepEqual([shiftMonth('2026-12', 1), shiftMonth('2026-01', -1)], ['2027-01', '2025-12'])
    assert.deepEqual(['2026-02-28', '2026-02-29', '2026-13-01', 'x', null].map(isDate), [true, false, false, false, false])
    assert.deepEqual([...groupByDay([{ startsAt: '2026-12-01T10:00' }, { startsAt: '2026-12-01T12:00' }]).keys()], ['2026-12-01'])
})
