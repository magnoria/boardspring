import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { apiFetch } from "../api/auth";


function SignupPage(){
    const navigate = useNavigate();

    const [form, setForm] = useState({
        name: '',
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
            const data = await apiFetch('/api/users/signup', {
                method: 'POST',
                body: JSON.stringify(form),
            })

            // 바로 가입되는 게 아니라 "승인 대기" 상태 → 서버가 보낸 안내 문구를 보여 줌
            alert(data.message || '가입 신청이 완료되었습니다. 관리자 승인 후 로그인할 수 있습니다.')
            navigate('/login')
        } catch (error) {
            setMessage(error.message)
        }
}

    return(
        <div>
            <h2>회원가입</h2>
            <p>가입 신청 후 관리자가 승인하면 로그인할 수 있습니다.</p>
            <form onSubmit={handleSubmit} className="form">
                <input name="name" placeholder="이름" value={form.name} onChange={handleChange} />
                <input name="email" placeholder="이메일" value={form.email} onChange={handleChange} />
                <input name="password" type="password" placeholder="비밀번호" value={form.password} onChange={handleChange} />
                <button type="submit" className="write-button">
                    회원가입
                </button>
            </form>
            {message && <p className="error">{message}</p>}
        </div>
    )
}

export default SignupPage