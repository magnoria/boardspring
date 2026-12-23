import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { meetupError } from '../api/meetups'
import { calendarDays, formatDate, formatMonth, formatTime, groupByDay, shiftMonth, todayInKorea } from '../utils/meetup'

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']
const SHOWN = 2   // 한 칸에 제목으로 보여 줄 개수. 나머지는 "+1"

// 한 달 달력. 날짜를 누르면 아래에 그날 일정이 나온다
export default function MeetupCalendar({ month, day, onChange }) {
    const { key: visit } = useLocation()   // 보고 있는 화면의 알림을 누르면 새로 읽는다
    const today = todayInKorea()
    const [result, setResult] = useState({ month: null, items: [], error: '' })
    const loading = result.month !== month

    useEffect(() => {
        let current = true
        apiFetch(`/api/meetups/calendar?month=${month}`)
            .then(items => { if (current) setResult({ month, items, error: '' }) })
            .catch(error => { if (current) setResult({ month, items: [], error: meetupError(error) }) })
        return () => { current = false }
    }, [month, visit])

    const byDay = groupByDay(loading ? [] : result.items)
    const selected = day ?? (today.startsWith(month) ? today : null)
    const move = step => onChange({ month: shiftMonth(month, step), day: '' })

    return (
        <>
            <div className="calendar-head">
                <button type="button" aria-label="이전 달" onClick={() => move(-1)} disabled={month <= '2000-01'}>‹</button>
                <h3 aria-live="polite">{formatMonth(month)}</h3>
                <button type="button" aria-label="다음 달" onClick={() => move(1)} disabled={month >= '2099-12'}>›</button>
                <button type="button" className="calendar-today" onClick={() => onChange({ month: '', day: '' })}>오늘</button>
            </div>
            {result.error && !loading && <p className="error" role="alert">{result.error}</p>}
            <div className="calendar" aria-busy={loading}>
                {WEEKDAYS.map(name => <span key={name} className="calendar-weekday" aria-hidden="true">{name}</span>)}
                {calendarDays(month).map((date, i) => {
                    if (!date) return <span key={`blank-${i}`} className="calendar-blank" />
                    const items = byDay.get(date) ?? []
                    return (
                        <button key={date} type="button" onClick={() => onChange({ month, day: date })}
                                className={'calendar-day' + (date === today ? ' today' : '') + (date < today ? ' past' : '')}
                                aria-pressed={date === selected} aria-current={date === today ? 'date' : undefined}
                                aria-label={`${formatDate(date)}${items.length ? `, 일정 ${items.length}개` : ''}`}>
                            <b>{Number(date.slice(8))}</b>
                            {items.slice(0, SHOWN).map(item => <span key={item.id} className={'calendar-item' + (item.myGoing ? ' going' : '')}>{item.title}</span>)}
                            {items.length > SHOWN && <small>+{items.length - SHOWN}</small>}
                        </button>
                    )
                })}
            </div>
            {selected && !loading && !result.error && <DayDetail date={selected} items={byDay.get(selected) ?? []} canCreate={selected >= today} />}
        </>
    )
}

function DayDetail({ date, items, canCreate }) {
    return (
        <section className="calendar-detail" aria-label="고른 날의 일정">
            <div className="meetups-head">
                <h3>{formatDate(date)}</h3>
                {canCreate && <Link to={`/meetups/new?date=${date}`} className="action-button secondary-button">+ 이 날 일정 만들기</Link>}
            </div>
            {items.length ? (
                <ul>
                    {items.map(item => (
                        <li key={item.id}>
                            <Link to={`/meetups/${item.id}`}>
                                <time>{formatTime(item.startsAt)}</time>
                                <span><strong>{item.title}</strong><small>📍 {item.place}</small></span>
                                {item.myGoing != null && <em>{item.myGoing ? '참석' : '불참'}</em>}
                            </Link>
                        </li>
                    ))}
                </ul>
            ) : <p className="muted">{canCreate ? '아직 일정이 없습니다.' : '이 날의 기록이 없습니다.'}</p>}
        </section>
    )
}
