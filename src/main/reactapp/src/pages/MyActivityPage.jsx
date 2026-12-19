import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import './MyActivityPage.css'

const reactionLabels = { LIKE: '👍 좋아요', LOVE: '❤️ 최고예요', LAUGH: '😂 웃겨요', WOW: '😮 놀라워요', SAD: '😢 슬퍼요' }

function ActivitySection({ icon, title, count, empty, children }) {
  return <section className="my-activity-section">
    <div className="my-activity-section-head"><h2><span aria-hidden="true">{icon}</span> {title}</h2><span className="my-activity-count">{count}개</span></div>
    {count ? <ul className="my-activity-list">{children}</ul> : <p className="my-activity-empty">{empty}</p>}
  </section>
}

export default function MyActivityPage() {
  const [activity, setActivity] = useState(null)
  const [error, setError] = useState('')
  useEffect(() => { apiFetch('/api/me/activity').then(setActivity).catch(e => setError(e.message)) }, [])
  if (error) return <p className="error" role="alert">{error}</p>
  if (!activity) return <p className="my-activity-loading">내 활동을 불러오는 중...</p>

  return <div className="my-activity-page">
    <header className="my-activity-hero">
      <p className="my-activity-eyebrow">MY ACTIVITY</p>
      <h1>내 활동</h1>
      <p>작성한 글과 댓글, 남긴 반응을 한곳에서 다시 확인하세요.</p>
      <div className="my-activity-stats" aria-label="활동 요약">
        <span><strong>{activity.posts.length}</strong> 작성한 글</span>
        <span><strong>{activity.comments.length}</strong> 댓글</span>
        <span><strong>{activity.reactions.length}</strong> 반응</span>
      </div>
    </header>
    <div className="my-activity-grid">
      <ActivitySection icon="✏️" title="내가 쓴 글" count={activity.posts.length} empty="작성한 글이 없습니다.">
        {activity.posts.map(post => <li key={post.id}><Link to={`/posts/${post.id}`}>{post.title}<span aria-hidden="true">↗</span></Link></li>)}
      </ActivitySection>
      <ActivitySection icon="💬" title="내 댓글" count={activity.comments.length} empty="작성한 댓글이 없습니다.">
        {activity.comments.map(comment => <li key={comment.id}><Link to={`/posts/${comment.postId}`}>{comment.postTitle}<span aria-hidden="true">↗</span></Link><p>{comment.content}</p></li>)}
      </ActivitySection>
      <ActivitySection icon="✨" title="내 반응" count={activity.reactions.length} empty="남긴 반응이 없습니다.">
        {activity.reactions.map(reaction => <li key={reaction.postId}><Link to={`/posts/${reaction.postId}`}>{reaction.postTitle}<span aria-hidden="true">↗</span></Link><small>{reactionLabels[reaction.type] || reaction.type}</small></li>)}
      </ActivitySection>
    </div>
  </div>
}
