import { useEffect, useState } from 'react'
import { apiFetch } from '../api/auth'
import { Link } from 'react-router-dom'

const endpoint = '/api/me/notes'
const blank = { title: '', topic: '', body: '', tags: [] }

export default function MemberNotesPage() {
  const [notes, setNotes] = useState([])
  const [selected, setSelected] = useState(null)
  const [draft, setDraft] = useState(null)
  const [search, setSearch] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  useEffect(() => { apiFetch(endpoint).then(setNotes).catch(e => setError(e.message)) }, [])
  const open = async id => {
    try { setSelected(await apiFetch(`${endpoint}/${id}`)); setDraft(null); setError('') }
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
      setNotes(items => [note, ...items.filter(item => item.id !== note.id)])
      setSelected(note); setDraft(null)
    } catch (e) { setError(e.message) }
    finally { setBusy(false) }
  }
  const remove = async () => {
    if (!selected || !window.confirm('이 노트를 삭제할까요?')) return
    try {
      await apiFetch(`${endpoint}/${selected.id}`, { method: 'DELETE' })
      setNotes(items => items.filter(item => item.id !== selected.id)); setSelected(null)
    } catch (e) { setError(e.message) }
  }
  const toggleSharing = async () => {
    if (!selected) return
    if (!selected.shared && !window.confirm('이 노트의 제목, 본문, 태그와 작성자 이름이 공유 게시판에 공개됩니다. 공유할까요?')) return
    try {
      const note = await apiFetch(`${endpoint}/${selected.id}/sharing`, { method: 'PUT', body: JSON.stringify({ shared: !selected.shared }) })
      setSelected(note)
      setNotes(items => items.map(item => item.id === note.id ? note : item))
      setError('')
    } catch (e) { setError(e.message) }
  }
  const visible = notes.filter(note => [note.title, note.topic, ...(note.tags || [])].join(' ').toLowerCase().includes(search.toLowerCase()))
  return <div className="member-notes">
    <header><div><h1>나의 학습노트</h1><p>기본은 비공개입니다. 원하는 노트만 공유할 수 있습니다.</p></div><button type="button" className="write-button" onClick={() => { setDraft({ ...blank }); setSelected(null) }}>새 노트</button></header>
    {error && <p className="error" role="alert">{error}</p>}
    <div className="member-notes-grid"><aside><input aria-label="노트 검색" placeholder="제목, 주제, 태그 검색" value={search} onChange={e => setSearch(e.target.value)} />
      {visible.length ? <ul>{visible.map(note => <li key={note.id}><button type="button" onClick={() => open(note.id)}>{note.title}<small>{note.topic} · {note.shared ? '공유 중' : '비공개'}</small></button></li>)}</ul> : <p>노트가 없습니다.</p>}</aside>
      <section>{draft ? <form onSubmit={save} className="form"><h2>{draft.id ? '노트 수정' : '새 노트'}</h2>
        <input required maxLength="120" aria-label="제목" placeholder="제목" value={draft.title} onChange={e => setDraft({ ...draft, title: e.target.value })} />
        <input required maxLength="60" aria-label="주제" placeholder="주제" value={draft.topic} onChange={e => setDraft({ ...draft, topic: e.target.value })} />
        <input aria-label="태그" placeholder="태그를 쉼표로 구분" value={Array.isArray(draft.tags) ? draft.tags.join(', ') : draft.tags} onChange={e => setDraft({ ...draft, tags: e.target.value })} />
        <textarea required maxLength="50000" aria-label="내용" placeholder="공부한 내용을 적어 보세요" value={draft.body} onChange={e => setDraft({ ...draft, body: e.target.value })} />
        <div className="member-notes-actions"><button type="submit" className="write-button" disabled={busy}>저장</button><button type="button" className="action-button secondary-button" onClick={() => setDraft(null)}>취소</button></div></form>
        : selected ? <article><p>{selected.topic} · {new Date(selected.updatedAt).toLocaleDateString('ko-KR')} · {selected.shared ? '공유 중' : '비공개'}</p><h2>{selected.title}</h2><p>{selected.tags.join(' · ')}</p><div className="member-note-body">{selected.body}</div><div><button type="button" onClick={() => setDraft({ ...selected })}>수정</button><button type="button" onClick={toggleSharing}>{selected.shared ? '공유 해제' : '공유 게시판에 올리기'}</button>{selected.shared && <Link to={`/shared-notes/${selected.id}`}>공유 글 보기</Link>}<button type="button" onClick={remove}>삭제</button></div></article>
          : <p>왼쪽에서 노트를 선택하거나 새 노트를 만드세요.</p>}</section></div>
  </div>
}
