import { Link, Outlet } from 'react-router-dom'
import { isDemoAccount } from '../api/auth'
import '../meetups.css'

// 체험 계정은 누구나 들어올 수 있어 서버(MeetupService.member)가 일정을 403 으로 막는다.
// 오류 문구 대신 이유와 화면 예시를 보여 준다. 실제 보호는 서버가 한다
export default function MeetupGate() {
    if (!isDemoAccount()) return <Outlet />
    return (
        <div className="meetups">
            <h2>일정과 기록</h2>
            <section className="post-item meetup-demo">
                <h3>승인된 회원만 보는 화면입니다</h3>
                <p>
                    모임 장소와 사진이 올라오는 곳이라, 누구나 들어올 수 있는 체험 계정에는 열지 않았습니다.
                    화면만 가린 것이 아니라 서버가 목록, 사진, 쓰기 요청을 모두 막습니다.
                    대신 어떤 화면인지 예시로 보여 드립니다.
                </p>
                <figure>
                    <img src="/examples/meetup-calendar.webp" width="798" height="982" alt="한 달 일정이 날짜마다 표시된 달력 화면" />
                    <figcaption>달력에서 날짜를 누르면 그날 일정이 나오고, 오늘 이후라면 바로 새 일정을 만들 수 있습니다.</figcaption>
                </figure>
                <figure>
                    <img src="/examples/meetup-record.webp" width="798" height="924" alt="지난 모임의 사진과 참석자, 한 줄 후기가 있는 기록 화면" />
                    <figcaption>날짜가 지나면 기록으로 바뀌고, 참석한 회원이 사진과 후기를 남깁니다.</figcaption>
                </figure>
                <p className="muted">예시용으로 만든 자료입니다.</p>
                <div className="about-cta">
                    <Link to="/about" className="action-button secondary-button">🧭 프로젝트 소개</Link>
                    <Link to="/" className="action-button secondary-button">📋 게시글 목록</Link>
                </div>
            </section>
        </div>
    )
}
