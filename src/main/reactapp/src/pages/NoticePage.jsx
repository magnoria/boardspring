import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { formatDate, isAdmin } from '../utils/notice'

// 공지사항 목록 (/notice) — 누구나 볼 수 있고, 관리자에게만 "공지 작성" 버튼
function NoticePage() {
    const [notices, setNotices] = useState([])
    const [message, setMessage] = useState('')

    useEffect(() => {
        apiFetch('/api/notices').then(setNotices).catch((e) => setMessage(e.message))
    }, [])

    return (
        <div className="board-wrap">
            <div className="board-head">
                <h2>📌 공지사항</h2>
                {isAdmin() && (
                    <Link to="/notices/new" className="write-button">✏️ 공지 작성</Link>
                )}
            </div>

            {message && <p className="error">{message}</p>}

            <table className="board-table post-table">
                <thead>
                    <tr>
                        <th className="col-no">번호</th>
                        <th>제목</th>
                        <th className="col-date">수정일</th>
                    </tr>
                </thead>
                <tbody>
                    {notices.length === 0 ? (
                        <tr>
                            <td colSpan="3" className="empty">등록된 공지가 없습니다.</td>
                        </tr>
                    ) : (
                        notices.map((n) => (
                            <tr key={n.id} className="notice-row">
                                <td className="cell-no">공지</td>
                                <td className="title-cell">
                                    <Link to={`/notices/${n.id}`}>📌 {n.title}</Link>
                                </td>
                                <td className="cell-writer">{formatDate(n.updatedAt)}</td>
                            </tr>
                        ))
                    )}
                </tbody>
            </table>
        </div>
    )
}

export default NoticePage
