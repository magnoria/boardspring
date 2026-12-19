import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { apiFetch, scheduleTokenRefresh } from '../api/auth'

// "체험 계정으로 둘러보기" — 비밀번호 없이 일반 회원 권한의 체험 계정으로 로그인
// (소개 페이지와 로그인 화면에서 같이 씀)
function DemoLoginButton({ className = 'write-button' }) {
    const navigate = useNavigate()
    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')

    const handleClick = async () => {
        setLoading(true)
        setError('')
        try {
            const data = await apiFetch('/api/users/demo-login', { method: 'POST' })
            // 일반 로그인과 같은 자리에 저장 → 다른 화면은 그대로 동작
            localStorage.setItem('token', data.token)
            scheduleTokenRefresh(data.token)
            localStorage.setItem('userId', data.id)
            localStorage.setItem('userName', data.name)
            localStorage.setItem('email', data.email)
            localStorage.setItem('role', data.role)
            sessionStorage.setItem('loginSuccessBanner', 'true')
            navigate('/')
        } catch (e) {
            setError(e.message)
            setLoading(false)
        }
    }

    return (
        <>
            <button type="button" className={className} onClick={handleClick} disabled={loading}>
                {loading ? '들어가는 중...' : '🚀 체험 계정으로 둘러보기'}
            </button>
            {error && <p className="error">{error}</p>}
        </>
    )
}

export default DemoLoginButton
