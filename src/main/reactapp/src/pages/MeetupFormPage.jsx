import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { meetupError, uploadPhotos } from '../api/meetups'
import TimePicker from '../components/TimePicker'
import { isDate, todayInKorea } from '../utils/meetup'
import '../meetups.css'

const EMPTY = { title: '', date: '', time: '18:00', place: '', description: '' }

export default function MeetupFormPage() {
    const { id } = useParams()
    const wanted = useSearchParams()[0].get('date')   // 달력에서 고른 날
    const date = isDate(wanted) && wanted >= todayInKorea() ? wanted : ''
    const [loaded, setLoaded] = useState(null)
    const [error, setError] = useState('')

    useEffect(() => {
        if (!id) return
        let current = true
        apiFetch(`/api/meetups/${id}`).then(data => {
            if (!current) return
            if (!data.canEdit) return setError(data.past ? '날짜가 지나 기록이 된 일정은 바꿀 수 없습니다.' : '일정을 만든 사람만 수정할 수 있습니다.')
            setLoaded({
                title: data.title, place: data.place, description: data.description ?? '',
                date: data.startsAt.slice(0, 10), time: data.startsAt.slice(11, 16),
            })
        }).catch(e => { if (current) setError(meetupError(e)) })
        return () => { current = false }
    }, [id])

    if (error) return <p className="error" role="alert">{error}</p>
    if (id && !loaded) return <p>불러오는 중...</p>
    return <MeetupForm key={id ?? 'new'} id={id} initial={loaded ?? { ...EMPTY, date }} />
}

function MeetupForm({ id, initial }) {
    const navigate = useNavigate()
    const [form, setForm] = useState(initial)
    const [files, setFiles] = useState([])
    const [busy, setBusy] = useState('')
    const [error, setError] = useState('')
    const max = `${Number(todayInKorea().slice(0, 4)) + 5}${todayInKorea().slice(4)}`   // 서버의 5년 제한과 같게
    const shown = useRef(false)
    useEffect(() => {
        shown.current = true
        return () => { shown.current = false }
    }, [])
    const change = e => setForm({ ...form, [e.target.name]: e.target.value })

    const submit = async e => {
        e.preventDefault()
        if (busy) return
        setBusy('저장 중...')
        setError('')
        try {
            const saved = await apiFetch(id ? `/api/meetups/${id}` : '/api/meetups', {
                method: id ? 'PUT' : 'POST',
                body: JSON.stringify({
                    title: form.title, place: form.place, description: form.description,
                    startsAt: `${form.date}T${form.time}`,
                }),
            })
            const { errors } = await uploadPhotos(saved.id, files, (now, all) => setBusy(`사진 올리는 중 ${now}/${all}`))
            // 일정은 이미 저장됐으므로 사진이 실패해도 상세 화면으로 가서 알려 준다 (다시 누르면 일정이 두 개가 됨)
            // 올리는 동안 다른 화면으로 갔으면 끌고 오지 않는다 (사진은 끝까지 올라감)
            if (shown.current) navigate(`/meetups/${saved.id}`, { replace: true, state: { photoErrors: errors } })
        } catch (e) {
            setError(meetupError(e))
            setBusy('')
        }
    }

    return (
        <div className="meetups">
            <h2>{id ? '일정 수정' : '일정 만들기'}</h2>
            <form className="form meetup-form" onSubmit={submit}>
                <label>제목<input name="title" required maxLength="100" value={form.title} onChange={change} placeholder="예: 송년 저녁 모임" /></label>
                <div className="meetup-when">
                    <label>날짜<input name="date" type="date" required min={todayInKorea()} max={max} value={form.date} onChange={change} /></label>
                    <TimePicker value={form.time} onChange={time => setForm(now => ({ ...now, time }))} />
                </div>
                <label>장소<input name="place" required maxLength="200" value={form.place} onChange={change} placeholder="예: 서울역 1번 출구" /></label>
                <label>설명 (선택)<textarea name="description" maxLength="2000" rows="4" value={form.description} onChange={change} /></label>
                {!id && (
                    <label>사진 (선택)
                        <input type="file" accept="image/*" multiple onChange={e => setFiles([...e.target.files])} />
                        <small>{files.length ? `${files.length}장 선택함` : '일정마다 30장까지. 사진에 담긴 위치 정보는 지우고 올립니다.'}</small>
                    </label>
                )}
                {error && <p className="error" role="alert">{error}</p>}
                <div className="button-group">
                    <button type="submit" className="write-button" disabled={Boolean(busy)}>{busy || '저장'}</button>
                    <Link to={id ? `/meetups/${id}` : '/meetups'} className="action-button secondary-button">취소</Link>
                </div>
            </form>
        </div>
    )
}
