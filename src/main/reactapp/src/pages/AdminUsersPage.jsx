import { useEffect, useState } from "react";
import { useLocation } from "react-router-dom";
import { apiFetch } from "../api/auth";

// 관리자 화면: 가입 신청 목록을 보고 승인/거절
// 서버 API: GET /api/admin/users?status=PENDING, POST /api/admin/users/{id}/approve|reject
const STATUS_LABEL = {
    PENDING: '승인 대기',
    APPROVED: '승인됨',
    REJECTED: '거절됨',
}

const FILTERS = [
    { value: 'PENDING', label: '승인 대기' },
    { value: '', label: '전체' },
]

function AdminUsersPage() {
    const { key: visit } = useLocation()   // 이 화면을 보는 중에 가입 신청 알림을 누르면 새로 읽는다
    const [filter, setFilter] = useState('PENDING')
    const [users, setUsers] = useState([])
    const [message, setMessage] = useState('')

    const loadUsers = async (status) => {
        try {
            const query = status ? `?status=${status}` : ''
            const data = await apiFetch(`/api/admin/users${query}`)
            setUsers(data)
            setMessage('')
        } catch (error) {
            // 403 = 관리자 아님(또는 토큰 만료)
            setMessage(error.status === 403 ? '관리자만 볼 수 있습니다. 관리자 계정으로 다시 로그인하세요.' : error.message)
            setUsers([])
        }
    }

    useEffect(() => {
        loadUsers(filter)
    }, [filter, visit])

    const changeStatus = async (user, action) => {
        const label = action === 'approve' ? '승인' : '거절'
        if (!confirm(`${user.name}(${user.email}) 님을 ${label}할까요?`)) return

        try {
            await apiFetch(`/api/admin/users/${user.id}/${action}`, { method: 'POST' })
            loadUsers(filter)
            // 서버가 이 신청의 알림을 지웠으므로 알림 종의 숫자도 바로 맞춘다
            window.dispatchEvent(new Event('boardspring:notifications-changed'))
        } catch (error) {
            setMessage(error.message)
        }
    }

    return (
        <div className="board-wrap">
            <h2>회원 관리</h2>

            <div className="button-group">
                {FILTERS.map((f) => (
                    <button
                        key={f.label}
                        className={filter === f.value ? 'write-button' : 'secondary-button'}
                        onClick={() => setFilter(f.value)}
                    >
                        {f.label}
                    </button>
                ))}
            </div>

            {message && <p className="error">{message}</p>}

            <table className="board-table card-table">
                <thead>
                    <tr>
                        <th className="col-no">번호</th>
                        <th>이름 / 이메일</th>
                        <th>신청일</th>
                        <th>상태</th>
                        <th>처리</th>
                    </tr>
                </thead>
                <tbody>
                    {users.length === 0 ? (
                        <tr>
                            <td colSpan="5" className="empty">
                                {filter === 'PENDING' ? '승인 대기 중인 신청이 없습니다.' : '회원이 없습니다.'}
                            </td>
                        </tr>
                    ) : (
                        users.map((user) => (
                            <tr key={user.id}>
                                <td data-label="번호">{user.id}</td>
                                <td className="title-cell" data-label="회원">
                                    {user.name} {user.role === 'ADMIN' && '(관리자)'}
                                    <br />
                                    <small>{user.email}</small>
                                </td>
                                <td data-label="신청일">{user.createdAt ? user.createdAt.slice(0, 16).replace('T', ' ') : '-'}</td>
                                <td data-label="상태">{STATUS_LABEL[user.status] || user.status}</td>
                                <td className="cell-actions" data-label="처리">
                                    {user.status !== 'APPROVED' && (
                                        <button className="write-button" onClick={() => changeStatus(user, 'approve')}>
                                            승인
                                        </button>
                                    )}{' '}
                                    {user.status !== 'REJECTED' && user.role !== 'ADMIN' && (
                                        <button className="secondary-button" onClick={() => changeStatus(user, 'reject')}>
                                            거절
                                        </button>
                                    )}
                                </td>
                            </tr>
                        ))
                    )}
                </tbody>
            </table>
        </div>
    )
}

export default AdminUsersPage
