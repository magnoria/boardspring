import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { apiFetch } from "../api/auth";

// 게시판 위 "인기글": 최근 7일 동안 반응을 많이 받은 글 5개. 없으면 상자 자체를 숨김
function PopularPosts() {
    const [posts, setPosts] = useState([])

    useEffect(() => {
        apiFetch('/api/posts/popular?days=7&limit=5').then(setPosts).catch(() => setPosts([]))
    }, [])

    if (posts.length === 0) return null

    return (
        <section className="popular">
            <h3 className="popular-title">🔥 인기글 <span className="popular-sub">최근 7일 반응 순</span></h3>
            <ol className="popular-list">
                {posts.map((p, i) => (
                    <li key={p.id} className="popular-item">
                        <span className="popular-rank">{i + 1}</span>
                        <Link to={`/posts/${p.id}`} className="popular-link">{p.title}</Link>
                        <span className="popular-meta">
                            <span title="반응">❤️ {p.reactionCount}</span>
                            {p.commentCount > 0 && <span title="댓글">💬 {p.commentCount}</span>}
                            <span className="popular-writer">{p.userName}</span>
                        </span>
                    </li>
                ))}
            </ol>
        </section>
    )
}

export default PopularPosts
