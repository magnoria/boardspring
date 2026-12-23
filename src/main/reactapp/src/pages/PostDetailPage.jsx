import { useEffect, useState } from "react";
import { useParams , useLocation, useNavigate, Link } from "react-router-dom";
import { apiFetch } from "../api/auth";
import LinkifiedText from "../components/LinkifiedText";
import CommentSection from "../components/CommentSection";
import ReactionBar from "../components/ReactionBar";
import { firstViewToday } from "../utils/post";
import { clearPostDraft, postDraftKey } from "../utils/postDraft";


// 글이 바뀌면 쓰던 댓글·오류가 다음 글로 넘어가지 않게 새로 시작한다
function PostDetailPage(){
    const { id } = useParams();
    return <PostDetail key={id} id={id} />
}

function PostDetail({ id }){
    const { key: visit } = useLocation();   // 같은 글을 다시 열어도(알림 클릭) 값이 바뀐다
    const  navigate = useNavigate();

    const [post, setPost] = useState(null);
    const [message, setMessage] = useState('');
    const [views, setViews] = useState(0);   // 방금 올린 조회수 (글보다 늦게 와도 맞게 보이도록 따로 둔다)
    const [bookmarked, setBookmarked] = useState(false);
    const [bookmarkBusy, setBookmarkBusy] = useState(false);
    
    const loginUserId = Number(localStorage.getItem('userId'));

    useEffect(() => {
        const fetchPost = async () => {
            try {
                const data = await apiFetch(`/api/posts/${id}`);
                setPost(data);
                setMessage('');
            } catch (error) {
                setMessage(error.message);
            }
        };
        fetchPost();
    }, [id, visit])

    useEffect(() => {
        if (!firstViewToday(id)) return
        apiFetch(`/api/posts/${id}/views`, { method: 'POST' }).then(data => setViews(data.viewCount)).catch(() => {})
    }, [id])

    useEffect(() => {
        if (!localStorage.getItem('token')) return
        apiFetch(`/api/me/bookmarks/${id}`).then(setBookmarked).catch(() => {})
    }, [id])

    const toggleBookmark = async () => {
        if (bookmarkBusy) return
        setBookmarkBusy(true)
        try {
            await apiFetch(`/api/me/bookmarks/${id}`, { method: bookmarked ? 'DELETE' : 'PUT' })
            setBookmarked(!bookmarked)
            setMessage('')
        } catch (error) { setMessage(error.message) }
        finally { setBookmarkBusy(false) }
    }

    const handleDelete = async () => {
        const ok = confirm('정말 삭제하시겠습니까?');
        if (!ok) return;

        try {
            await apiFetch(`/api/posts/${id}`, {
                method: 'DELETE'
            });
            clearPostDraft(postDraftKey(loginUserId, id));
            alert('삭제되었습니다.');
            navigate('/');
        } catch (error) {
            setMessage(error.message);
        }
    }

    // 글이 이미 보이면 오류가 나도 화면을 바꾸지 않는다 (쓰던 댓글이 사라지지 않게)
    if (!post) {
        return message ? <p className="error">{message}</p> : <p>불러오는 중...</p>;
    }
    console.log('전체 응답:', post)
  
    const isOwner = post?.userId != null && Number(post.userId) === loginUserId;
    console.log(post.userId)
    console.log(loginUserId)
    // console.log('all keys check:', {
    // userId: localStorage.getItem('userId'),
    // id: localStorage.getItem('id'),
    // userID: localStorage.getItem('userID'),
    // email: localStorage.getItem('email'),
    // userName: localStorage.getItem('userName'),
    // })

    return (
      <>
       <div className="post-item">
  <h1 >{post.title}</h1>
  <p className="post-meta">
    {post.userName}
    {post.createdAt && ` · ${post.createdAt.slice(0, 16).replace('T', ' ')}`}
    {` · 조회 ${Math.max(post.viewCount, views).toLocaleString()}`}
  </p>
  <p className="post-content"><LinkifiedText text={post.content} /></p>

  <ReactionBar postId={post.id} />

  {message && <p className="error" role="alert">{message}</p>}

  <div className="button-group">
    {localStorage.getItem('token') && <button type="button" className="action-button secondary-button" onClick={toggleBookmark} disabled={bookmarkBusy} aria-pressed={bookmarked}>{bookmarked ? '🔖 북마크 해제' : '🔖 북마크 저장'}</button>}
    <Link to="/" className="action-button secondary-button">
      목록
    </Link>

    {isOwner && (
      <Link
        to={`/posts/${post.id}/edit`}
        className="action-button secondary-button"
      >
        수정
      </Link>
    )}

    {/* 관리자는 다른 사람 글도 삭제 가능 (서버도 같은 규칙) */}
    {(isOwner || localStorage.getItem('role') === 'ADMIN') && (
      <button onClick={handleDelete} className="write-button">
        삭제
      </button>
    )}
  </div>
</div>
      <CommentSection postId={post.id} />
      </>
  )

}

export default PostDetailPage
