const LABELS = {
    POST_COMMENT: ['💬', actor => `${actor}님이 내 글에 댓글을 남겼습니다.`],
    COMMENT_REPLY: ['↩️', actor => `${actor}님이 내 댓글에 답글을 남겼습니다.`],
    SHARED_NOTE_COMMENT: ['📚', actor => `${actor}님이 내 공유 노트에 댓글을 남겼습니다.`],
    SHARED_NOTE_TAKEN_DOWN: ['🚧', () => '관리자가 내 공유 노트를 내렸습니다.'],
    SHARED_NOTE_ALLOWED: ['🔓', () => '이 노트를 다시 공유할 수 있습니다.'],
    MEETUP_CREATED: ['📅', actor => `${actor}님이 새 일정을 올렸습니다.`],
    MEETUP_CHANGED: ['🔄', () => '일정의 날짜·시간이나 장소가 바뀌었습니다.'],
    MEETUP_CANCELED: ['🚫', () => '일정이 취소되었습니다.'],
    MEETUP_REMINDER: ['⏰', () => '하루 전 알림입니다.'],
    ADMIN_MESSAGE: ['📣', () => '관리자가 보낸 알림입니다.'],
    SIGNUP_REQUEST: ['🙋', actor => `${actor}님이 가입을 신청했습니다. 승인하거나 거절해 주세요.`],
}

// 서버에 새 종류가 먼저 생겨도 화면이 깨지지 않게 기본 문구를 둔다
export function describeNotification({ type, actorName }) {
    const [icon, text] = LABELS[type] ?? ['🔔', () => '새 알림이 있습니다.']
    return { icon, text: text(actorName) }
}

export function timeAgo(iso, now = Date.now()) {
    const minutes = Math.floor((now - Date.parse(iso)) / 60000)
    if (minutes < 1) return '방금'
    if (minutes < 60) return `${minutes}분 전`
    if (minutes < 60 * 24) return `${Math.floor(minutes / 60)}시간 전`
    if (minutes < 60 * 24 * 7) return `${Math.floor(minutes / 60 / 24)}일 전`
    return new Intl.DateTimeFormat('ko-KR', { month: 'long', day: 'numeric', timeZone: 'Asia/Seoul' }).format(new Date(iso))
}
