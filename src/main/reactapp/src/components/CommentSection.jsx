import { useEffect, useRef, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { apiFetch } from "../api/auth";
import LinkifiedText from "./LinkifiedText";
import { groupReplies } from "../utils/post";

// 글 보기 아래 댓글 목록 + 쓰기
//  읽기: 누구나 / 쓰기: 로그인 / 수정: 본인 / 삭제: 본인 또는 관리자 (서버가 같은 규칙으로 막음)
const MAX = 1000

const formatTime = (t) => (t ? t.slice(0, 16).replace('T', ' ') : '')

function CommentSection({ postId }) {
    const { key: visit } = useLocation()   // 보고 있는 글의 댓글 알림을 누르면 바뀐다 → 새로 읽기
    const [comments, setComments] = useState([])
    const [text, setText] = useState('')
    const [saving, setSaving] = useState(false)
    const [message, setMessage] = useState('')
    const [editingId, setEditingId] = useState(null)
    const [editText, setEditText] = useState('')
    const [replyTo, setReplyTo] = useState(null)   // 답글을 달 댓글 { id, threadId, prefix }
    const [replyText, setReplyText] = useState('')
    const [replyError, setReplyError] = useState('')
    const replyRef = useRef(null)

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
    }, [postId, visit])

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

    // 답글 칸이 열리면 미리 넣은 "@이름 " 뒤에 커서를 둔다
    useEffect(() => {
        const box = replyRef.current
        if (!replyTo || !box) return
        box.focus()
        box.setSelectionRange(box.value.length, box.value.length)
    }, [replyTo])

    const startReply = (comment) => {
        if (replyTo?.id === comment.id) return
        if (replyTo && replyText.trim() && replyText !== replyTo.prefix && !confirm('쓰던 답글이 사라집니다. 새로 쓸까요?')) return
        // 답글에 다는 답글은 누구에게 하는 말인지 이름으로 구분한다
        const prefix = comment.parentId == null ? '' : `@${comment.userName} `
        setReplyTo({ id: comment.id, threadId: comment.parentId ?? comment.id, prefix })
        setReplyText(prefix)
        setReplyError('')
    }

    const submitReply = async (e) => {
        e.preventDefault()
        if (!replyText.trim() || replyText === replyTo.prefix || saving) return
        setSaving(true)
        try {
            await apiFetch(`/api/posts/${postId}/comments`, {
                method: 'POST',
                body: JSON.stringify({ content: replyText, parentId: replyTo.id }),
            })
            setReplyTo(null)
            setReplyText('')
            setReplyError('')
            setMessage('')
            load()
        } catch (error) {
            setReplyError(error.message)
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

    // 댓글 하나 (답글도 같은 모양)
    const renderComment = (c) => {
        if (c.deleted) return <p className="comment-deleted">삭제된 댓글입니다.</p>
        const mine = c.userId === loginUserId
        return (
            <>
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
                            <button className="action-button secondary-button" onClick={() => setEditingId(null)}>취소</button>
                        </div>
                    </div>
                ) : (
                    <p className="comment-body"><LinkifiedText text={c.content} /></p>
                )}

                {editingId !== c.id && token && (
                    <div className="comment-actions">
                        <button className="link-button" onClick={() => startReply(c)}>답글</button>
                        {mine && (
                            <button className="link-button" onClick={() => { setEditingId(c.id); setEditText(c.content) }}>
                                수정
                            </button>
                        )}
                        {(mine || isAdmin) && <button className="link-button danger" onClick={() => remove(c)}>삭제</button>}
                    </div>
                )}
            </>
        )
    }

    return (
        <section className="comments">
            <h3 className="comments-title">💬 댓글 <span className="comments-count">{comments.filter(c => !c.deleted).length}</span></h3>

            {message && <p className="error">{message}</p>}

            {comments.length === 0 ? (
                <p className="comments-empty">첫 댓글을 남겨 보세요.</p>
            ) : (
                <ul className="comment-list">
                    {groupReplies(comments).map((thread) => (
                        <li key={thread.id} className="comment">
                            {renderComment(thread)}
                            {thread.replies.length > 0 && (
                                <ul className="comment-replies">
                                    {thread.replies.map(reply => <li key={reply.id}>{renderComment(reply)}</li>)}
                                </ul>
                            )}
                            {token && replyTo?.threadId === thread.id && (
                                <form className="comment-form comment-reply-form" onSubmit={submitReply}>
                                    <textarea
                                        ref={replyRef}
                                        value={replyText}
                                        maxLength={MAX}
                                        rows={2}
                                        aria-label="답글"
                                        placeholder="답글을 입력하세요"
                                        onChange={(e) => setReplyText(e.target.value)}
                                        onKeyDown={(e) => {
                                            if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) submitReply(e)
                                        }}
                                    />
                                    {replyError && <p className="error" role="alert">{replyError}</p>}
                                    <div className="comment-actions">
                                        <button type="submit" className="write-button" disabled={!replyText.trim() || replyText === replyTo.prefix || saving}>답글 등록</button>
                                        <button type="button" className="action-button secondary-button" onClick={() => { setReplyTo(null); setReplyText('') }}>취소</button>
                                    </div>
                                </form>
                            )}
                        </li>
                    ))}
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
