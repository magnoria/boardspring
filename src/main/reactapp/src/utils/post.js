import { todayInKorea } from './meetup.js'

// 목록의 날짜: 오늘 쓴 글은 시각, 그 전은 날짜. 서버가 준 한국 시각 글자를 그대로 쓴다
export function shortDate(createdAt, today = todayInKorea()) {
    if (!createdAt) return '-'
    const date = createdAt.slice(0, 10)
    return date === today ? createdAt.slice(11, 16) : date.replaceAll('-', '.')
}

const VIEWED_KEY = 'boardspring:viewed-posts'

// 이 브라우저에서 오늘 처음 보는 글이면 true (조회수는 하루에 한 번만 올린다)
export function firstViewToday(postId, today = todayInKorea()) {
    try {
        const saved = JSON.parse(localStorage.getItem(VIEWED_KEY))
        const ids = saved?.date === today && Array.isArray(saved.ids) ? saved.ids : []
        if (ids.includes(String(postId))) return false
        localStorage.setItem(VIEWED_KEY, JSON.stringify({ date: today, ids: [...ids, String(postId)] }))
        return true
    } catch {
        return false   // 기록할 수 없으면 새로고침마다 오르지 않게 세지 않는다
    }
}

// 댓글 목록을 [{ 댓글, replies: [답글...] }] 로 묶는다 (서버는 쓴 순서대로 한 줄로 준다)
export function groupReplies(comments) {
    const threads = comments.filter(c => c.parentId == null).map(c => ({ ...c, replies: [] }))
    const byId = new Map(threads.map(t => [t.id, t]))
    for (const c of comments) if (c.parentId != null) byId.get(c.parentId)?.replies.push(c)
    return threads
}
