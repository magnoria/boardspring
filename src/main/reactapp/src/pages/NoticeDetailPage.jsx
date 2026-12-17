import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { formatDate, isAdmin } from '../utils/notice'
import LinkifiedText from '../components/LinkifiedText'

// 공지 보기 (/notices/:id) — 관리자에게만 수정·삭제 버튼
function NoticeDetailPage() {
    const { id } = useParams()
    const navigate = useNavigate()
    const [notice, setNotice] = useState(null)
    const [message, setMessage] = useState('')

    useEffect(() => {
        apiFetch(`/api/notices/${id}`).then(setNotice).catch((e) => setMessage(e.message))
    }, [id])

    const handleDelete = async () => {
        if (!confirm('이 공지를 삭제할까요? 되돌릴 수 없습니다.')) return
        try {
            await apiFetch(`/api/admin/notices/${id}`, { method: 'DELETE' })
            alert('삭제되었습니다.')
            navigate('/notice')
        } catch (e) {
            setMessage(e.message)
        }
    }

    if (message) return <p className="error">{message}</p>
    if (!notice) return <p>불러오는 중...</p>

    return (
        <div className="post-item">
            <p className="notice-meta">
                📌 공지 · {notice.authorName} · {formatDate(notice.updatedAt)}
                {notice.updatedAt !== notice.createdAt && ' (수정됨)'}
            </p>
            <h2>{notice.title}</h2>
            <p className="post-content">
                <LinkifiedText text={notice.content} />
            </p>

            <div className="button-group">
                <Link to="/notice" className="action-button secondary-button">목록</Link>
                {isAdmin() && (
                    <>
                        <Link to={`/notices/${id}/edit`} className="action-button secondary-button">수정</Link>
                        <button onClick={handleDelete} className="write-button">삭제</button>
                    </>
                )}
            </div>
        </div>
    )
}

export default NoticeDetailPage
