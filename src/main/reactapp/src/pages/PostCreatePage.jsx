import { Link, useNavigate } from "react-router-dom";
import { apiFetch } from "../api/auth";
import PostEditor from "../components/PostEditor";
import { postDraftKey } from "../utils/postDraft";

// 글 작성 (/posts/new)
function PostCreatePage(){
    const navigate = useNavigate();

    // 로그인 안 했으면 폼 대신 안내 (서버도 토큰 없으면 403 으로 막음)
    if (!localStorage.getItem('token')) {
        return (
            <div className="board-wrap">
                <p className="error">글을 쓰려면 로그인이 필요합니다.</p>
                <Link to="/login" className="write-button">🔑 로그인하러 가기</Link>
            </div>
        );
    }

    const handleSubmit = async (form) => {
        try {
            const saved = await apiFetch('/api/posts', {
                method: 'POST',
                body: JSON.stringify(form),
            });
            navigate(saved?.id ? `/posts/${saved.id}` : '/');
        } catch (error) {
            // 토큰이 만료됐거나 잘못됐을 때
            if (error.status === 401 || error.status === 403) {
                throw new Error('로그인이 만료되었습니다. 다시 로그인해 주세요.');
            }
            throw error;
        }
    }

    return (
        <PostEditor
            kicker="📋 자유게시판"
            heading="새 글 쓰기"
            contentMax={20000}
            draftKey={postDraftKey(localStorage.getItem('userId'))}
            submitLabel="등록"
            onSubmit={handleSubmit}
            onCancel={() => navigate(-1)}
        />
    )
}

export default PostCreatePage
