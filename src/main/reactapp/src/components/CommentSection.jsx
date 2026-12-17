import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiFetch } from "../api/auth";
import LinkifiedText from "./LinkifiedText";

// 글 보기 아래 댓글 목록 + 쓰기
//  읽기: 누구나 / 쓰기: 로그인 / 수정: 본인 / 삭제: 본인 또는 관리자 (서버가 같은 규칙으로 막음)
const MAX = 1000

const formatTime = (t) => (t ? t.slice(0, 16).replace('T', ' ') : '')

function CommentSection({ postId }) {
    const [comments, setComments] = useState([])
    const [text, setText] = useState('')
    const [saving, setSaving] = useState(false)
    const [message, setMessage] = useState('')
    const [editingId, setEditingId] = useState(null)
    const [editText, setEditText] = useState('')

    const token = localStorage.getItem('token')
    const loginUserId = Number(localStorage.getItem('userId'))
    const isAdmin = localStorage.getItem('role') === 'ADMIN'

    const load = async () => {
        try {
            setComments(await apiFetch(`/api/posts/${postId}/comments`))
        } catch (error) {
            setMessage(error.message)
        }
    }

    useEffect(() => {
        load()
    }, [postId])

    const submit = async (e) => {
        e.preventDefault()
        if (!text.trim() || saving) return
        setSaving(true)
        try {
            await apiFetch(`/api/posts/${postId}/comments`, {
                method: 'POST',
                body: JSON.stringify({ content: text }),
            })
            setText('')
            setMessage('')
            load()
        } catch (error) {
            setMessage(error.message)
        } finally {
            setSaving(false)
        }
    }

    const saveEdit = async (id) => {
        if (!editText.trim()) return
        try {
            await apiFetch(`/api/comments/${id}`, { method: 'PUT', body: JSON.stringify({ content: editText }) })
            setEditingId(null)
            setMessage('')
            load()
        } catch (error) {
            setMessage(error.message)
        }
    }

    const remove = async (c) => {
        if (!confirm('이 댓글을 삭제할까요?')) return
        try {
            await apiFetch(`/api/comments/${c.id}`, { method: 'DELETE' })
            setMessage('')
            load()
        } catch (error) {
            setMessage(error.message)
        }
    }

    return (
        <section className="comments">
            <h3 className="comments-title">💬 댓글 <span className="comments-count">{comments.length}</span></h3>

            {message && <p className="error">{message}</p>}

            {comments.length === 0 ? (
                <p className="comments-empty">첫 댓글을 남겨 보세요.</p>
            ) : (
                <ul className="comment-list">
                    {comments.map((c) => {
                        const mine = c.userId === loginUserId
                        return (
                            <li key={c.id} className="comment">
                                <div className="comment-head">
                                    <strong>{c.userName}</strong>
                                    <span className="comment-time">
                                        {formatTime(c.createdAt)}
                                        {c.updatedAt && c.updatedAt.slice(0, 19) !== c.createdAt?.slice(0, 19) && ' (수정됨)'}
                                    </span>
                                </div>

                                {editingId === c.id ? (
                                    <div className="comment-edit">
                                        <textarea
                                            value={editText}
                                            maxLength={MAX}
                                            rows={3}
                                            onChange={(e) => setEditText(e.target.value)}
                                        />
                                        <div className="comment-actions">
                                            <button className="write-button" onClick={() => saveEdit(c.id)} disabled={!editText.trim()}>저장</button>
                                            <button className="secondary-button" onClick={() => setEditingId(null)}>취소</button>
                                        </div>
                                    </div>
                                ) : (
                                    <p className="comment-body"><LinkifiedText text={c.content} /></p>
                                )}

                                {editingId !== c.id && token && (mine || isAdmin) && (
                                    <div className="comment-actions">
                                        {mine && (
                                            <button className="link-button" onClick={() => { setEditingId(c.id); setEditText(c.content) }}>
                                                수정
                                            </button>
                                        )}
                                        <button className="link-button danger" onClick={() => remove(c)}>삭제</button>
                                    </div>
                                )}
                            </li>
                        )
                    })}
                </ul>
            )}

            {token ? (
                <form className="comment-form" onSubmit={submit}>
                    <textarea
                        value={text}
                        maxLength={MAX}
                        rows={3}
                        placeholder="댓글을 입력하세요"
                        onChange={(e) => setText(e.target.value)}
                        onKeyDown={(e) => {
                            if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) submit(e)
                        }}
                    />
                    <div className="comment-form-foot">
                        <span className="comment-counter">{text.length} / {MAX}</span>
                        <button type="submit" className="write-button" disabled={!text.trim() || saving}>
                            {saving ? '등록 중...' : '댓글 등록'}
                        </button>
                    </div>
                </form>
            ) : (
                <p className="comments-login">
                    댓글을 쓰려면 <Link to="/login">로그인</Link> 하세요.
                </p>
            )}
        </section>
    )
}

export default CommentSection
