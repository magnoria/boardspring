import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { isAdmin } from '../utils/notice'
import PostEditor from '../components/PostEditor'

// 공지 작성 (/notices/new) 과 수정 (/notices/:id/edit) — 관리자만
function NoticeFormPage() {
    const { id } = useParams()          // 있으면 수정, 없으면 새로 작성
    const editing = Boolean(id)
    const navigate = useNavigate()
    const [notice, setNotice] = useState(null)
    const [message, setMessage] = useState('')

    useEffect(() => {
        if (!editing) return
        apiFetch(`/api/notices/${id}`).then(setNotice).catch((e) => setMessage(e.message))
    }, [id, editing])

    // 주소를 직접 쳐서 들어온 일반 회원에게는 폼 대신 안내 (서버도 403 으로 막음)
    if (!isAdmin()) {
        return <p className="error">관리자만 공지를 작성·수정할 수 있습니다.</p>
    }
    if (message) return <p className="error">{message}</p>
    if (editing && !notice) return <p>불러오는 중...</p>

    const handleSubmit = async (form) => {
        const saved = await apiFetch(editing ? `/api/admin/notices/${id}` : '/api/admin/notices', {
            method: editing ? 'PUT' : 'POST',
            body: JSON.stringify(form),
        })
        navigate(`/notices/${saved.id}`)
    }

    return (
        <PostEditor
            kicker="📌 공지사항"
            heading={editing ? '공지 수정' : '새 공지 쓰기'}
            initial={notice}
            submitLabel={editing ? '수정' : '등록'}
            onSubmit={handleSubmit}
            onCancel={() => navigate(editing ? `/notices/${id}` : '/notice')}
        />
    )
}

export default NoticeFormPage
