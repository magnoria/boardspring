import { useEffect, useState } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { meetupError } from '../api/meetups'
import MeetupCalendar from '../components/MeetupCalendar'
import MeetupPhoto from '../components/MeetupPhoto'
import { formatDate, formatMonth, formatTime, groupByMonth, isDate, todayInKorea } from '../utils/meetup'
import '../meetups.css'

export default function MeetupsPage() {
    // 주소에 담아 두면 새로고침하거나 뒤로 와도 보던 목록이 그대로
    const [params, setParams] = useSearchParams()
    const view = ['past', 'calendar'].includes(params.get('view')) ? params.get('view') : ''
    const month = /^20\d{2}-(0[1-9]|1[0-2])$/.test(params.get('month') ?? '') ? params.get('month') : ''
    const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)
    const day = isDate(params.get('day')) ? params.get('day') : null

    const show = next => {
        const merged = { view, month, page: 0, ...next }
        setParams(Object.fromEntries(Object.entries(merged).filter(([, value]) => value)))
    }

    const listMonth = view === 'calendar' ? '' : month   // 달력에서 넘겨 보던 달로 목록이 좁혀지지 않게

    return (
        <div className="meetups">
            <div className="meetups-head">
                <h2>일정과 기록</h2>
                <Link to="/meetups/new" className="write-button">+ 일정 만들기</Link>
            </div>
            <div className="meetups-filter">
                <div className="meetups-tabs" role="group" aria-label="목록 고르기">
                    <button type="button" aria-pressed={!view} onClick={() => show({ view: '', month: listMonth })}>다가오는 일정</button>
                    <button type="button" aria-pressed={view === 'past'} onClick={() => show({ view: 'past', month: listMonth })}>지난 기록</button>
                    <button type="button" aria-pressed={view === 'calendar'} onClick={() => show({ view: 'calendar' })}>달력</button>
                </div>
                {view !== 'calendar' && <MonthPicker month={month} onChange={next => show({ month: next })} />}
            </div>

            {view === 'calendar'
                ? <MeetupCalendar month={month || todayInKorea().slice(0, 7)} day={day} onChange={show} />
                : <MeetupPages past={view === 'past'} month={month} page={page} onPage={next => show({ page: next })} />}
        </div>
    )
}

function MeetupPages({ past, month, page, onPage }) {
    const { key: visit } = useLocation()   // 보고 있는 화면의 알림을 누르면 새로 읽는다
    const query = new URLSearchParams({ past, page, ...(month && { month }) }).toString()
    const [result, setResult] = useState({ query: null, data: null, error: '' })

    useEffect(() => {
        let current = true
        apiFetch(`/api/meetups?${query}`)
            .then(data => { if (current) setResult({ query, data, error: '' }) })
            .catch(error => { if (current) setResult({ query, data: null, error: meetupError(error) }) })
        return () => { current = false }
    }, [query, visit])

    if (result.query !== query) return <p>불러오는 중...</p>
    if (result.error) return <p className="error" role="alert">{result.error}</p>
    return <MeetupList data={result.data} past={past} month={month} onPage={onPage} />
}

// <input type="month"> 는 Firefox·Safari 에 고르는 창이 없어서 연·월을 따로 고르게 한다
function MonthPicker({ month, onChange }) {
    const today = todayInKorea()
    const [year, number] = month ? month.split('-') : ['', '']
    const thisYear = Number(today.slice(0, 4))
    const years = []
    for (let y = Math.min(2026, Number(year) || 2026); y <= Math.max(thisYear + 5, Number(year)); y++) years.push(String(y).padStart(4, '0'))
    return (
        <>
            <select aria-label="연도" value={year} onChange={e => onChange(e.target.value && `${e.target.value}-${number || today.slice(5, 7)}`)}>
                <option value="">모든 달</option>
                {years.map(y => <option key={y} value={y}>{y}년</option>)}
            </select>
            {year && (
                <select aria-label="월" value={number} onChange={e => onChange(`${year}-${e.target.value}`)}>
                    {Array.from({ length: 12 }, (_, i) => String(i + 1).padStart(2, '0')).map(m => <option key={m} value={m}>{Number(m)}월</option>)}
                </select>
            )}
        </>
    )
}

function MeetupList({ data, past, month, onPage }) {
    return (
        <>
            {!data.items.length && (
                <p className="empty">
                    {month ? `${formatMonth(month)}에는 ` : ''}{past ? '지난 기록이 없습니다.' : '다가오는 일정이 없습니다.'}
                </p>
            )}
            {groupByMonth(data.items).map(group => (
                <section key={group.month}>
                    <h3>{formatMonth(group.month)}</h3>
                    <ul className="meetup-cards">
                        {group.items.map(item => (
                            <li key={item.id}>
                                <Link to={`/meetups/${item.id}`} className="meetup-card">
                                    {item.coverPhotoId != null && (
                                        <span className="meetup-cover"><MeetupPhoto meetupId={item.id} photoId={item.coverPhotoId} alt="" /></span>
                                    )}
                                    <span className="meetup-card-body">
                                        <strong>{item.title}</strong>
                                        <span>🗓️ {formatDate(item.startsAt)} {formatTime(item.startsAt)}</span>
                                        <span>📍 {item.place}</span>
                                        <small>
                                            {item.creatorName} · 참석 {item.goingCount}명{item.photoCount > 0 && ` · 사진 ${item.photoCount}장`}
                                            {item.myGoing != null && <em>{item.myGoing ? '참석' : '불참'}</em>}
                                        </small>
                                    </span>
                                </Link>
                            </li>
                        ))}
                    </ul>
                </section>
            ))}
            {(data.totalPages > 1 || data.page > 0) && (
                <div className="meetups-pages">
                    <button type="button" className="action-button secondary-button" disabled={data.page === 0} onClick={() => onPage(data.page - 1)}>이전</button>
                    <span>{data.page + 1} / {Math.max(data.totalPages, 1)}</span>
                    <button type="button" className="action-button secondary-button" disabled={data.page + 1 >= data.totalPages} onClick={() => onPage(data.page + 1)}>다음</button>
                </div>
            )}
        </>
    )
}
