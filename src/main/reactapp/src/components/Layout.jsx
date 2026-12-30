import { useEffect, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import Banner from "./Banner";
import NotificationBell from "./NotificationBell";
import InstallAppButton from "./InstallAppButton";
import { PushMenuButton, PushPrompt } from "./PushControl";
import { initializeTokenRefresh, isDemoAccount, logout } from "../api/auth";
import { recheckPush, syncPush, turnOffPush } from "../utils/push";
import { rememberAfterLogin, takeAfterLogin } from "../utils/afterLogin";

// 화면 전체 틀: 왼쪽 메뉴바(sidebar) + 오른쪽 본문(main)
//  - PC: 메뉴바가 왼쪽에 고정
//  - 휴대폰(768px 이하): 위쪽 막대 + ☰ 버튼을 누르면 메뉴가 열림
function Layout({ children }){
    const navigate = useNavigate();
    const location = useLocation();
    const [menuOpenPath, setMenuOpenPath] = useState(null);
    const menuOpen = menuOpenPath === location.pathname;
    const [loginSuccess, setLoginSuccess] = useState(() => {
        const shouldShow = sessionStorage.getItem('loginSuccessBanner') === 'true'
        if (shouldShow) sessionStorage.removeItem('loginSuccessBanner')
        return shouldShow
    })

    const token = localStorage.getItem('token')
    const userName = localStorage.getItem('userName')
    const isAdmin = localStorage.getItem('role') === 'ADMIN'

    useEffect(() => {
        if (!loginSuccess) return
        const timer = window.setTimeout(() => setLoginSuccess(false), 5000)
        return () => window.clearTimeout(timer)
    }, [loginSuccess])

    useEffect(() => {
        const cleanup = initializeTokenRefresh()
        // 로그인 만료(갱신 실패) → 로그인 화면으로. 안내 문구는 LoginPage 가 보여 준다
        const onExpired = () => navigate('/login', { replace: true })
        window.addEventListener('boardspring:session-expired', onExpired)
        return () => {
            cleanup()
            window.removeEventListener('boardspring:session-expired', onExpired)
        }
    }, [navigate])

    // 로그인한 회원이 바뀔 때마다 이 기기의 휴대폰 알림 상태를 맞춘다
    const userId = localStorage.getItem('userId')
    useEffect(() => { syncPush() }, [userId])
    useEffect(() => {
        const onVisible = () => { if (document.visibilityState === 'visible') recheckPush() }
        document.addEventListener('visibilitychange', onVisible)
        return () => document.removeEventListener('visibilitychange', onVisible)
    }, [])

    // 로그인하지 않은 채 휴대폰 알림을 눌렀으면, 로그인한 뒤 그 화면으로 간다
    useEffect(() => {
        if (token || !new URLSearchParams(location.search).has('notification')) return
        rememberAfterLogin(location.pathname + location.search)
        navigate('/login', { replace: true })
    }, [token, location.pathname, location.search, navigate])

    // 휴대폰 알림(서비스 워커)이 보내는 신호: 알림 종 새로 고치기, 누른 알림의 화면으로 이동
    useEffect(() => {
        const worker = navigator.serviceWorker
        const onMessage = ({ data }) => {
            if (data?.type === 'notifications-changed') window.dispatchEvent(new CustomEvent('boardspring:notifications-changed'))
            if (data?.type === 'open') navigate(data.target)
        }
        worker?.addEventListener('message', onMessage)
        return () => worker?.removeEventListener('message', onMessage)
    }, [navigate])

    // 서버 응답을 기다리지 않고 바로 이동한다. 서버 처리가 실패하면 LoginPage 가 안내한다
    const handleLogout = () => {
        logout()
        turnOffPush().catch(() => {})   // 로그아웃한 기기에는 알림이 오지 않게. 실패하면 다음에 열 때 다시 끈다
        takeAfterLogin()
        navigate('/login')
    }

    // NavLink: 지금 주소와 같은 메뉴에 자동으로 active 클래스를 붙여 줌 (현재 위치 강조)
    const linkClass = ({ isActive }) => 'side-link' + (isActive ? ' active' : '')

    return (
    <div className="layout">
      <aside className={'sidebar' + (menuOpen ? ' open' : '')}>
        <div className="sidebar-top">
          <Link to="/" className="brand">magnoria 게시판</Link>
          <div className="sidebar-actions">
            {token && <NotificationBell />}
            <button
              type="button"
              className="menu-toggle"
              aria-label="메뉴 열기"
              aria-expanded={menuOpen}
              onClick={() => setMenuOpenPath(menuOpen ? null : location.pathname)}
            >
              {menuOpen ? '✕' : '☰'}
            </button>
          </div>
        </div>

        <div className="sidebar-body">
          <div className="user-card">
            {token ? (
              <>
                <strong>{userName} 님</strong>
                <span className={'role-badge' + (isAdmin ? ' admin' : '')}>
                  {isAdmin ? '관리자' : '회원'}
                </span>
              </>
            ) : (
              <span className="muted">로그인하지 않았습니다</span>
            )}
          </div>

          <nav className="side-nav">
            <p className="side-title">소개</p>
            <NavLink to="/about" className={linkClass}>🧭 프로젝트 소개</NavLink>

            <p className="side-title">게시판</p>
            <NavLink to="/notice" className={linkClass}>📌 공지사항</NavLink>
            {/* end: "/" 는 모든 주소의 앞부분이라, 정확히 "/" 일 때만 강조 */}
            <NavLink to="/" end className={linkClass}>📋 게시글 목록</NavLink>
            {token && <NavLink to="/posts/new" className={linkClass}>✏️ 글 작성</NavLink>}

            {token && <p className="side-title">모임</p>}
            {token && <NavLink to="/meetups" className={linkClass}>📅 일정과 기록</NavLink>}

            <p className="side-title">지식</p>
            <NavLink to="/shared-notes" className={linkClass}>📚 공유 학습노트</NavLink>
            {token && <NavLink to="/me/notes" className={linkClass}>📒 나의 학습노트</NavLink>}
            {token && <NavLink to="/me/bookmarks" className={linkClass}>🔖 북마크</NavLink>}

            <p className="side-title">도구</p>
            <NavLink to="/ocr" className={linkClass}>🔎 사진 글자 추출</NavLink>
            <InstallAppButton />
            <PushMenuButton />

            {token && <p className="side-title">입실 확인</p>}
            {token && <NavLink to="/me/activity" className={linkClass}>📊 내 활동</NavLink>}

            {/* 메뉴만 숨기는 것일 뿐, 실제 보호는 서버(hasRole ADMIN)가 함 */}
            {token && isAdmin && (
              <>
                <p className="side-title">관리자</p>
                <NavLink to="/admin/users" className={linkClass}>👥 회원 관리</NavLink>
                <NavLink to="/admin/notify" className={linkClass}>📣 알림 보내기</NavLink>
                <NavLink to="/admin/files" className={linkClass}>🗂️ 파일함</NavLink>
                <NavLink to="/admin/activity" className={linkClass}>📜 활동 기록</NavLink>
                <NavLink to="/admin/status" className={linkClass}>🩺 서버 상태</NavLink>
                <NavLink to="/admin/study-notes" className={linkClass}>📓 학습 노트</NavLink>
              </>
            )}

            <p className="side-title">계정</p>
            {token && !isDemoAccount() && <NavLink to="/me/password" className={linkClass}>🔒 비밀번호 변경</NavLink>}
            {token ? (
              <button type="button" className="side-link side-button" onClick={handleLogout}>
                🚪 로그아웃
              </button>
            ) : (
              <>
                <NavLink to="/login" className={linkClass}>🔑 로그인</NavLink>
                <NavLink to="/signup" className={linkClass}>📝 회원가입</NavLink>
              </>
            )}
          </nav>
        </div>
      </aside>

      <main className="content">
        {loginSuccess && <div className="login-success-toast" role="status" aria-live="polite">
          <img src="/mascot/wave.webp" alt="" />
          <span><strong>로그인 성공!</strong><small>{userName ? `${userName}님, 반가워요.` : '다시 만나 반가워요.'}</small></span>
        </div>}
        <PushPrompt />
        {/* 소개 페이지는 자기 머리글이 있으므로 배너 생략 */}
        {location.pathname !== '/about' && <Banner />}
        {children}
      </main>
    </div>
  )
}

export default Layout

