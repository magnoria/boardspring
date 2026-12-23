import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import PostEditor from '../components/PostEditor'
import { postDraftKey } from '../utils/postDraft'

// 글 수정 (/posts/:id/edit) — 원래 글을 불러온 뒤 폼을 보여 줌
function PostEditPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [post, setPost] = useState(null)
  const [message, setMessage] = useState('')

  useEffect(() => {
    apiFetch(`/api/posts/${id}`).then(setPost).catch((error) => setMessage(error.message))
  }, [id])

  const handleSubmit = async (form) => {
    await apiFetch(`/api/posts/${id}`, {
      method: 'PUT',
      body: JSON.stringify(form),
    })
    navigate(`/posts/${id}`)
  }

  if (message) return <p className="error">{message}</p>
  if (!post) return <p>불러오는 중...</p>

  return (
    <PostEditor
      kicker="📋 자유게시판"
      heading="글 수정"
      initial={post}
      contentMax={20000}
      draftKey={postDraftKey(localStorage.getItem('userId'), id)}
      submitLabel="수정"
      onSubmit={handleSubmit}
      onCancel={() => navigate(`/posts/${id}`)}
    />
  )
}

export default PostEditPage
