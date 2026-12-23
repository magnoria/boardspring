import { useEffect, useState, useSyncExternalStore } from "react";
import { useNavigate } from "react-router-dom";
import { apiFetch, LOGOUT_INCOMPLETE_KEY, logout, saveSession, SESSION_EXPIRED_MESSAGE } from "../api/auth";
import DemoLoginButton from '../components/DemoLoginButton'

// 로그아웃 요청은 이 화면이 뜨기 전에도, 뜬 뒤에도 끝날 수 있다.
// useSyncExternalStore 는 듣기 시작한 직후 값을 다시 읽으므로 그 사이에 끝난 결과도 놓치지 않는다
const isLogoutIncomplete = () => sessionStorage.getItem(LOGOUT_INCOMPLETE_KEY) === 'true'
const onLogoutFinished = listener => {
    window.addEventListener('boardspring:logout-finished', listener)
    return () => window.removeEventListener('boardspring:logout-finished', listener)
}


function LoginPage(){
    const navigate = useNavigate();

    const [form, setForm] = useState({
        email: '',
        password: '',
    })

    const [message, setMessage] = useState('')
    // 로그인 만료로 이 화면에 왔으면 한 번만 안내 (새로고침하면 사라짐)
    const [expiredNotice] = useState(() => sessionStorage.getItem('sessionExpiredNotice') === 'true')
    useEffect(() => { sessionStorage.removeItem('sessionExpiredNotice') }, [])

    // 서버가 로그아웃을 마치지 못했으면 갱신 쿠키가 남아 있을 수 있음 → 다시 시도하게 한다
    const logoutIncomplete = useSyncExternalStore(onLogoutFinished, isLogoutIncomplete)
    const [retryingLogout, setRetryingLogout] = useState(false)
    const retryLogout = async () => {
        setRetryingLogout(true)
        await logout()
        setRetryingLogout(false)
    }

    const handleChange = (e) => {
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        })
    }

    const handleSubmit = async (e) => {
        e.preventDefault()
        try {
            const data = await apiFetch('/api/users/login', {
                method: 'POST',
                body: JSON.stringify(form),
            })

            saveSession(data)

            sessionStorage.setItem('loginSuccessBanner', 'true')
            navigate('/')
            window.location.reload()
        } catch (error) {
            // 403 = 비밀번호는 맞지만 승인 대기·거절 → 서버 안내 문구 그대로
            // 그 밖(400 등) = 이메일·비밀번호 틀림
            setMessage(error.status === 403 ? error.message : '이메일 또는 비밀번호가 올바르지 않습니다.')
        }
    }
    
    return(
        <div>
            <h2>로그인</h2>
            {expiredNotice && !message && <p className="error" role="alert">⏰ {SESSION_EXPIRED_MESSAGE}</p>}
            {logoutIncomplete && (
                <div className="error" role="alert">
                    <p>서버에 연결하지 못해 로그아웃을 끝까지 마치지 못했습니다. 함께 쓰는 PC라면 다시 시도해 주세요.</p>
                    <button type="button" className="action-button secondary-button" onClick={retryLogout} disabled={retryingLogout}>
                        {retryingLogout ? '로그아웃 중...' : '로그아웃 다시 시도'}
                    </button>
                </div>
            )}
            <form onSubmit={handleSubmit} className="form">
                <input name="email" placeholder="이메일" value={form.email} onChange={handleChange} />
                <input name="password" type="password" placeholder="비밀번호" value={form.password} onChange={handleChange} />
                <button type="submit" className="write-button">
                    로그인
                </button>
            </form>
            {message && <p className="error">{message}</p>}

            <div className="demo-box">
                <p>계정이 없어도 괜찮아요. 일반 회원 권한의 체험 계정으로 바로 둘러볼 수 있어요.</p>
                <DemoLoginButton className="action-button secondary-button" />
            </div>
        </div>
    )
}

export default LoginPage
