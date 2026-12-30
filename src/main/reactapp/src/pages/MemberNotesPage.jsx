import { useEffect, useRef, useState } from 'react'
import { apiFetch } from '../api/auth'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { clearDraft, readDraft, writeDraft } from './memberNoteDraft'
import { learningStatusLabel, learningStatuses } from './learningStatus'

const endpoint = '/api/me/notes'
const sharingLabel = note => note.shared ? '공유 중' : note.blockReason ? '관리자가 내림' : '비공개 노트'
const replaceNote = (items, note) => items.map(item => item.id === note.id ? note : item)
const blank = { title: '', topic: '', body: '', tags: [], learningStatus: 'IN_PROGRESS' }

export default function MemberNotesPage() {
  const [params] = useSearchParams()
  const linked = Number(params.get('note')) || null // 알림처럼 다른 화면에서 고른 노트
  const { key: visit } = useLocation()   // 같은 노트의 알림을 다시 눌러도 새로 읽는다
  const [notes, setNotes] = useState([])
  const [selected, setSelected] = useState(null)
  const [draft, setDraft] = useState(null)
  const [search, setSearch] = useState('')
  const [tag, setTag] = useState('')
  const [filtered, setFiltered] = useState(null)
  const [revision, setRevision] = useState(0)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [statusBusy, setStatusBusy] = useState(false)
  const userId = localStorage.getItem('userId')
  const [hasNewDraft, setHasNewDraft] = useState(() => !!readDraft(localStorage.getItem('userId')))
  useEffect(() => { apiFetch(endpoint).then(setNotes).catch(e => setError(e.message)) }, [])
  useEffect(() => {
    if (!linked) return
    let active = true
    apiFetch(`${endpoint}/${linked}`).then(note => {
      if (!active) return
      setSelected(note); setDraft(null); setError('')   // 쓰던 글은 임시 저장되어 있다
      setNotes(items => replaceNote(items, note)); setRevision(value => value + 1)
    }).catch(e => { if (active) setError(e.status === 404 ? '노트를 찾지 못했습니다.' : e.message) })
    return () => { active = false }
  }, [linked, visit])
  // 휴대폰에서는 목록이 위에 있으므로, 넘어온 노트가 보이게 한 번 내려 준다
  const paper = useRef(null)
  const linkedShown = !!linked && selected?.id === linked && notes.length > 0
  useEffect(() => { if (linkedShown) paper.current?.scrollIntoView({ block: 'start' }) }, [linkedShown, visit])
  useEffect(() => {
    if (!search.trim() && !tag) return
    let active = true
    const timer = setTimeout(() => {
      const params = new URLSearchParams({ q: search.trim(), tag })
      apiFetch(`${endpoint}?${params}`).then(items => { if (active) setFiltered(items) }).catch(e => { if (active) setError(e.message) })
    }, 250)
    return () => { active = false; clearTimeout(timer) }
  }, [search, tag, revision])
  useEffect(() => {
    if (draft) {
      writeDraft(userId, draft)
      if (!draft.id) setHasNewDraft(true)
    }
  }, [draft, userId])
  const startNew = () => { setDraft(readDraft(userId) || { ...blank }); setSelected(null) }
  const startEdit = () => setDraft(readDraft(userId, selected.id) || { ...selected })
  const cancelDraft = () => {
    clearDraft(userId, draft?.id)
    if (!draft?.id) setHasNewDraft(false)
    setDraft(null)
  }
  const open = async id => {
    try {
      const note = await apiFetch(`${endpoint}/${id}`)
      setSelected(note); setDraft(null); setError('')
      setNotes(items => replaceNote(items, note)); setRevision(value => value + 1)
    }
    catch (e) { setError(e.message) }
  }
  const save = async event => {
    event.preventDefault()
    if (busy) return
    setBusy(true); setError('')
    try {
      const note = await apiFetch(draft.id ? `${endpoint}/${draft.id}` : endpoint, {
        method: draft.id ? 'PUT' : 'POST',
        body: JSON.stringify({ ...draft, tags: typeof draft.tags === 'string' ? draft.tags.split(',').map(tag => tag.trim()).filter(Boolean) : draft.tags }),
      })
      clearDraft(userId, draft.id)
      if (!draft.id) setHasNewDraft(false)
      setNotes(items => [note, ...items.filter(item => item.id !== note.id)])
      setRevision(value => value + 1)
      setSelected(note); setDraft(null)
    } catch (e) { setError(e.message) }
    finally { setBusy(false) }
  }
  const remove = async () => {
    if (!selected || !window.confirm('이 노트를 삭제할까요?')) return
    try {
      await apiFetch(`${endpoint}/${selected.id}`, { method: 'DELETE' })
      setNotes(items => items.filter(item => item.id !== selected.id)); setSelected(null)
      setRevision(value => value + 1)
    } catch (e) { setError(e.message) }
  }
  const toggleSharing = async () => {
    if (!selected) return
    if (!selected.shared && !window.confirm('이 노트의 제목, 본문, 태그와 작성자 이름이 공유 게시판에 공개됩니다. 공유할까요?')) return
    try {
      const note = await apiFetch(`${endpoint}/${selected.id}/sharing`, { method: 'PUT', body: JSON.stringify({ shared: !selected.shared }) })
      setSelected(note)
      setNotes(items => items.map(item => item.id === note.id ? note : item))
      setRevision(value => value + 1)
      setError('')
    } catch (e) {
      if (e.status === 409) await open(selected.id)   // 그사이 관리자가 내렸으면 화면도 맞춘다
      setError(e.message)
    }
  }
  const changeStatus = async event => {
    if (!selected || statusBusy) return
    setStatusBusy(true); setError('')
    try {
      const note = await apiFetch(`${endpoint}/${selected.id}/status`, { method: 'PUT', body: JSON.stringify({ learningStatus: event.target.value }) })
      setSelected(note)
      setNotes(items => items.map(item => item.id === note.id ? note : item))
      setRevision(value => value + 1)
    } catch (e) { setError(e.message) }
    finally { setStatusBusy(false) }
  }
  const tags = [...new Set(notes.flatMap(note => note.tags || []))].sort((a, b) => a.localeCompare(b, 'ko'))
  const filtering = !!search.trim() || !!tag
  const visible = filtering ? (filtered || []) : notes
  return <div className="member-notes shared-notes-page">
    <header className="member-notes-hero"><div><span className="shared-notes-kicker">MY NOTEBOOK</span><h1>나의 학습노트</h1><p>공부한 내용을 차곡차곡 정리하세요. 노트는 기본 비공개입니다.</p></div><button type="button" className="primary-button member-note-primary member-note-save member-note-new" onClick={startNew}><span aria-hidden="true">✎</span>{hasNewDraft ? '임시 노트 이어쓰기' : '새 노트 쓰기'}</button></header>
    {error && <p className="error" role="alert">{error}</p>}
    <div className="member-notes-grid"><aside className="member-notes-shelf"><label className="shared-notes-search"><span aria-hidden="true">⌕</span><input aria-label="노트 검색" placeholder="제목, 주제, 본문, 태그 검색" value={search} onChange={e => { setSearch(e.target.value); setFiltered(null) }} /></label>
      <label className="note-tag-filter">태그 필터<select aria-label="태그 필터" value={tag} onChange={e => { setTag(e.target.value); setFiltered(null) }}><option value="">모든 태그</option>{tags.map(value => <option key={value} value={value}>#{value}</option>)}</select></label>
      {filtering && filtered === null ? <p>노트를 찾는 중...</p> : visible.length ? <ul className="member-note-shelf">{visible.map(note => <li key={note.id}><button className="member-note-item" type="button" onClick={() => open(note.id)}><span className="member-note-shelf-topic">{note.topic}</span><strong>{note.title}</strong><span className="learning-status-badge" data-status={note.learningStatus}>{learningStatusLabel(note.learningStatus)}</span><small>{sharingLabel(note)}</small></button></li>)}</ul> : <p>{filtering ? '검색 결과가 없습니다.' : '노트가 없습니다.'}</p>}</aside>
      <section className="member-notes-paper" ref={paper}>{draft ? <form onSubmit={save} className="member-note-editor"><span className="shared-notes-kicker">{draft.id ? 'EDIT NOTE' : 'NEW NOTE'}</span><h2>{draft.id ? '노트 수정' : '새 노트 쓰기'}</h2><p className="member-note-draft-hint">작성 내용은 이 브라우저에 자동으로 임시 저장됩니다. 저장하거나 취소하면 임시 내용이 지워집니다.</p>
        <label>제목<input required maxLength="120" aria-label="제목" placeholder="어떤 내용을 공부했나요?" value={draft.title} onChange={e => setDraft({ ...draft, title: e.target.value })} /></label>
        <label>주제<input required maxLength="60" aria-label="주제" placeholder="예: Java, 데이터베이스" value={draft.topic} onChange={e => setDraft({ ...draft, topic: e.target.value })} /></label>
        <label>학습 상태<select aria-label="학습 상태" value={draft.learningStatus || 'IN_PROGRESS'} onChange={e => setDraft({ ...draft, learningStatus: e.target.value })}>{learningStatuses.map(status => <option key={status.value} value={status.value}>{status.label}</option>)}</select></label>
        <label>태그<input aria-label="태그" placeholder="쉼표로 구분해 입력" value={Array.isArray(draft.tags) ? draft.tags.join(', ') : draft.tags} onChange={e => setDraft({ ...draft, tags: e.target.value })} /></label>
        <label>공부 내용<textarea required maxLength="50000" aria-label="내용" placeholder="오늘 공부한 내용을 자유롭게 적어 보세요" value={draft.body} onChange={e => setDraft({ ...draft, body: e.target.value })} /></label>
        <div className="member-notes-actions"><button type="submit" className="primary-button member-note-primary member-note-save" disabled={busy}><span aria-hidden="true">{busy ? '◌' : '✦'}</span>{busy ? '노트 저장 중...' : '노트 저장'}</button><button type="button" className="secondary-button member-note-secondary" onClick={cancelDraft}>취소</button></div></form>
        : selected ? <article className="member-note-reading"><div className="shared-note-meta"><span>{selected.topic}</span><span>{sharingLabel(selected)}</span><time>{new Date(selected.updatedAt).toLocaleDateString('ko-KR')}</time></div><h2>{selected.title}</h2>{selected.blockReason && <p className="member-note-blocked"><strong>관리자가 이 노트를 공유 게시판에서 내렸습니다.</strong> 이유: {selected.blockReason}<br />노트는 그대로 남아 있고 고칠 수 있습니다. 관리자가 다시 허용하면 공유할 수 있습니다.</p>}<div className="shared-note-tags">{selected.tags.map(tag => <span key={tag}>#{tag}</span>)}</div><label className="member-note-status-control">학습 상태<select aria-label="학습 상태 변경" value={selected.learningStatus || 'IN_PROGRESS'} onChange={changeStatus} disabled={statusBusy}>{learningStatuses.map(status => <option key={status.value} value={status.value}>{status.label}</option>)}</select></label><div className="member-note-body">{selected.body}</div><div className="member-notes-actions member-note-reading-actions"><button type="button" className="member-note-action member-note-action-edit" onClick={startEdit}>{readDraft(userId, selected.id) ? '수정 이어쓰기' : '수정'}</button>{!selected.blockReason && <button type="button" className={`member-note-action ${selected.shared ? 'member-note-action-unshare' : 'member-note-action-share'}`} onClick={toggleSharing}>{selected.shared ? '공유 해제' : '공유 게시판에 올리기'}</button>}{selected.shared && <Link className="member-note-action member-note-action-view" to={`/shared-notes/${selected.id}`}>공유 글 보기</Link>}<button type="button" className="member-note-action member-note-action-delete" onClick={remove}>삭제</button></div></article>
          : <p>왼쪽에서 노트를 선택하거나 새 노트를 만드세요.</p>}</section></div>
  </div>
}
