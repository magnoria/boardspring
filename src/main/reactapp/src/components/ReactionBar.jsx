import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiFetch } from "../api/auth";

// 글 보기 아래 반응 버튼 (👍 ❤️ 😂 😮 😢)
//  한 사람은 글 하나에 반응 하나: 다른 걸 누르면 바뀌고, 내 반응을 다시 누르면 취소
//  보기는 누구나, 누르기는 로그인 (서버도 같은 규칙)
export const REACTIONS = [
    { type: 'LIKE', emoji: '👍', label: '좋아요' },
    { type: 'LOVE', emoji: '❤️', label: '최고예요' },
    { type: 'LAUGH', emoji: '😂', label: '웃겨요' },
    { type: 'WOW', emoji: '😮', label: '놀라워요' },
    { type: 'SAD', emoji: '😢', label: '슬퍼요' },
]

function ReactionBar({ postId }) {
    const [summary, setSummary] = useState(null)
    const [busy, setBusy] = useState(false)
    const [message, setMessage] = useState('')
    const loggedIn = !!localStorage.getItem('token')

    useEffect(() => {
        apiFetch(`/api/posts/${postId}/reactions`).then(setSummary).catch((e) => setMessage(e.message))
    }, [postId])

    const press = async (type) => {
        if (!loggedIn) {
            setMessage('login')
            return
        }
        if (busy) return
        setBusy(true)
        try {
            const cancel = summary?.mine === type
            const next = await apiFetch(`/api/posts/${postId}/reactions`, cancel
                ? { method: 'DELETE' }
                : { method: 'PUT', body: JSON.stringify({ type }) })
            setSummary(next)
            setMessage('')
        } catch (e) {
            setMessage(e.message)
        } finally {
            setBusy(false)
        }
    }

    return (
        <div className="reactions">
            <div className="reaction-buttons">
                {REACTIONS.map((r) => {
                    const count = summary?.counts?.[r.type] ?? 0
                    const mine = summary?.mine === r.type
                    return (
                        <button
                            key={r.type}
                            type="button"
                            className={`reaction-button${mine ? ' mine' : ''}`}
                            onClick={() => press(r.type)}
                            disabled={busy}
                            title={mine ? `${r.label} 취소` : r.label}
                            aria-pressed={mine}
                        >
                            <span className="reaction-emoji" aria-hidden="true">{r.emoji}</span>
                            <span className="reaction-label">{r.label}</span>
                            <span className="reaction-count">{count}</span>
                        </button>
                    )
                })}
            </div>
            {message === 'login'
                ? <p className="reaction-note"><Link to="/login">로그인</Link>하면 반응을 남길 수 있습니다.</p>
                : message && <p className="error">{message}</p>}
        </div>
    )
}

export default ReactionBar
