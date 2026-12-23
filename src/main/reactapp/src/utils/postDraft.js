// 글 임시저장: 이 브라우저에, 회원과 글마다 따로 보관한다
export function postDraftKey(userId, postId = 'new') {
    return userId ? `boardspring:post-draft:${userId}:${postId}` : null
}

export function readPostDraft(key) {
    if (!key) return null
    try {
        const saved = JSON.parse(localStorage.getItem(key))
        return saved && typeof saved.title === 'string' && typeof saved.content === 'string' ? saved : null
    } catch { return null }
}

// 저장했으면 true. 저장 공간이 없으면 false → 화면은 예전처럼 나가기 전에 물어본다
export function writePostDraft(key, draft) {
    if (!key) return false
    try {
        localStorage.setItem(key, JSON.stringify(draft))
        return true
    } catch { return false }
}

export function clearPostDraft(key) {
    if (!key) return
    try { localStorage.removeItem(key) } catch { /* 저장소를 못 쓰는 브라우저 */ }
}
