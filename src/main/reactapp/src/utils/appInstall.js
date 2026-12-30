// 앱처럼 설치하기(PWA)
//  - 크롬·엣지 등은 설치할 수 있으면 beforeinstallprompt 를 보낸다 → 보관했다가 버튼을 누를 때 설치 창을 띄운다
//  - 아이폰 등은 이 신호가 없다 → 브라우저에 맞는 방법을 글로 안내한다
let promptEvent = null
let installed = false
const listeners = new Set()

function update(event, nowInstalled = installed) {
    promptEvent = event
    installed = nowInstalled
    listeners.forEach(listener => listener())
}

export function watchInstallPrompt(target = window) {
    target.addEventListener('beforeinstallprompt', event => {
        event.preventDefault()
        update(event, false)
    })
    target.addEventListener('appinstalled', () => update(null, true))
}

export function subscribeInstall(listener) {
    listeners.add(listener)
    return () => listeners.delete(listener)
}

// 이미 앱으로 열었거나 방금 설치했으면 true → 버튼을 숨긴다
export function isInstalled(target = window) {
    return installed
        || target.matchMedia?.('(display-mode: standalone)').matches === true
        || target.navigator.standalone === true
}

// 설치 창을 띄웠으면 true, 띄울 수 없으면 false (→ 안내 글을 보여 준다)
export async function openInstallPrompt() {
    if (!promptEvent) return false
    const event = promptEvent
    // 신호 하나로는 설치 창을 한 번만 띄울 수 있다
    update(null)
    try {
        await event.prompt()
        return true
    } catch {
        return false
    }
}

export function installGuide({ userAgent, maxTouchPoints = 0 }) {
    if (/KAKAOTALK|NAVER\(inapp|Instagram|FBA[NV]|\bLine\//i.test(userAgent)) {
        return '지금은 다른 앱 안에서 열린 화면이라 설치할 수 없습니다. 메뉴에서 "다른 브라우저로 열기"를 고른 뒤 다시 눌러 주세요.'
    }
    // 아이패드는 자신을 맥이라고 알린다 → 손가락 터치가 되는지로 구분
    if (/iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && maxTouchPoints > 1)) {
        return '공유 버튼을 누르고 "홈 화면에 추가"를 고르세요. 공유 버튼이 없으면 주소창 옆의 메뉴(⋯)를 먼저 누르세요.'
    }
    if (/Android/.test(userAgent)) {
        return '크롬은 메뉴(⋮)에서 "설치 및 바로가기 만들기"나 "홈 화면에 추가"를, 삼성 인터넷은 메뉴의 "현재 페이지 추가"에서 "홈 화면"을 고르세요. 이미 설치했다면 홈 화면의 magnoria 아이콘으로 열면 됩니다.'
    }
    if (/Macintosh/.test(userAgent) && /Safari/.test(userAgent) && !/Chrome|Chromium|Edg/.test(userAgent)) {
        return 'Safari의 파일 메뉴에서 "Dock에 추가"를 고르세요.'
    }
    return '크롬이나 엣지로 열고 주소창 오른쪽의 설치 아이콘을 누르세요. 아이콘이 없으면 크롬 메뉴(⋮)의 "전송, 저장 및 공유"에서 "페이지를 앱으로 설치"를 고르세요. 이미 설치했다면 앱 목록의 magnoria 게시판으로 열면 됩니다.'
}
