import { Link } from 'react-router-dom'
import { useEffect, useState } from 'react'
import DemoLoginButton from '../components/DemoLoginButton'
import { sendRequest } from '../api/auth'

// 프로젝트 소개 (/about) — 포트폴리오용
//  내용을 바꾸려면 아래 배열(STACK, FLOW, FEATURES, OPS, TROUBLES)만 고치면 됨

const STACK = [
    { group: '프론트엔드', items: ['React 19', 'Vite', 'React Router 7', 'CSS (반응형)'] },
    { group: '백엔드', items: ['Java 17', 'Spring Boot 3.5', 'Spring Security', 'JWT (jjwt)', 'Spring Data JPA'] },
    { group: '데이터베이스', items: ['PostgreSQL 18', 'pg_dump 자동 백업'] },
    { group: '인프라', items: ['WSL2 Ubuntu', 'nginx', 'systemd', 'Cloudflare Tunnel', 'Vercel'] },
]

// 요청이 지나가는 길
const FLOW = [
    { icon: '🌐', name: '브라우저', desc: '사용자' },
    { icon: '▲', name: 'Vercel', desc: 'React 화면\n/api 는 터널로 전달' },
    { icon: '🔒', name: 'Cloudflare Tunnel', desc: 'HTTPS 주소 발급\n포트 개방 없이 연결' },
    { icon: '🧭', name: 'nginx', desc: '정적 파일 + /api 프록시' },
    { icon: '☕', name: 'Spring Boot', desc: 'REST API · JWT 인증\nsystemd 서비스' },
    { icon: '🐘', name: 'PostgreSQL', desc: '전용 DB 계정\n매일 03:00 백업' },
]

const FEATURES = [
    {
        icon: '🔐', title: '로그인과 권한',
        desc: '접속 토큰은 1시간만 쓰고, 갱신 토큰은 자바스크립트가 읽을 수 없는 쿠키로 주고받습니다. DB 에는 해시만 저장하고 쓸 때마다 새것으로 바꿉니다. 관리자 API 는 서버가 역할을 확인해 막습니다.',
    },
    {
        icon: '✅', title: '가입 승인과 알림',
        desc: '새 회원은 승인 대기로 시작합니다. 신청이 오면 관리자의 알림 종에 뜨고, 승인하거나 거절하면 사라집니다. 이름, 이메일, 비밀번호 규칙은 서버가 검사합니다.',
    },
    {
        icon: '📋', title: '게시판',
        desc: '제목, 내용, 작성자로 검색하고 10개씩 나눠 봅니다. 답글, 반응 버튼, 인기글, 조회수, 북마크가 있고, 쓰던 글은 브라우저에 자동으로 임시저장됩니다.',
    },
    {
        icon: '📅', title: '일정과 기록',
        desc: '날짜와 장소를 정해 일정을 올리고 참석 여부를 받습니다. 날짜가 지나면 사진과 후기를 남기는 기록이 됩니다. 예약 작업 없이 볼 때 날짜로 계산하므로 서버가 꺼져 있던 날이 있어도 틀리지 않습니다.',
    },
    {
        icon: '🔔', title: '알림',
        desc: '댓글, 답글, 새 일정, 일정 변경과 취소, 하루 전 안내를 모아 보여 줍니다. 댓글과 알림을 한 트랜잭션으로 저장해 한쪽만 남는 일을 막고, DB 제약으로 중복 알림을 막았습니다.',
    },
    {
        icon: '📚', title: '학습노트',
        desc: '개인 노트를 쓰고 태그와 본문으로 찾습니다. 고른 노트만 공유할 수 있고, 남의 비공개 노트는 있는지조차 알 수 없도록 404 로 응답합니다.',
    },
    {
        icon: '🔎', title: '사진 글자 추출',
        desc: '사진 속 글자를 한 줄씩 목록으로 만듭니다. 사진은 서버로 보내지 않고 브라우저 안에서만 읽습니다.',
    },
    {
        icon: '🩺', title: '서버 상태와 활동 기록',
        desc: 'API, DB, 디스크, 백업, 서비스 상태를 관리자 화면 하나에서 봅니다. 서버 계정의 권한을 넓히지 않고 읽기 전용 명령으로만 확인합니다.',
    },
    {
        icon: '📱', title: '반응형 화면',
        desc: '휴대폰에서는 표가 카드로, 왼쪽 메뉴가 위쪽 막대로 바뀝니다. 기기에서 "움직임 줄이기"를 켜면 배경 움직임도 멈춥니다.',
    },
]

// 회사 서버 운영 방식을 따라 한 부분
const OPS = [
    { step: 'SQL', desc: 'DB 가 바뀌면 SQL 파일을 가장 먼저 직접 실행' },
    { step: '백업', desc: '배포 전에 지금 서버 파일을 날짜 폴더로 복사' },
    { step: '전송 확인', desc: '올린 jar 의 md5 를 PC 와 서버에서 비교' },
    { step: 'API 교체', desc: 'systemd 재시작 후 응답 200 확인' },
    { step: '화면', desc: 'js·css 먼저, index.html 은 맨 마지막' },
]

const TROUBLES = [
    {
        title: '터널 주소가 바뀌면 사이트가 끊김',
        problem: 'Vercel 에서 DNS_HOSTNAME_NOT_FOUND 가 나오고 데이터를 불러오지 못했습니다.',
        cause: '무료 터널은 다시 켜질 때마다 주소가 바뀌는데, Vercel 은 배포할 때 적은 옛 주소로 계속 요청을 보냈습니다.',
        fix: '5분마다 실제 주소와 배포된 주소를 비교해, 다를 때만 다시 배포하게 했습니다. 시험에서 터널을 다시 켜자 2분 44초 만에 사이트가 다시 열리기 시작했습니다. 새 주소가 퍼지는 몇 분 동안의 실패는 화면이 다시 요청해 줄였습니다.',
    },
    {
        title: '글 10개를 보는 데 DB 조회 23번',
        problem: '글 목록을 한 번 열 때 DB 조회가 글 수에 비례해 늘었습니다.',
        cause: '글마다 작성자와 댓글 수를 따로 조회했습니다. (N+1 문제)',
        fix: '작성자는 함께 읽고 댓글 수는 한 번에 묶어 세어 23번을 4번으로 줄였습니다. 다시 늘어나면 실패하는 시험을 추가했습니다.',
    },
    {
        title: '비밀번호를 바꿨는데 옛 비밀번호로 되돌아감',
        problem: '비밀번호를 바꾸는 순간 다른 곳에서 로그인하면 바꾼 비밀번호가 사라질 수 있었습니다.',
        cause: '로그인이 토큰을 저장하면서, 먼저 읽어 둔 옛 비밀번호까지 회원 정보 전체를 다시 저장했습니다.',
        fix: '바뀐 열만 저장하고, 토큰을 내주기 전에 비밀번호가 그대로인지 다시 확인하게 했습니다. 두 요청이 겹치는 상황을 시험으로 남겼습니다.',
    },
    {
        title: '로그아웃해도 다시 로그인될 수 있음',
        problem: '로그아웃한 브라우저에 30일짜리 갱신 쿠키가 남아 새 접속 토큰을 받을 수 있었습니다.',
        cause: '화면이 자기 저장소만 지우고 서버에는 알리지 않았습니다.',
        fix: '서버의 토큰 해시와 쿠키를 함께 폐기합니다. 서버 처리가 실패하면 쿠키를 남겨 두고 다시 시도할 수 있게 안내합니다.',
    },
    {
        title: '정적 배포에 저장소 전체가 올라감',
        problem: '사이트가 404 인데, 저장소 파일들이 주소 그대로 열리고 있었습니다.',
        cause: '배포 폴더가 git 저장소 안에 있어서 배포 도구가 저장소 맨 위를 프로젝트로 잡았습니다.',
        fix: '프로젝트를 일시정지해 노출부터 막고, 배포 폴더를 저장소 밖으로 옮겼습니다. 화면을 새로 배포할 때 스크립트가 저장소 파일이 열리는지 검사합니다.',
    },
    {
        title: '배포했는데 화면이 그대로',
        problem: '서버에는 새 CSS 가 있는데 브라우저는 예전 모습을 보여 줬습니다.',
        cause: 'nginx 가 index.html 에 캐시 규칙을 주지 않아 브라우저가 예전 index.html 을 재사용했습니다.',
        fix: 'index.html 은 매번 확인하게 하고, 이름에 해시가 붙은 js·css 는 30일 동안 캐시하도록 나눴습니다.',
    },
]

function AboutPage() {
    const loggedIn = !!localStorage.getItem('token')
    const [projectUpdates, setProjectUpdates] = useState([])

    useEffect(() => {
        const controller = new AbortController()
        sendRequest('/api/project-updates', { signal: controller.signal })
            .then(response => response.ok ? response.json() : [])
            .then(setProjectUpdates)
            .catch(() => {})
        return () => controller.abort()
    }, [])

    return (
        <div className="about">
            {/* 1. 한 줄 소개 */}
            <section className="about-hero">
                <p className="about-kicker">PORTFOLIO PROJECT</p>
                <h1>Spring Boot + React 게시판을{' '}<br />내 노트북에서 회사 서버처럼 운영하기</h1>
                <p className="about-lead">
                    Laravel 로 만들던 게시판을 Spring Boot · JPA · JWT · React 로 다시 만들고,
                    WSL Ubuntu 에 nginx · systemd · PostgreSQL 을 올려 실제 회사의 배포·운영 순서를 따라 했습니다.
                    화면은 Vercel, API 와 DB 는 이 노트북에서 돌아갑니다.
                </p>
                <div className="about-cta">
                    {!loggedIn && <DemoLoginButton />}
                    <Link to="/" className="action-button secondary-button">📋 게시판 보기</Link>
                    <a href="https://github.com/magnoria/boardspring/tree/feature/wsl-server-portfolio" target="_blank" rel="noopener noreferrer"
                       className="action-button secondary-button">GitHub ↗</a>
                </div>
                {!loggedIn && (
                    <p className="about-note">
                        체험 계정은 여러 사람이 함께 씁니다. 글과 노트를 써 볼 수 있고, 회원 일정과 관리자 기능은 화면 예시와 설명으로 소개합니다.
                    </p>
                )}
            </section>

            {/* 2. 기술 스택 */}
            <section className="about-section">
                <h2>기술 스택</h2>
                <div className="stack-grid">
                    {STACK.map((s) => (
                        <div key={s.group} className="stack-card">
                            <h3>{s.group}</h3>
                            <ul className="chips">
                                {s.items.map((i) => <li key={i}>{i}</li>)}
                            </ul>
                        </div>
                    ))}
                </div>
            </section>

            {/* 3. 구조 */}
            <section className="about-section">
                <h2>구조 — 요청이 지나가는 길</h2>
                <ol className="flow">
                    {FLOW.map((f) => (
                        <li key={f.name} className="flow-node">
                            <span className="flow-icon" aria-hidden="true">{f.icon}</span>
                            <strong>{f.name}</strong>
                            <span className="flow-desc">{f.desc}</span>
                        </li>
                    ))}
                </ol>
            </section>

            {/* 4. 기능 */}
            <section className="about-section">
                <h2>구현한 기능</h2>
                <div className="feature-grid">
                    {FEATURES.map((f) => (
                        <article key={f.title} className="feature-card">
                            <span className="feature-icon" aria-hidden="true">{f.icon}</span>
                            <h3>{f.title}</h3>
                            <p>{f.desc}</p>
                        </article>
                    ))}
                </div>
            </section>

            {/* 5. 문제 해결 */}
            <section className="about-section">
                <h2>문제 해결 기록</h2>
                <div className="trouble-list">
                    {TROUBLES.map((t) => (
                        <details key={t.title} className="trouble">
                            <summary>{t.title}</summary>
                            <dl>
                                <dt>증상</dt><dd>{t.problem}</dd>
                                <dt>원인</dt><dd>{t.cause}</dd>
                                <dt>해결</dt><dd>{t.fix}</dd>
                            </dl>
                        </details>
                    ))}
                </div>
            </section>

            <section className="about-section">
                <h2>최근 개발 기록</h2>
                <p className="about-section-lead">관리자 학습 노트에서 공개 요약으로 선택한 작업을 모았습니다.</p>
                <div className="about-updates">
                    {projectUpdates.length ? projectUpdates.map((update, index) => (
                        <article className="about-update-card" key={`${update.title}-${update.updatedAt}-${index}`}>
                            <div className="about-update-meta">
                                <span>{update.topic}</span>
                                <time dateTime={update.updatedAt}>{new Date(update.updatedAt).toLocaleDateString('ko-KR')}</time>
                            </div>
                            <h3>{update.title}</h3>
                            <p>{update.summary}</p>
                        </article>
                    )) : <p className="about-updates-empty">공개한 개발 기록이 아직 없습니다.</p>}
                </div>
            </section>

            {/* 6. 운영 */}
            <section className="about-section">
                <h2>회사 서버 방식의 배포 순서</h2>
                <p className="about-section-lead">
                    API 는 systemd 서비스로 돌고(죽으면 자동 재시작), DB 는 매일 03:00 에 백업해 14일 보관합니다.
                    배포는 아래 순서를 지키며, SQL 다음부터는 스크립트 한 번으로 끝납니다.
                </p>
                <ol className="ops">
                    {OPS.map((o, i) => (
                        <li key={o.step}>
                            <span className="ops-no">{i + 1}</span>
                            <div>
                                <strong>{o.step}</strong>
                                <p>{o.desc}</p>
                            </div>
                        </li>
                    ))}
                </ol>
            </section>
        </div>
    )
}

export default AboutPage
