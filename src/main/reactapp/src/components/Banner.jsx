import { Link } from 'react-router-dom'

// 본문 맨 위 배너: 인사말 + 캐릭터(여우) 스티커
//  - 그림 파일: public/mascot/*.webp  (빌드하면 /mascot/... 주소로 그대로 나감)
//  - 화면이 좁으면 CSS 가 캐릭터 수를 줄임 (styles.css "배너" 구역)

const MASCOTS = [
    { src: '/mascot/wave.webp',  alt: '손 흔드는 여우' },
    { src: '/mascot/drink.webp', alt: '음료 마시는 여우' },
    { src: '/mascot/heart.webp', alt: '하트 여우' },
    { src: '/mascot/eat.webp',   alt: '간식 먹는 여우' },
    { src: '/mascot/pout.webp',  alt: '삐진 여우' },
]

// 시간대별 인사
function greeting() {
    const h = new Date().getHours()
    if (h < 6)  return '늦은 밤이에요, 푹 쉬어 가세요'
    if (h < 12) return '좋은 아침이에요'
    if (h < 18) return '좋은 오후예요'
    return '좋은 저녁이에요'
}

function Banner() {
    const userName = localStorage.getItem('userName')

    return (
        <section className="banner" aria-label="환영 배너">
            <div className="banner-text">
                <p className="banner-eyebrow">magnoria 게시판</p>
                <h1 className="banner-title">
                    {userName ? `${userName} 님, ` : ''}{greeting()}
                </h1>
                <p className="banner-sub">오늘 있었던 일, 자유롭게 남겨 주세요.</p>
                {/* 처음 온 방문자(로그인 전)에게: 소개 + 체험 */}
                {!userName && (
                    <div className="banner-links">
                        <Link to="/about" className="banner-chip">🧭 프로젝트 소개</Link>
                        <Link to="/login" className="banner-chip">🚀 체험 계정으로 둘러보기</Link>
                    </div>
                )}
            </div>

            <div className="banner-mascots">
                {MASCOTS.map((m, i) => (
                    // 그림마다 조금씩 늦게 통통 튀도록 --i 값을 넘김
                    <img key={m.src} src={m.src} alt={m.alt} style={{ '--i': i }} loading="lazy" />
                ))}
            </div>
        </section>
    )
}

export default Banner
