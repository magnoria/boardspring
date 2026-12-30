import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiFetch } from "../api/auth";

// 관리자 화면: 활동 기록 (회원 활동 / 관리자 활동)
// 서버 API: GET /api/admin/activity?category=USER|ADMIN&action=&name=&page=
const ACTIONS = {
    USER: {
        SIGNUP: '가입 신청',
        LOGIN: '로그인',
        LOGIN_FAIL: '로그인 실패',
        DEMO_LOGIN: '체험 로그인',
        PASSWORD_CHANGE: '비밀번호 변경',
        POST_CREATE: '글 작성',
        POST_UPDATE: '글 수정',
        POST_DELETE: '글 삭제',
        COMMENT_CREATE: '댓글 작성',
        MEETUP_CREATE: '일정 만들기',
        MEETUP_DELETE: '일정 삭제',
        COMMENT_UPDATE: '댓글 수정',
        COMMENT_DELETE: '댓글 삭제',
    },
    ADMIN: {
        USER_APPROVE: '회원 승인',
        NOTIFY_SEND: '알림 보내기',
        USER_REJECT: '회원 거절',
        NOTICE_CREATE: '공지 작성',
        NOTICE_UPDATE: '공지 수정',
        NOTICE_DELETE: '공지 삭제',
        POST_DELETE: '남의 글 삭제',
        COMMENT_DELETE: '남의 댓글 삭제',
        MEETUP_DELETE: '남의 일정 삭제',
        NOTE_TAKE_DOWN: '공유 노트 내리기',
        NOTE_ALLOW: '노트 공유 다시 허용',
        FILE_UPLOAD: '파일 올리기',
        FILE_DOWNLOAD: '파일 받기',
        FILE_DELETE: '파일 삭제',
    },
}

const TABS = [
    { value: 'USER', label: '👤 회원 활동' },
    { value: 'ADMIN', label: '🛡️ 관리자 활동' },
]

const formatTime = (t) => (t ? t.slice(0, 19).replace('T', ' ') : '-')

// 대상으로 바로 가기 (지워진 글이면 들어가서 "존재하지 않음"이 보임)
function TargetLink({ log }) {
    if (!log.targetType) return '-'
    const label = `${log.targetType} #${log.targetId}`
    if (log.targetType === 'POST') return <Link to={`/posts/${log.targetId}`}>{label}</Link>
    if (log.targetType === 'MEETUP') return <Link to={`/meetups/${log.targetId}`}>{label}</Link>
    if (log.targetType === 'NOTICE') return <Link to={`/notices/${log.targetId}`}>{label}</Link>
    return label
}

function AdminActivityPage() {
    const [category, setCategory] = useState('USER')
    const [action, setAction] = useState('')
    const [nameInput, setNameInput] = useState('')
    const [name, setName] = useState('')
    const [page, setPage] = useState(0)
    const [data, setData] = useState(null)
    const [message, setMessage] = useState('')

    useEffect(() => {
        const load = async () => {
            try {
                const q = new URLSearchParams({ category, page, size: 30 })
                if (action) q.set('action', action)
                if (name) q.set('name', name)
                setData(await apiFetch(`/api/admin/activity?${q}`))
                setMessage('')
            } catch (error) {
                setMessage(error.status === 403 ? '관리자만 볼 수 있습니다. 관리자 계정으로 다시 로그인하세요.' : error.message)
                setData(null)
            }
        }
        load()
    }, [category, action, name, page])

    const changeTab = (value) => {
        setCategory(value)
        setAction('')
        setPage(0)
    }

    const search = (e) => {
        e.preventDefault()
        setName(nameInput.trim())
        setPage(0)
    }

    const logs = data?.content || []
    const labels = ACTIONS[category]

    return (
        <div className="board-wrap activity-wrap">
            <h2>활동 기록</h2>
            <p className="files-lead">
                누가 언제 무엇을 했는지 남깁니다. 비밀번호는 기록하지 않고, 180일이 지난 기록은 자동으로 지워집니다.
                IP 는 앞단이 알려 준 값이라 참고용입니다.
            </p>

            <div className="button-group">
                {TABS.map((t) => (
                    <button
                        key={t.value}
                        className={category === t.value ? 'write-button' : 'secondary-button'}
                        onClick={() => changeTab(t.value)}
                    >
                        {t.label}
                    </button>
                ))}
            </div>

            <form className="activity-filters" onSubmit={search}>
                <select value={action} onChange={(e) => { setAction(e.target.value); setPage(0) }}>
                    <option value="">모든 종류</option>
                    {Object.entries(labels).map(([value, label]) => (
                        <option key={value} value={value}>{label}</option>
                    ))}
                </select>
                <input
                    value={nameInput}
                    onChange={(e) => setNameInput(e.target.value)}
                    placeholder="이름으로 찾기"
                />
                <button type="submit" className="secondary-button">찾기</button>
            </form>

            {message && <p className="error">{message}</p>}

            <table className="board-table card-table activity-table">
                <thead>
                    <tr>
                        <th className="col-time">시각</th>
                        <th className="col-who">누가</th>
                        <th className="col-what">무엇을</th>
                        <th>내용</th>
                    </tr>
                </thead>
                <tbody>
                    {logs.length === 0 ? (
                        <tr>
                            <td colSpan="4" className="empty">기록이 없습니다.</td>
                        </tr>
                    ) : (
                        logs.map((log) => (
                            <tr key={log.id} className={log.action === 'LOGIN_FAIL' ? 'activity-fail' : ''}>
                                <td data-label="시각">{formatTime(log.createdAt)}</td>
                                <td data-label="누가">
                                    {log.actorName || <span className="muted">(알 수 없음)</span>}
                                    {log.ip && <small className="activity-sub">{log.ip}</small>}
                                </td>
                                <td data-label="무엇을">
                                    <span className={'activity-tag' + (log.action === 'LOGIN_FAIL' ? ' fail' : '')}>
                                        {labels[log.action] || log.action}
                                    </span>
                                    {log.targetType && <small className="activity-sub"><TargetLink log={log} /></small>}
                                </td>
                                <td className="activity-detail" data-label="내용">{log.detail || '-'}</td>
                            </tr>
                        ))
                    )}
                </tbody>
            </table>

            {data && data.totalPages > 1 && (
                <div className="pagination">
                    <button className="secondary-button" disabled={data.first} onClick={() => setPage(page - 1)}>이전</button>
                    <span>{page + 1} / {data.totalPages} (총 {data.totalElements}건)</span>
                    <button className="secondary-button" disabled={data.last} onClick={() => setPage(page + 1)}>다음</button>
                </div>
            )}
        </div>
    )
}

export default AdminActivityPage
