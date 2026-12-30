import { useCallback, useEffect, useState } from 'react'
import { apiFetch } from '../api/auth'
import { isAdmin } from '../utils/notice'
import { timeAgo } from '../utils/notification'
import '../adminNotify.css'

const EMPTY = { title: '', body: '' }

// 관리자 알림 보내기 (/admin/notify): 알림 종과, 알림을 켠 기기에 함께 뜬다
export default function AdminNotifyPage() {
    const [form, setForm] = useState(EMPTY)
    const [all, setAll] = useState(true)
    const [chosen, setChosen] = useState(() => new Set())
    const [members, setMembers] = useState(null)
    const [history, setHistory] = useState([])
    const [sending, setSending] = useState(false)
    const [error, setError] = useState('')
    const [done, setDone] = useState('')
    const allowed = isAdmin()

    const load = useCallback(async () => {
        try {
            const [people, sent] = await Promise.all([
                apiFetch('/api/admin/announcements/recipients'), apiFetch('/api/admin/announcements')])
            setMembers(people)
            setHistory(sent)
        } catch (failure) {
            setError(failure.message)
        }
    }, [])

    useEffect(() => { if (allowed) load() }, [allowed, load])

    if (!allowed) return <p className="error">관리자만 알림을 보낼 수 있습니다.</p>

    const targets = (members ?? []).filter(member => all || chosen.has(member.id))
    const change = ({ target }) => setForm(now => ({ ...now, [target.name]: target.value }))
    const toggle = id => setChosen(now => {
        const next = new Set(now)
        if (!next.delete(id)) next.add(id)
        return next
    })

    const submit = async event => {
        event.preventDefault()
        if (sending) return
        setDone('')
        setError('')
        if (targets.length === 0) return setError('받을 회원을 고르세요.')
        if (!confirm(`${all ? '전체 회원' : '고른 회원'} ${targets.length}명에게 보낼까요? 보낸 뒤에는 되돌릴 수 없습니다.`)) return
        setSending(true)
        try {
            const sent = await apiFetch('/api/admin/announcements', { method: 'POST',
                body: JSON.stringify({ ...form, all, userIds: all ? null : targets.map(member => member.id) }) })
            setDone(`${sent.recipientCount}명에게 보냈습니다.`)
            setForm(EMPTY)
            setChosen(new Set())
            window.dispatchEvent(new Event('boardspring:notifications-changed'))
            load()
        } catch (failure) {
            // 답을 받지 못했거나 중간에서 끊겼으면(502·504) 이미 보냈을 수도 있다
            const unsure = !failure.status || failure.status >= 500
            setError(!unsure ? failure.message : `${failure.message} 이미 보내졌을 수 있으니 아래 "보낸 알림"을 먼저 확인하세요.`)
            if (unsure) load()
        } finally {
            setSending(false)
        }
    }

    return (
        <div className="notify-page">
            <h2>알림 보내기</h2>
            <p className="muted">회원의 알림 종에 남고, 알림을 켠 기기에는 바로 뜹니다. 체험 계정에는 보내지 않습니다.</p>

            <form className="form" onSubmit={submit}>
                <label>제목 ({form.title.length}/40)
                    <input name="title" required maxLength={40} value={form.title} onChange={change} />
                </label>
                <label>내용 ({form.body.length}/150)
                    <textarea name="body" required maxLength={150} rows={3} value={form.body} onChange={change} />
                </label>

                <fieldset className="notify-targets">
                    <legend>받을 회원</legend>
                    <label><input type="radio" name="target" checked={all} onChange={() => setAll(true)} /> 전체{members && ` (${members.length}명)`}</label>
                    <label><input type="radio" name="target" checked={!all} onChange={() => setAll(false)} /> 직접 고르기{!all && ` (${chosen.size}명)`}</label>
                    {!all && (
                        <ul>
                            {members?.map(member => (
                                <li key={member.id}>
                                    <label>
                                        <input type="checkbox" checked={chosen.has(member.id)} onChange={() => toggle(member.id)} />
                                        <span>{member.name} <small>{member.email}</small></span>
                                        {member.push && <span title="이 회원은 기기 알림을 켰습니다">📲</span>}
                                    </label>
                                </li>
                            ))}
                        </ul>
                    )}
                </fieldset>

                {members && <p className="muted">기기 알림을 켠 회원: {targets.filter(member => member.push).length}명 / 받을 회원 {targets.length}명</p>}
                <button type="submit" className="action-button" disabled={sending || !members}>{sending ? '보내는 중...' : '📣 보내기'}</button>
                {error && <p className="error" role="alert">{error}</p>}
                <p role="status">{done}</p>
            </form>

            <h3>보낸 알림</h3>
            {history.length === 0 ? <p className="muted">아직 보낸 알림이 없습니다.</p> : (
                <ul className="notify-history">
                    {history.map(item => (
                        <li key={item.id}>
                            <strong>{item.title}</strong>
                            <p>{item.body}</p>
                            <small>{item.senderName} · {item.recipientCount}명 · {timeAgo(item.createdAt)}</small>
                        </li>
                    ))}
                </ul>
            )}
        </div>
    )
}
