// 공지 화면에서 같이 쓰는 도구

// 지금 로그인한 사람이 관리자인가 (화면에서 버튼을 보일지 정할 때만 사용)
// ※ 진짜 권한 검사는 서버가 함: 버튼을 억지로 눌러도 ADMIN 토큰이 아니면 403
export const isAdmin = () => !!localStorage.getItem('token') && localStorage.getItem('role') === 'ADMIN'

// "2026-12-17T21:13:05.123" → "2026-12-17 21:13"
export const formatDate = (s) => (s ? s.slice(0, 16).replace('T', ' ') : '')
