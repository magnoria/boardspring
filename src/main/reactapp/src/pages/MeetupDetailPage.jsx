import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { meetupError, uploadPhotos } from '../api/meetups'
import LinkifiedText from '../components/LinkifiedText'
import MeetupPhoto from '../components/MeetupPhoto'
import { formatDate, formatTime } from '../utils/meetup'
import '../meetups.css'

export default function MeetupDetailPage() {
    const { id } = useParams()
    return <MeetupDetail key={id} id={id} />
}

function MeetupDetail({ id }) {
    const navigate = useNavigate()
    const location = useLocation()
    const [meetup, setMeetup] = useState(null)
    const [loadError, setLoadError] = useState('')
    const [error, setError] = useState(() => (location.state?.photoErrors ?? []).join(' '))
    const [busy, setBusy] = useState('')
    const [review, setReview] = useState('')
    const loaded = useRef(false)
    const myId = Number(localStorage.getItem('userId'))

    useEffect(() => {
        let current = true
        apiFetch(`/api/meetups/${id}`).then(data => {
            if (!current) return
            setMeetup(data)
            setLoadError('')
            // 다시 읽을 때 쓰던 후기를 덮어쓰지 않는다
            if (!loaded.current) setReview(data.reviews.find(r => r.userId === Number(localStorage.getItem('userId')))?.content ?? '')
            loaded.current = true
        }).catch(e => { if (current) setLoadError(meetupError(e)) })
        return () => { current = false }
    }, [id, location.key])

    // 사진 실패 안내는 한 번만 (새로고침이나 뒤로 가기로 다시 나오지 않게)
    const hasPhotoErrors = Boolean(location.state?.photoErrors)
    useEffect(() => {
        if (hasPhotoErrors) navigate(`/meetups/${id}`, { replace: true, state: null })
    }, [hasPhotoErrors, id, navigate])

    // 바꾸는 요청은 모두 바뀐 뒤의 일정을 돌려준다
    const run = async (label, action) => {
        if (busy) return
        setBusy(label)
        setError('')
        try {
            const next = await action()
            if (next) setMeetup(next)
        } catch (e) {
            setError(meetupError(e))
        } finally {
            setBusy('')
        }
    }
    const send = (path, method, body) => apiFetch(`/api/meetups/${id}${path}`, { method, ...(body && { body: JSON.stringify(body) }) })

    const attend = going => run('저장 중...', () => send('/attendance', 'PUT', { going }))
    const addPhotos = e => {
        const files = [...e.target.files]
        e.target.value = ''
        if (!files.length) return
        run('사진 올리는 중...', async () => {
            const { detail, errors } = await uploadPhotos(id, files, (now, all) => setBusy(`사진 올리는 중 ${now}/${all}`))
            if (errors.length) setError(errors.join(' '))
            return detail
        })
    }
    const removePhoto = photoId => {
        if (confirm('이 사진을 지울까요?')) run('지우는 중...', () => send(`/photos/${photoId}`, 'DELETE'))
    }
    const saveReview = e => {
        e.preventDefault()
        run('저장 중...', () => send('/review', 'PUT', { content: review }))
    }
    const removeReview = userId => {
        if (!confirm('이 후기를 지울까요?')) return
        run('지우는 중...', async () => {
            const next = await send(`/reviews/${userId}`, 'DELETE')
            if (userId === myId) setReview('')
            return next
        })
    }
    const removeMeetup = () => {
        if (!confirm('일정을 삭제할까요? 사진과 후기도 모두 지워지고 되돌릴 수 없습니다.')) return
        run('삭제 중...', async () => {
            await send('', 'DELETE')
            navigate(meetup.past ? '/meetups?view=past' : '/meetups', { replace: true })
        })
    }

    if (loadError) return <div className="meetups"><p className="error" role="alert">{loadError}</p><Link to="/meetups" className="action-button secondary-button">목록</Link></div>
    if (!meetup) return <p>불러오는 중...</p>

    const going = meetup.attendees.filter(a => a.going)
    const notGoing = meetup.attendees.filter(a => !a.going)
    const hasReview = meetup.reviews.some(r => r.userId === myId)

    return (
        <div className="meetups meetup-detail">
            <article className="post-item">
                <span className={'meetup-badge' + (meetup.past ? ' past' : '')}>{meetup.past ? '지난 기록' : '다가오는 일정'}</span>
                <h1>{meetup.title}</h1>
                <dl>
                    <dt>날짜</dt><dd>{formatDate(meetup.startsAt)}</dd>
                    <dt>시간</dt><dd>{formatTime(meetup.startsAt)}</dd>
                    <dt>장소</dt><dd>{meetup.place}</dd>
                    <dt>만든 사람</dt><dd>{meetup.creatorName}</dd>
                </dl>
                {meetup.description && <p className="post-content"><LinkifiedText text={meetup.description} /></p>}

                <h2>참석 {going.length}명</h2>
                <p>{going.map(a => a.name).join(', ')}</p>
                {notGoing.length > 0 && <p className="muted">불참: {notGoing.map(a => a.name).join(', ')}</p>}
                {meetup.canAttend && (
                    <div className="button-group" role="group" aria-label="참석 여부">
                        <button type="button" className="action-button secondary-button meetup-answer" aria-pressed={meetup.myGoing === true} disabled={Boolean(busy)} onClick={() => attend(true)}>🙋 참석</button>
                        <button type="button" className="action-button secondary-button meetup-answer" aria-pressed={meetup.myGoing === false} disabled={Boolean(busy)} onClick={() => attend(false)}>🙅 불참</button>
                    </div>
                )}
            </article>

            {error && <p className="error" role="alert">{error}</p>}
            {busy && <p role="status">{busy}</p>}

            <section className="post-item">
                <h2>사진 {meetup.photos.length}장</h2>
                {meetup.photos.length > 0 && (
                    <ul className="meetup-photos">
                        {meetup.photos.map(photo => (
                            <li key={photo.id}>
                                <MeetupPhoto meetupId={meetup.id} photoId={photo.id} alt={`${photo.uploaderName} 님이 올린 사진`} />
                                <small>{photo.uploaderName}
                                    {photo.canDelete && <button type="button" disabled={Boolean(busy)} onClick={() => removePhoto(photo.id)}>지우기</button>}
                                </small>
                            </li>
                        ))}
                    </ul>
                )}
                {meetup.canAddPhoto
                    ? <label className="meetup-upload">사진 더하기<input type="file" accept="image/*" multiple disabled={Boolean(busy)} onChange={addPhotos} /></label>
                    : <p className="muted">참석한 회원은 모임이 시작된 뒤 사진을 올릴 수 있습니다.</p>}
            </section>

            <section className="post-item">
                <h2>한 줄 후기</h2>
                <ul className="meetup-reviews">
                    {meetup.reviews.map(r => (
                        <li key={r.userId}><strong>{r.name}</strong> <span>{r.content}</span>
                            {r.canDelete && <button type="button" disabled={Boolean(busy)} onClick={() => removeReview(r.userId)}>지우기</button>}
                        </li>
                    ))}
                </ul>
                {meetup.canReview ? (
                    <form className="meetup-review-form" onSubmit={saveReview}>
                        <input aria-label="내 후기" required maxLength="300" value={review} onChange={e => setReview(e.target.value)} placeholder="그날 어땠나요?" />
                        <button type="submit" className="write-button" disabled={Boolean(busy)}>{hasReview ? '후기 수정' : '후기 남기기'}</button>
                    </form>
                ) : <p className="muted">참석한 회원은 모임이 시작된 뒤 후기를 남길 수 있습니다.</p>}
            </section>

            <div className="button-group">
                <Link to={meetup.past ? '/meetups?view=past' : '/meetups'} className="action-button secondary-button">목록</Link>
                {meetup.canEdit && <Link to={`/meetups/${meetup.id}/edit`} className="action-button secondary-button">수정</Link>}
                {meetup.canDelete && <button type="button" className="write-button" disabled={Boolean(busy)} onClick={removeMeetup}>삭제</button>}
            </div>
        </div>
    )
}
