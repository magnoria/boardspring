import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import PopularPosts from '../components/PopularPosts'
import { shortDate } from '../utils/post'



function PostListPage() {
  const [posts, setPosts] = useState([])
  const [notices, setNotices] = useState([])   // 맨 위에 고정할 공지 (관리자가 작성)
  const [message, setMessage] = useState('')
  const [searchType, setSearchType] = useState('author')
  const [keyword, setKeyword] = useState('')
  const [search, setSearch] = useState({ type: 'author', term: '' })

  //페이징 처리 추가
  const[page, setPage] = useState(0)
  const[totalPages, setTotalPages] = useState(0)

  const size = 10

  useEffect(() => {
    const fetchPosts = async () => {
      try {
        const params = new URLSearchParams({ page: String(page), size: String(size) })
        if (search.term) {
          params.set('searchType', search.type)
          params.set('keyword', search.term)
        }
        const data = await apiFetch(`/api/posts?${params}`)

        setPosts(data.content)
        setTotalPages(data.totalPages)
        setMessage('')
      } catch (error) {
        setMessage(error.message)
      }
    }

    fetchPosts()
  }, [page, search])

  // 공지는 페이지와 상관없이 한 번만 불러옴. 실패해도 게시글 목록은 보이게 조용히 넘김
  useEffect(() => {
    apiFetch('/api/notices').then(setNotices).catch(() => setNotices([]))
  }, [])


   const goFist = () => setPage(0)

   const goPrev = () => {
       if(page > 0){
           setPage(page - 1)
           }
       }

   const goNext = () => {
       if(page < totalPages - 1) {
           setPage(page + 1)
           }
       }

   const goLast = () => {
       if (totalPages > 0) setPage(totalPages - 1)
       }

  const submitSearch = (event) => {
    event.preventDefault()
    setPage(0)
    setSearch({ type: searchType, term: keyword.trim() })
  }

  const clearSearch = () => {
    setKeyword('')
    setPage(0)
    setSearch({ type: 'author', term: '' })
  }

  return (
    <div className="board-wrap">
      <h2>자유게시판</h2>

      <form className="post-search" onSubmit={submitSearch} role="search">
        <label htmlFor="post-search-type">검색 대상</label>
        <select id="post-search-type" value={searchType} onChange={(event) => setSearchType(event.target.value)}>
          <option value="author">작성자 이름</option>
          <option value="title">글 제목</option>
          <option value="content">글 내용</option>
        </select>
        <label className="post-search-input" htmlFor="post-search-keyword">검색어</label>
        <input id="post-search-keyword" type="search" value={keyword} onChange={(event) => setKeyword(event.target.value)} placeholder="검색어를 입력하세요" />
        <button type="submit">검색</button>
        {search.term && <button type="button" className="post-search-clear" onClick={clearSearch}>전체 보기</button>}
      </form>

      {message && <p className="error">{message}</p>}

      {!search.term && <PopularPosts />}

      <table className="board-table post-table">
        <thead>
          <tr>
            <th className="col-no">번호</th>
            <th>제목</th>
            <th className="col-writer">작성자</th>
            <th className="col-day">날짜</th>
            <th className="col-views">조회</th>
          </tr>
        </thead>

        <tbody>
          {/* 공지사항: DB 에서 불러와 맨 위에 고정 */}
          {!search.term && notices.map((n) => (
            <tr key={`notice-${n.id}`} className='notice-row'>
              <td className="cell-no">공지</td>
              <td className="title-cell">
                <Link to={`/notices/${n.id}`}>📌 {n.title}</Link>
              </td>
              <td className="cell-writer">{n.authorName}</td>
              <td className="cell-day">{shortDate(n.createdAt)}</td>
              <td className="cell-views" />
            </tr>
          ))}

          {/* 게시글*/}
          {posts.length === 0 ? (
            <tr>
              <td colSpan="5" className="empty">
                {search.term ? '검색 결과가 없습니다.' : '게시글이 없습니다.'}
              </td>
            </tr>
          ) : (
            posts.map((post) => (
              <tr key={post.id}>
                <td className="cell-no">{post.id}</td>
                <td className="title-cell">
                  <Link to={`/posts/${post.id}`}>{post.title}</Link>
                  {post.commentCount > 0 && <span className="comment-badge">[{post.commentCount}]</span>}
                  {post.reactionCount > 0 && <span className="reaction-badge" title="반응">❤️{post.reactionCount}</span>}
                </td>
                <td className='title-cell cell-writer'>{post.userName}</td>
                <td className="cell-day">{shortDate(post.createdAt)}</td>
                <td className="cell-views">{post.viewCount.toLocaleString()}</td>
              </tr>
            ))
          )}
        </tbody>
      </table>

      <div className="pagination">
        <button onClick={goFist} disabled={page === 0}>{'≪'}</button>
        <button onClick={goPrev} disabled={page === 0}>{'‹'}</button>
        {Array.from({ length : totalPages}, (_, index) => (
            <button
             key={index}
             onClick={() => setPage(index)}
             className={page === index ? 'active' : ''}>
             {index + 1}
            </button>
            ))}


        <button onClick={goNext} disabled={page >= totalPages - 1}>{'›'}</button>
        <button onClick={goLast} disabled={page >= totalPages - 1}>{'≫'}</button>
      </div>
    </div>
  )
}

export default PostListPage
