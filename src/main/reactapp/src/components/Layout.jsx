import { useEffect, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import Banner from "./Banner";

// 화면 전체 틀: 왼쪽 메뉴바(sidebar) + 오른쪽 본문(main)
//  - PC: 메뉴바가 왼쪽에 고정
//  - 휴대폰(768px 이하): 위쪽 막대 + ☰ 버튼을 누르면 메뉴가 열림
function Layout({ children }){
    const navigate = useNavigate();
    const location = useLocation();
    const [menuOpen, setMenuOpen] = useState(false);

    const token = localStorage.getItem('token')
    const userName = localStorage.getItem('userName')
    const isAdmin = localStorage.getItem('role') === 'ADMIN'

    // 다른 화면으로 이동하면 휴대폰 메뉴를 닫음
    useEffect(() => {
        setMenuOpen(false)
    }, [location.pathname])

    const handleLogout = () => {
        localStorage.removeItem('token')
        localStorage.removeItem('userId')
        localStorage.removeItem('userName')
        localStorage.removeItem('email')
        localStorage.removeItem('role')
        navigate('/login')
    }

    // NavLink: 지금 주소와 같은 메뉴에 자동으로 active 클래스를 붙여 줌 (현재 위치 강조)
    const linkClass = ({ isActive }) => 'side-link' + (isActive ? ' active' : '')

    return (
    <div className="layout">
      <aside className={'sidebar' + (menuOpen ? ' open' : '')}>
        <div className="sidebar-top">
          <Link to="/" className="brand">magnoria 게시판</Link>
          <button
            type="button"
            className="menu-toggle"
            aria-label="메뉴 열기"
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen(!menuOpen)}
          >
            {menuOpen ? '✕' : '☰'}
          </button>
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
            {/* end: "/" 는 모든 주소의 앞부분이라, 정확히 "/" 일 때만 강조 */}
            <NavLink to="/" end className={linkClass}>📋 게시글 목록</NavLink>
            <NavLink to="/notice" className={linkClass}>📌 공지사항</NavLink>
            {token && <NavLink to="/posts/new" className={linkClass}>✏️ 글 작성</NavLink>}

            {/* 메뉴만 숨기는 것일 뿐, 실제 보호는 서버(hasRole ADMIN)가 함 */}
            {token && isAdmin && (
              <>
                <p className="side-title">관리자</p>
                <NavLink to="/admin/users" className={linkClass}>👥 회원 관리</NavLink>
                <NavLink to="/admin/files" className={linkClass}>🗂️ 파일함</NavLink>
                <NavLink to="/admin/activity" className={linkClass}>📜 활동 기록</NavLink>
              </>
            )}

            <p className="side-title">계정</p>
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
        {/* 소개 페이지는 자기 머리글이 있으므로 배너 생략 */}
        {location.pathname !== '/about' && <Banner />}
        {children}
      </main>
    </div>
  )
}

export default Layout
