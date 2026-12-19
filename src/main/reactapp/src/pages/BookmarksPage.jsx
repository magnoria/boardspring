import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'

export default function BookmarksPage() {
  const [bookmarks, setBookmarks] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => { apiFetch('/api/me/bookmarks').then(setBookmarks).catch(e => setError(e.message)) }, [])
  const remove = async postId => {
    try {
      await apiFetch(`/api/me/bookmarks/${postId}`, { method: 'DELETE' })
      setBookmarks(items => items.filter(item => item.postId !== postId))
    } catch (e) { setError(e.message) }
  }
  if (error) return <p className="error">{error}</p>
  if (!bookmarks) return <p>북마크를 불러오는 중...</p>
  return <div className="member-page"><h1>북마크</h1>
    {bookmarks.length ? <ul>{bookmarks.map(item => <li key={item.postId}><Link to={`/posts/${item.postId}`}>{item.title}</Link><button type="button" onClick={() => remove(item.postId)}>저장 해제</button></li>)}</ul> : <p>저장한 글이 없습니다. 글에서 북마크 버튼을 눌러 보세요.</p>}
  </div>
}
