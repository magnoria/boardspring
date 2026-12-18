import { useEffect, useState } from "react";
import { useParams , useNavigate, Link } from "react-router-dom";
import { apiFetch } from "../api/auth";
import LinkifiedText from "../components/LinkifiedText";
import CommentSection from "../components/CommentSection";
import ReactionBar from "../components/ReactionBar";


function PostDetailPage(){
    const { id } = useParams();
    const  navigate = useNavigate();

    const [post, setPost] = useState(null);
    const [message, setMessage] = useState('');
    
    const loginUserId = Number(localStorage.getItem('userId'));

    useEffect(() => {
        const fetchPost = async () => {
            try {
                const data = await apiFetch(`/api/posts/${id}`);
                setPost(data);
            } catch (error) {
                setMessage(error.message);
            }
        };
        fetchPost();
    }, [id])

    const handleDelete = async () => {
        const ok = confirm('정말 삭제하시겠습니까?');
        if (!ok) return;

        try {
            await apiFetch(`/api/posts/${id}`, {
                method: 'DELETE'
            });
            alert('삭제되었습니다.');
            navigate('/');
        } catch (error) {
            setMessage(error.message);
        }
    }

    if (message) {
        return <p className="error">{message}</p>;
    }

    if (!post) {
        return <p>불러오는 중...</p>;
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
  <p className="post-content"><LinkifiedText text={post.content} /></p>

  <ReactionBar postId={post.id} />

  <div className="button-group">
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