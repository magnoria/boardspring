import { Link } from 'react-router-dom'
import { useEffect, useState } from 'react'
import DemoLoginButton from '../components/DemoLoginButton'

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
        icon: '🔐', title: 'JWT 로그인 · 권한',
        desc: '로그인하면 JWT 를 발급하고, 토큰 안의 role 로 일반 회원과 관리자를 나눕니다. 관리자 API(/api/admin/**)는 Spring Security 가 ROLE_ADMIN 만 통과시킵니다.',
    },
    {
        icon: '✅', title: '가입 관리자 승인',
        desc: '아무나 가입해서 바로 쓰지 못하도록, 새 회원은 승인 대기(PENDING) 상태로 시작합니다. 관리자가 회원 관리 화면에서 승인·거절합니다.',
    },
    {
        icon: '📌', title: '공지 관리',
        desc: '공지는 DB 에 저장되고 목록 맨 위에 고정됩니다. 읽기는 누구나, 작성·수정·삭제는 관리자만 — 버튼을 숨기는 것과 별개로 서버가 403 으로 막습니다.',
    },
    {
        icon: '✍️', title: '글쓰기 경험',
        desc: '하나의 글쓰기 컴포넌트를 글 작성·수정·공지에 함께 씁니다. 미리보기, 자동 높이, Ctrl+Enter 등록, 중복 등록 방지, 나가기 확인을 넣었습니다.',
    },
    {
        icon: '📱', title: '반응형 화면',
        desc: '휴대폰에서는 표가 카드로 바뀌고 메뉴바가 위쪽 막대가 됩니다. 375px 부터 2560px 까지 가로 스크롤 없이 확인했습니다.',
    },
    {
        icon: '🦊', title: '페이지네이션 · 배너',
        desc: '게시글은 서버에서 10개씩 나눠 받고(Pageable), 상단 배너는 시간대 인사와 직접 쓰는 캐릭터로 꾸몄습니다.',
    },
]

// 회사 서버 운영 방식을 따라 한 부분
const OPS = [
    { step: '백업', desc: '배포 전에 지금 서버 파일을 날짜 폴더로 복사' },
    { step: '전송 확인', desc: '올린 jar 의 md5 를 PC 와 서버에서 비교' },
    { step: 'SQL', desc: 'DB 변경은 SQL 파일로 API 보다 먼저' },
    { step: 'API 교체', desc: 'systemd 재시작 후 응답 200 확인' },
    { step: '화면', desc: 'js·css 먼저, index.html 은 맨 마지막' },
]

const TROUBLES = [
    {
        title: '배포할 때마다 API 연결이 끊김',
        problem: 'Vercel 에서 DNS_HOSTNAME_NOT_FOUND. 터널 주소가 예전 것으로 남아 있었습니다.',
        cause: '아무도 안 쓰면 WSL 이 저절로 꺼지고, 다시 켜질 때 임시 터널 주소가 바뀌었습니다.',
        fix: '.wslconfig 로 자동 종료를 끄고, 배포 스크립트가 지금 터널 주소를 기다렸다 읽도록 고쳤습니다.',
    },
    {
        title: '정적 배포에 저장소 전체가 올라감',
        problem: '사이트가 404 인데, 저장소 파일들이 주소 그대로 열리고 있었습니다.',
        cause: '배포 폴더가 git 저장소 안에 있어서 배포 도구가 저장소 맨 위를 프로젝트로 잡았습니다.',
        fix: '프로젝트를 일시정지해 노출부터 막고, 문제 배포를 지운 뒤 배포 폴더를 저장소 밖으로 옮겼습니다. 배포 후 저장소 파일이 열리는지 스스로 검사하는 단계를 추가했습니다.',
    },
    {
        title: '배포했는데 화면이 그대로',
        problem: '서버에는 새 CSS 가 있는데 브라우저는 예전 모습을 보여 줬습니다.',
        cause: 'nginx 가 index.html 에 캐시 규칙을 주지 않아 브라우저가 예전 index.html 을 재사용했습니다.',
        fix: 'index.html 은 Cache-Control: no-cache, 해시가 붙은 js·css 는 30일 캐시로 나눴습니다.',
    },
    {
        title: '큰 화면에서 양옆이 빔',
        problem: '고해상도 노트북에서 내용이 화면의 69% 만 차지했습니다.',
        cause: '내용 폭 상한(1760px)이 브라우저 기준 2560px 화면에서 걸렸습니다. (1760 ÷ 2560 = 69%)',
        fix: '상한을 없애고 2000px 이상에서는 글자·메뉴바를 함께 키웠습니다.',
    },
]

function AboutPage() {
    const loggedIn = !!localStorage.getItem('token')
    const [projectUpdates, setProjectUpdates] = useState([])

    useEffect(() => {
        const controller = new AbortController()
        fetch('/api/project-updates', { signal: controller.signal })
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
                        체험 계정은 일반 회원 권한입니다. 글 쓰기·수정·삭제를 해 볼 수 있고, 관리자 기능은 아래 설명으로 소개합니다.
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

            {/* 5. 운영 */}
            <section className="about-section">
                <h2>회사 서버 방식의 배포 순서</h2>
                <p className="about-section-lead">
                    API 는 systemd 서비스로 돌고(죽으면 자동 재시작), DB 는 매일 03:00 에 백업해 14일 보관합니다.
                    배포는 스크립트 한 번으로 아래 순서를 지킵니다.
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

            {/* 6. 문제 해결 */}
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
        </div>
    )
}

export default AboutPage
