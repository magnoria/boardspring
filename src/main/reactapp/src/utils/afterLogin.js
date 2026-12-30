// 로그인한 뒤 돌아갈 화면 (휴대폰 알림을 눌렀는데 로그인이 만료돼 있던 경우)
const KEY = 'afterLogin'

export function rememberAfterLogin(path) {
    sessionStorage.setItem(KEY, path)
}

// 꺼내면서 지운다. 우리 사이트 안의 주소가 아니면 첫 화면으로
export function takeAfterLogin() {
    const path = sessionStorage.getItem(KEY) ?? ''
    sessionStorage.removeItem(KEY)
    return /^\/(?![/\\])/.test(path) ? path : '/'
}
