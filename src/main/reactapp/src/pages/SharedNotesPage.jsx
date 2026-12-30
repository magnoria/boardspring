import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { learningStatusLabel } from './learningStatus'
import './SharedNotesPage.css'

function excerpt(body = '') {
  const text = body.replace(/```[\s\S]*?```/g, '코드 내용').replace(/[#*_`>-]/g, '').replace(/\s+/g, ' ').trim()
  return text.length > 150 ? `${text.slice(0, 150)}…` : text
}

export default function SharedNotesPage() {
  const { id } = useParams()
  return <SharedNotesContent key={id || 'list'} id={id} />
}

function SharedNotesContent({ id }) {
  const [notes, setNotes] = useState(null)
  const [savedNotes, setSavedNotes] = useState(null)
  const [detail, setDetail] = useState(null)
  const [search, setSearch] = useState('')
  const [tag, setTag] = useState('')
  const [savedOnly, setSavedOnly] = useState(false)
  const [filtered, setFiltered] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => {
    if (id) apiFetch(`/api/shared-notes/${id}`).then(setDetail).catch(e => setError(e.status === 404 ? '공유가 해제되었거나 없는 노트입니다.' : e.message))
    else apiFetch('/api/shared-notes').then(setNotes).catch(e => setError(e.message))
  }, [id])
  useEffect(() => {
    if (id || !savedOnly) return
    apiFetch('/api/me/saved-notes').then(setSavedNotes).catch(e => setError(e.message))
  }, [id, savedOnly])
  useEffect(() => {
    if (id || (!search.trim() && !tag)) return
    let active = true
    const timer = setTimeout(() => {
      const params = new URLSearchParams({ q: search.trim(), tag })
      const endpoint = savedOnly ? '/api/me/saved-notes' : '/api/shared-notes'
      apiFetch(`${endpoint}?${params}`).then(items => { if (active) setFiltered(items) }).catch(e => { if (active) setError(e.message) })
    }, 250)
    return () => { active = false; clearTimeout(timer) }
  }, [id, search, tag, savedOnly])
  if (error) return <div className="shared-notes-page"><p className="error">{error}</p><Link className="shared-notes-back" to="/shared-notes">노트 서가로 돌아가기</Link></div>
  if (id) return <div className="shared-notes-page">
    <Link className="shared-notes-back" to="/shared-notes">← 노트 서가</Link>
    {detail ? <><article className="shared-note-paper">
      <div className="shared-note-meta"><span>{detail.topic}</span><span className="learning-status-badge" data-status={detail.learningStatus}>{learningStatusLabel(detail.learningStatus)}</span><span>✍ {detail.author}</span><time>{new Date(detail.updatedAt).toLocaleDateString('ko-KR')}</time></div>
      <h1>{detail.title}</h1>
      <div className="shared-note-tags">{detail.tags.map(tag => <span key={tag}>#{tag}</span>)}</div>
      <div className="shared-note-content">{detail.body}</div>
      <SharedNoteSaveButton noteId={id} />
      <footer>함께 나누는 공부 기록</footer>
    </article>{isAdmin() && <TakeDownForm noteId={id} />}<SharedNoteComments noteId={id} /></> : <p className="shared-notes-loading">노트를 펼치는 중...</p>}
  </div>

  const tags = [...new Set(((savedOnly ? savedNotes : notes) || []).flatMap(note => note.tags || []))].sort((a, b) => a.localeCompare(b, 'ko'))
  const filtering = !!search.trim() || !!tag
  const visible = filtering ? (filtered || []) : (savedOnly ? savedNotes : notes)
  return <div className="shared-notes-page">
    <header className="shared-notes-hero"><span className="shared-notes-kicker">COMMUNITY LIBRARY</span><h1>함께 보는 학습노트</h1><p>회원들이 정리해 나눈 공부 기록을 둘러보세요.</p>
      <label className="shared-notes-search"><span aria-hidden="true">⌕</span><input aria-label="공유 노트 검색" placeholder="제목, 주제, 작성자, 본문, 태그 검색" value={search} onChange={e => { setSearch(e.target.value); setFiltered(null) }} /></label>
      <label className="note-tag-filter">태그 필터<select aria-label="공유 노트 태그 필터" value={tag} onChange={e => { setTag(e.target.value); setFiltered(null) }}><option value="">모든 태그</option>{tags.map(value => <option key={value} value={value}>#{value}</option>)}</select></label>
      {localStorage.getItem('token') && <button type="button" className="shared-note-saved-filter" aria-pressed={savedOnly} onClick={() => { setSavedOnly(value => !value); setFiltered(null); setTag('') }}>{savedOnly ? '전체 공유 노트 보기' : '🔖 저장한 노트만 보기'}</button>}
      {visible && <span className="shared-notes-total">노트 {visible.length}개</span>}
    </header>
    {isAdmin() && <BlockedNotes />}
    {!notes || (savedOnly && !savedNotes) ? <p className="shared-notes-loading">노트를 불러오는 중...</p> : filtering && filtered === null ? <p className="shared-notes-loading">노트를 찾는 중...</p> : visible.length ? <div className="shared-notes-grid">{visible.map((note, index) => <Link className="shared-note-card" to={`/shared-notes/${note.id}`} key={note.id} style={{'--note-index': index}}>
      <span className="shared-note-card-topic">{note.topic}</span><span className="learning-status-badge" data-status={note.learningStatus}>{learningStatusLabel(note.learningStatus)}</span><h2>{note.title}</h2><p className="shared-note-excerpt">{excerpt(note.body)}</p>
      <div className="shared-note-card-tags">{note.tags.slice(0, 3).map(tag => <span key={tag}>#{tag}</span>)}</div>
      <footer><span>✍ {note.author}</span><span>노트 펼치기 ↗</span></footer>
    </Link>)}</div> : <div className="shared-notes-empty"><span aria-hidden="true">📖</span><h2>{filtering ? '검색 결과가 없습니다' : savedOnly ? '저장한 공유 노트가 없습니다' : '아직 공유된 노트가 없습니다'}</h2><p>{filtering ? '검색어나 태그를 바꿔 다시 찾아보세요.' : savedOnly ? '공유 노트를 열어 저장해 보세요.' : '회원이 노트를 공유하면 이곳에 모입니다.'}</p></div>}
  </div>
}

// 메뉴를 보여 줄지 정하는 용도일 뿐, 실제로 막는 것은 서버다
const isAdmin = () => localStorage.getItem('role') === 'ADMIN'

function TakeDownForm({ noteId }) {
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const submit = async event => {
    event.preventDefault()
    if (busy || !reason.trim()) return
    setBusy(true); setError('')
    try {
      await apiFetch(`/api/admin/shared-notes/${noteId}/block`, { method: 'PUT', body: JSON.stringify({ reason: reason.trim() }) })
      navigate('/shared-notes')
    } catch (e) { setError(e.message); setBusy(false) }
  }

  return <section className="shared-note-moderation" aria-label="관리자 메뉴">
    {!open ? <button type="button" className="shared-note-takedown" onClick={() => setOpen(true)}>🛡️ 이 노트 내리기</button>
      : <form onSubmit={submit}>
        <label htmlFor="takedown-reason">내리는 이유 (작성자에게 그대로 보입니다)</label>
        <input id="takedown-reason" autoFocus required maxLength="100" value={reason} onChange={e => setReason(e.target.value)} placeholder="예: 다른 사람의 개인정보가 들어 있습니다" />
        <p>공유 게시판에서 바로 사라지고 작성자는 다시 공유할 수 없습니다. 노트와 댓글은 지워지지 않으며, 목록에서 다시 허용할 수 있습니다.</p>
        <div><button type="submit" className="shared-note-takedown" disabled={busy || !reason.trim()}>{busy ? '내리는 중...' : '내리기'}</button><button type="button" className="shared-note-save-button" onClick={() => setOpen(false)} disabled={busy}>취소</button></div>
      </form>}
    {error && <p className="error" role="alert">{error}</p>}
  </section>
}

function BlockedNotes() {
  const [items, setItems] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEffect(() => { apiFetch('/api/admin/shared-notes/blocked').then(setItems).catch(e => setError(e.message)) }, [])

  const allow = async note => {
    if (busy || !window.confirm(`"${note.title}" 노트를 다시 공유할 수 있게 할까요?\n바로 공개되지는 않고, 작성자가 직접 다시 공유해야 합니다.`)) return
    setBusy(true); setError('')
    try {
      await apiFetch(`/api/admin/shared-notes/${note.id}/block`, { method: 'DELETE' })
      setItems(now => now.filter(item => item.id !== note.id))
    } catch (e) { setError(e.message) }
    finally { setBusy(false) }
  }

  if (!items) return error ? <p className="error" role="alert">내린 노트를 불러오지 못했습니다. {error}</p> : null
  if (!items.length && !error) return null
  return <details className="shared-note-moderation">
    <summary>🛡️ 관리자가 내린 노트 {items.length}개</summary>
    {error && <p className="error" role="alert">{error}</p>}
    <ul>{items.map(note => <li key={note.id}>
      <div><strong>{note.title}</strong><small>✍ {note.author} · {new Date(note.blockedAt).toLocaleString('ko-KR')}</small><span>이유: {note.reason}</span></div>
      <button type="button" className="shared-note-save-button" onClick={() => allow(note)} disabled={busy}>다시 허용</button>
    </li>)}</ul>
  </details>
}

function SharedNoteSaveButton({ noteId }) {
  const [saved, setSaved] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const loggedIn = !!localStorage.getItem('token')
  const endpoint = `/api/me/saved-notes/${noteId}`
  useEffect(() => {
    if (!loggedIn) return
    apiFetch(endpoint).then(setSaved).catch(e => setError(e.message))
  }, [endpoint, loggedIn])

  const toggle = async () => {
    if (busy || saved === null) return
    setBusy(true); setError('')
    try {
      await apiFetch(endpoint, { method: saved ? 'DELETE' : 'PUT' })
      setSaved(!saved)
    } catch (e) { setError(e.message) }
    finally { setBusy(false) }
  }

  return <div className="shared-note-save-area">
    {loggedIn ? <button type="button" className="shared-note-save-button" aria-pressed={!!saved} onClick={toggle} disabled={busy || saved === null}>{saved ? '🔖 저장 해제' : '🔖 노트 저장하기'}</button> : <p><Link to="/login">로그인</Link>하면 이 노트를 저장할 수 있습니다.</p>}
    {error && <p className="error" role="alert">{error}</p>}
  </div>
}

function SharedNoteComments({ noteId }) {
  const [comments, setComments] = useState(null)
  const [content, setContent] = useState('')
  const { key: visit } = useLocation()   // 보고 있는 노트의 댓글 알림을 누르면 새로 읽는다
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const userId = Number(localStorage.getItem('userId'))
  const loggedIn = !!localStorage.getItem('token')
  const admin = isAdmin()
  const endpoint = `/api/shared-notes/${noteId}/comments`
  useEffect(() => { apiFetch(endpoint).then(setComments).catch(e => setError(e.message)) }, [endpoint, visit])

  const submit = async event => {
    event.preventDefault()
    if (!content.trim() || busy) return
    setBusy(true); setError('')
    try {
      const saved = await apiFetch(endpoint, { method: 'POST', body: JSON.stringify({ content: content.trim() }) })
      setComments(items => [...(items || []), saved])
      setContent('')
    } catch (e) { setError(e.message) }
    finally { setBusy(false) }
  }
  const remove = async commentId => {
    if (!window.confirm('이 댓글을 삭제할까요?')) return
    setError('')
    try {
      await apiFetch(`${endpoint}/${commentId}`, { method: 'DELETE' })
      setComments(items => items.filter(item => item.id !== commentId))
    } catch (e) { setError(e.message) }
  }

  return <section className="shared-note-discussion" aria-label="공유 노트 댓글">
    <h2>함께 나눈 생각 <span>{comments?.length ?? 0}</span></h2>
    {error && <p className="error" role="alert">{error}</p>}
    {comments === null ? <p className="shared-notes-loading">댓글을 불러오는 중...</p> : comments.length ? <ul className="shared-note-comments">{comments.map(comment => <li key={comment.id}>
      <div className="shared-note-comment-meta"><strong>{comment.author}</strong><time>{new Date(comment.createdAt).toLocaleString('ko-KR')}</time>{(admin || comment.authorId === userId) && <button type="button" onClick={() => remove(comment.id)}>삭제</button>}</div>
      <p>{comment.content}</p>
    </li>)}</ul> : <p className="shared-note-comment-empty">아직 댓글이 없습니다. 첫 생각을 남겨 보세요.</p>}
    {loggedIn ? <form className="shared-note-comment-form" onSubmit={submit}><label htmlFor="shared-note-comment-content">댓글 쓰기</label><textarea id="shared-note-comment-content" maxLength="1000" value={content} onChange={event => setContent(event.target.value)} placeholder="이 노트에서 배운 점이나 생각을 나눠 보세요" required /><button className="primary-button member-note-primary" type="submit" disabled={busy || !content.trim()}>{busy ? '등록 중...' : '댓글 등록'}</button></form> : <p className="shared-note-comment-login"><Link to="/login">로그인</Link>하면 댓글을 남길 수 있습니다.</p>}
  </section>
}
