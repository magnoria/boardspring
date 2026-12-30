import { useState } from 'react'
import { Link } from 'react-router-dom'
import { changePassword, isDemoAccount } from '../api/auth'
import { syncPush } from '../utils/push'

const EMPTY = { current: '', next: '', confirm: '' }

// 비밀번호 변경 (/me/password). 규칙은 서버(UserService.changePassword)가 다시 확인한다
export default function PasswordPage() {
    const [form, setForm] = useState(EMPTY)
    const [saving, setSaving] = useState(false)
    const [error, setError] = useState('')
    const [done, setDone] = useState(false)

    if (!localStorage.getItem('token')) {
        return (
            <div className="board-wrap">
                <p className="error">비밀번호를 바꾸려면 로그인이 필요합니다.</p>
                <Link to="/login" className="write-button">🔑 로그인하러 가기</Link>
            </div>
        )
    }

    if (isDemoAccount()) {
        return (
            <div className="board-wrap">
                <p className="error">체험 계정은 여러 사람이 함께 쓰므로 비밀번호를 바꿀 수 없습니다.</p>
                <Link to="/" className="action-button secondary-button">게시글 목록으로</Link>
            </div>
        )
    }

    const change = event => {
        const { name, value } = event.target
        setForm(now => ({ ...now, [name]: value }))
    }

    const submit = async event => {
        event.preventDefault()
        if (saving) return
        setDone(false)
        if (form.next !== form.confirm) return setError('새 비밀번호 두 개가 서로 다릅니다.')
        setSaving(true)
        setError('')
        try {
            await changePassword(form.current, form.next)
            syncPush()   // 서버가 모든 기기의 휴대폰 알림을 끊으므로 지금 기기만 다시 등록한다
            setForm(EMPTY)
            setDone(true)
        } catch (failure) {
            setError(failure.message)
        } finally {
            setSaving(false)
        }
    }

    return (
        <div>
            <h2>비밀번호 변경</h2>
            <p>바꾸면 다른 기기의 로그인은 최대 1시간 안에 풀리고, 휴대폰 알림은 바로 끊깁니다.</p>
            <form className="form" onSubmit={submit}>
                {/* 비밀번호 관리자가 어느 계정인지 알 수 있게 */}
                <input type="hidden" name="username" autoComplete="username" value={localStorage.getItem('email') ?? ''} readOnly />
                <label>지금 비밀번호
                    <input name="current" type="password" autoComplete="current-password" required value={form.current} onChange={change} />
                </label>
                <label>새 비밀번호 (8자 이상)
                    <input name="next" type="password" autoComplete="new-password" required minLength={8} value={form.next} onChange={change} />
                </label>
                <label>새 비밀번호 확인
                    <input name="confirm" type="password" autoComplete="new-password" required value={form.confirm} onChange={change} />
                </label>
                <button type="submit" className="write-button" disabled={saving}>{saving ? '바꾸는 중...' : '비밀번호 바꾸기'}</button>
            </form>
            {error && <p className="error" role="alert">{error}</p>}
            {done && <p role="status">✅ 비밀번호를 바꿨습니다. 다음 로그인부터 새 비밀번호를 쓰세요.</p>}
        </div>
    )
}
