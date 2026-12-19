import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'

export default function SharedNotesPage() {
  const { id } = useParams()
  const [notes, setNotes] = useState(null)
  const [detail, setDetail] = useState(null)
  const [search, setSearch] = useState('')
  const [error, setError] = useState('')
  useEffect(() => {
    if (id) apiFetch(`/api/shared-notes/${id}`).then(setDetail).catch(e => setError(e.status === 404 ? '공유가 해제되었거나 없는 노트입니다.' : e.message))
    else apiFetch('/api/shared-notes').then(setNotes).catch(e => setError(e.message))
  }, [id])
  if (error) return <div className="member-page"><p className="error">{error}</p><Link to="/shared-notes">공유 노트 목록</Link></div>
  if (id) return <div className="member-page"><Link to="/shared-notes">← 공유 노트 목록</Link>{detail ? <article><p>{detail.topic} · {detail.author}</p><h1>{detail.title}</h1><p>{detail.tags.join(' · ')}</p><div className="member-note-body">{detail.body}</div></article> : <p>노트를 불러오는 중...</p>}</div>
  const visible = notes?.filter(note => [note.title, note.topic, note.author, ...note.tags].join(' ').toLowerCase().includes(search.toLowerCase()))
  return <div className="member-page"><h1>함께 보는 학습노트</h1><p>회원이 직접 공유한 공부 기록입니다.</p><input aria-label="공유 노트 검색" placeholder="제목, 주제, 작성자 검색" value={search} onChange={e => setSearch(e.target.value)} />
    {notes ? visible.length ? <ul>{visible.map(note => <li key={note.id}><Link to={`/shared-notes/${note.id}`}>{note.title}</Link><small> {note.topic} · {note.author}</small></li>)}</ul> : <p>공유된 노트가 없습니다.</p> : <p>노트를 불러오는 중...</p>}</div>
}
