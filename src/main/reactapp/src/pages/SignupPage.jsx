import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { apiFetch } from "../api/auth";


function SignupPage(){
    const navigate = useNavigate();

    const [form, setForm] = useState({
        name: '',
        email: '',
        password: '',
        confirm: '',
    })

    const [message, setMessage] = useState('')
    const [submitting, setSubmitting] = useState(false)

    const handleChange = (e) => {
        setForm({
            ...form,
            [e.target.name]: e.target.value,
        })
    }

    const handleSubmit = async (e) => {
        e.preventDefault()
        if (submitting) return
        if (form.password !== form.confirm) return setMessage('비밀번호 두 개가 서로 다릅니다.')
        setSubmitting(true)
        setMessage('')
        try {
            const data = await apiFetch('/api/users/signup', {
                method: 'POST',
                body: JSON.stringify({ name: form.name, email: form.email, password: form.password }),
            })

            // 바로 가입되는 게 아니라 "승인 대기" 상태 → 서버가 보낸 안내 문구를 보여 줌
            alert(data.message || '가입 신청이 완료되었습니다. 관리자 승인 후 로그인할 수 있습니다.')
            navigate('/login')
        } catch (error) {
            setMessage(error.message)
            setSubmitting(false)
        }
    }

    return(
        <div>
            <h2>회원가입</h2>
            <p>가입 신청 후 관리자가 승인하면 로그인할 수 있습니다.</p>
            <form onSubmit={handleSubmit} className="form">
                {/* 규칙은 서버(UserService.signup)가 다시 확인한다 */}
                <label>이름
                    <input name="name" autoComplete="name" required maxLength={30} value={form.name} onChange={handleChange} />
                </label>
                <label>이메일
                    <input name="email" type="email" autoComplete="username" required maxLength={254} value={form.email} onChange={handleChange} />
                </label>
                <label>비밀번호 (8자 이상)
                    <input name="password" type="password" autoComplete="new-password" required minLength={8} value={form.password} onChange={handleChange} />
                </label>
                <label>비밀번호 확인
                    <input name="confirm" type="password" autoComplete="new-password" required value={form.confirm} onChange={handleChange} />
                </label>
                <button type="submit" className="write-button" disabled={submitting}>
                    {submitting ? '신청하는 중...' : '회원가입'}
                </button>
            </form>
            {message && <p className="error" role="alert">{message}</p>}
        </div>
    )
}

export default SignupPage