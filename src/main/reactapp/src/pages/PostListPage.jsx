import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'

function PostListPage() {
  const [posts, setPosts] = useState([])
  const [message, setMessage] = useState('')
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(1)

  useEffect(() => {
    const fetchPosts = async () => {
      try {
        setMessage('')

        const data = await apiFetch(`/api/posts?page=${page}&size=10`)

        // 백엔드가 배열로 응답하는 경우
        if (Array.isArray(data)) {
          setPosts(data)
          setTotalPages(1)
          return
        }

        // 백엔드가 Page 객체로 응답하는 경우
        setPosts(data.content ?? [])
        setTotalPages(data.totalPages ?? 1)
      } catch (error) {
        setMessage(error.message)
        setPosts([])
        setTotalPages(1)
      }
    }

    fetchPosts()
  }, [page])

  const handlePrev = () => {
    if (page > 0) {
      setPage(page - 1)
    }
  }

  const handleNext = () => {
    if (page < totalPages - 1) {
      setPage(page + 1)
    }
  }

  return (
    <div className="board-wrap">
      <h2>자유게시판</h2>

      {message && <p className="error">{message}</p>}

      <table className="board-table">
        <thead>
          <tr>
            <th className="col-no">번호</th>
            <th>제목</th>
            <th className="col-writer">작성자</th>
          </tr>
        </thead>

        <tbody>
          {posts.length === 0 ? (
            <tr>
              <td colSpan="3" className="empty">
                게시글이 없습니다.
              </td>
            </tr>
          ) : (
            posts.map((post) => (
              <tr key={post.id}>
                <td>{post.id}</td>
                <td className="title-cell">
                  <Link to={`/posts/${post.id}`}>{post.title}</Link>
                </td>
                <td className="title-cell">{post.userName}</td>
              </tr>
            ))
          )}
        </tbody>
      </table>

      <div className="pagination">
        <button
          onClick={() => setPage(0)}
          disabled={page === 0}
        >
          {'≪'}
        </button>

        <button
          onClick={handlePrev}
          disabled={page === 0}
        >
          {'‹'}
        </button>

        {Array.from({ length: totalPages }, (_, index) => (
          <button
            key={index}
            className={page === index ? 'active' : ''}
            onClick={() => setPage(index)}
          >
            {index + 1}
          </button>
        ))}

        <button
          onClick={handleNext}
          disabled={page >= totalPages - 1}
        >
          {'›'}
        </button>

        <button
          onClick={() => setPage(totalPages - 1)}
          disabled={page >= totalPages - 1}
        >
          {'≫'}
        </button>
      </div>
    </div>
  )
}

export default PostListPage