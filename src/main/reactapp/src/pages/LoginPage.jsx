import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { apiFetch, scheduleTokenRefresh } from "../api/auth";
import DemoLoginButton from '../components/DemoLoginButton'


function LoginPage(){
    const navigate = useNavigate();

    const [form, setForm] = useState({
        email: '',
        password: '',
    })

    const [message, setMessage] = useState('')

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

            localStorage.setItem('token', data.token)
            scheduleTokenRefresh(data.token)
            localStorage.setItem('userId', data.id)
            localStorage.setItem('userName', data.name)
            localStorage.setItem('email', data.email)
            localStorage.setItem('role', data.role)   // ADMIN 이면 상단에 "회원 관리" 메뉴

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
