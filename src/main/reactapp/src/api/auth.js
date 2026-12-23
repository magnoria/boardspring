const BASE_URL = import.meta.env?.VITE_API_BASE_URL ?? ''
const REFRESH_EARLY_MS = 5 * 60 * 1000
const REFRESH_RETRY_MS = 30 * 1000
const REFRESH_TIMEOUT_MS = 8000
const REFRESH_LOCK = 'boardspring-refresh-token'
export const LOGOUT_INCOMPLETE_KEY = 'logoutIncomplete'

let refreshPromise = null
let refreshTimer = null
let logoutPromise = null

export const SESSION_EXPIRED_MESSAGE = '로그인이 만료되었습니다. 다시 로그인해 주세요.'
const SESSION_KEYS = ['token', 'userId', 'userName', 'email', 'role']

function dispatch(name) {
    if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent(name))
}

// 여러 사람이 함께 쓰는 체험 계정인지. 화면을 숨기는 용도일 뿐, 실제로 막는 것은 서버(UserService.changePassword)다
export function isDemoAccount() {
    return localStorage.getItem('email') === 'demo@boardspring.demo'
}

// 로그인 응답을 저장한다 (일반 로그인과 체험 로그인이 같이 씀)
export function saveSession(data) {
    localStorage.setItem('token', data.token)
    localStorage.setItem('userId', data.id)
    localStorage.setItem('userName', data.name)
    localStorage.setItem('email', data.email)
    localStorage.setItem('role', data.role) // ADMIN 이면 "회원 관리" 메뉴
    globalThis.sessionStorage?.removeItem(LOGOUT_INCOMPLETE_KEY)
    scheduleTokenRefresh(data.token)
}

// 비밀번호 변경: 서버가 갱신 쿠키도 새로 바꾸므로 토큰 갱신·로그아웃과 같은 잠금 안에서 처리한다.
// apiFetch 는 401 이면 같은 잠금을 다시 기다려 멈추므로, 여기서는 fetch 를 직접 쓴다
export async function changePassword(currentPassword, newPassword) {
    const send = async () => {
        const token = localStorage.getItem('token')
        if (!token) throw Object.assign(new Error(SESSION_EXPIRED_MESSAGE), { status: 401 })
        const response = await fetch(`${BASE_URL}/api/users/password`, {
            method: 'PUT',
            headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
            body: JSON.stringify({ currentPassword, newPassword }),
            credentials: 'include',
            signal: AbortSignal.timeout(REFRESH_TIMEOUT_MS),
        })
        if (response.ok) {
            const data = await response.json()
            // 기다리는 사이 로그아웃했으면 다시 로그인시키지 않는다
            if (localStorage.getItem('token')) {
                localStorage.setItem('token', data.token)
                scheduleTokenRefresh(data.token)
            }
        }
        return response
    }
    const locked = async () => {
        if (globalThis.navigator?.locks?.request) return navigator.locks.request(REFRESH_LOCK, send)
        await refreshPromise?.catch(() => {})
        return send()
    }

    let response
    try {
        response = await locked()
        if (response.status === 401) {
            await refreshAccessToken()
            response = await locked()
        }
    } catch (error) {
        if (error.status === 401) {
            expireSession()
            throw Object.assign(new Error(SESSION_EXPIRED_MESSAGE), { status: 401 })
        }
        throw new Error('서버의 답을 받지 못했습니다. 비밀번호가 이미 바뀌었을 수도 있으니, 새 비밀번호로 로그인되는지 먼저 확인해 주세요.', { cause: error })
    }
    if (!response.ok) throw await failure(response)
}

// 로그아웃·만료 때 브라우저에 남은 로그인 정보를 모두 지운다
export function clearSession() {
    stopTokenRefresh()
    SESSION_KEYS.forEach(key => localStorage.removeItem(key))
    globalThis.sessionStorage?.removeItem(LOGOUT_INCOMPLETE_KEY)
}

// 로그아웃: 브라우저의 로그인 정보를 바로 지우고, 서버의 갱신 토큰과 쿠키도 폐기한다.
// 갱신과 같은 잠금을 써서, 갱신 도중 새로 받은 토큰까지 폐기한다.
// 서버 처리를 마치지 못하면 false 를 돌려주고, 로그인 화면이 다시 시도하도록 표시를 남긴다
export function logout() {
    clearSession()
    if (!logoutPromise) {
        logoutPromise = revokeOnServer().then(done => {
            if (done) globalThis.sessionStorage?.removeItem(LOGOUT_INCOMPLETE_KEY)
            else globalThis.sessionStorage?.setItem(LOGOUT_INCOMPLETE_KEY, 'true')
            dispatch('boardspring:logout-finished')
            return done
        }).finally(() => {
            logoutPromise = null
        })
    }
    return logoutPromise
}

async function revokeOnServer() {
    const revoke = async () => {
        const response = await fetch(`${BASE_URL}/api/users/logout`, {
            method: 'POST',
            credentials: 'include',
            signal: AbortSignal.timeout(5000),
        })
        return response.ok
    }
    try {
        if (globalThis.navigator?.locks?.request) {
            return await navigator.locks.request(REFRESH_LOCK, { signal: AbortSignal.timeout(REFRESH_TIMEOUT_MS + 2000) }, revoke)
        }
        await refreshPromise?.catch(() => {})
        return await revoke()
    } catch {
        return false
    }
}

// 토큰 갱신까지 실패하면: 만료된 토큰을 지우고(공개 화면까지 401 로 막히지 않게)
// 로그인 화면에서 보여 줄 안내를 남긴 뒤, Layout 이 로그인 화면으로 보낸다
function expireSession() {
    if (!localStorage.getItem('token')) return
    clearSession()
    globalThis.sessionStorage?.setItem('sessionExpiredNotice', 'true')
    dispatch('boardspring:session-expired')
}

// 서버가 거절했을 때만 만료로 본다. 네트워크 끊김·서버 오류면 로그인을 유지하고 잠시 뒤 다시 갱신한다
function handleRefreshError(error) {
    if (error.status === 401) return expireSession()
    if (!localStorage.getItem('token')) return
    clearTimeout(refreshTimer)
    refreshTimer = setTimeout(renewInBackground, REFRESH_RETRY_MS)
}

function renewInBackground() {
    return refreshAccessToken().catch(handleRefreshError)
}

function tokenExpiry(token) {
    try {
        const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
        return JSON.parse(atob(payload.padEnd(Math.ceil(payload.length / 4) * 4, '='))).exp * 1000
    } catch {
        return 0
    }
}

export function scheduleTokenRefresh(token = localStorage.getItem('token')) {
    clearTimeout(refreshTimer)
    refreshTimer = null
    if (!token) return

    const expiresAt = tokenExpiry(token)
    if (!expiresAt) return
    const delay = Math.max(0, expiresAt - Date.now() - REFRESH_EARLY_MS)
    refreshTimer = setTimeout(renewInBackground, delay)
}

export function stopTokenRefresh() {
    clearTimeout(refreshTimer)
    refreshTimer = null
}

export function initializeTokenRefresh() {
    scheduleTokenRefresh()
    const onVisibility = () => {
        if (document.visibilityState === 'visible') {
            const token = localStorage.getItem('token')
            if (token && tokenExpiry(token) - Date.now() <= REFRESH_EARLY_MS) {
                renewInBackground()
            }
        }
    }
    const onStorage = event => {
        if (event.key === 'token') scheduleTokenRefresh(event.newValue)
        // 다른 탭에서 로그아웃·만료 → 이 탭도 로그인 화면으로 (key 가 null 이면 저장소 전체 삭제)
        if ((event.key === 'token' || event.key === null) && !localStorage.getItem('token')) {
            stopTokenRefresh()
            dispatch('boardspring:session-expired')
        }
    }
    document.addEventListener('visibilitychange', onVisibility)
    window.addEventListener('storage', onStorage)
    return () => {
        stopTokenRefresh()
        document.removeEventListener('visibilitychange', onVisibility)
        window.removeEventListener('storage', onStorage)
    }
}

function refreshAccessToken(expectedToken = localStorage.getItem('token')) {
    if (!refreshPromise) {
        const refreshError = status => Object.assign(new Error('세션 갱신 실패'), { status })
        // 토큰이 없으면 그사이 로그아웃한 것 → 다시 로그인시키지 않는다
        const assertLoggedIn = () => {
            if (!localStorage.getItem('token')) throw refreshError(401)
        }
        const issueRefresh = async () => {
            assertLoggedIn()
            const response = await fetch(`${BASE_URL}/api/users/refresh`, {
                method: 'POST',
                credentials: 'include',
                signal: AbortSignal.timeout(REFRESH_TIMEOUT_MS),
            })
            if (!response.ok) throw refreshError(response.status)
            const data = await response.json()
            assertLoggedIn()
            localStorage.setItem('token', data.token)
            scheduleTokenRefresh(data.token)
            dispatch('boardspring:session-refreshed')
            return data.token
        }

        const lockedRefresh = globalThis.navigator?.locks?.request
            ? navigator.locks.request(REFRESH_LOCK, async () => {
                const latestToken = localStorage.getItem('token')
                if (latestToken && latestToken !== expectedToken && tokenExpiry(latestToken) > Date.now()) {
                    return latestToken
                }
                return issueRefresh()
            })
            : issueRefresh()

        refreshPromise = lockedRefresh.finally(() => {
            refreshPromise = null
        })
    }
    return refreshPromise
}

function requestHeaders(options, token) {
    const headers = { ...(options.headers || {}) }
    if (token) headers.Authorization = `Bearer ${token}`
    const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData
    if (!isFormData && !Object.keys(headers).some(key => key.toLowerCase() === 'content-type')) {
        headers['Content-Type'] = 'application/json'
    }
    return headers
}

export async function apiFetchResponse(url, options = {}) {
    // 로그아웃이 끝나기 전에 새로 로그인하면, 늦게 온 로그아웃 응답이 새 쿠키를 지운다 → 끝날 때까지 기다린다
    if (logoutPromise) await logoutPromise
    const token = localStorage.getItem('token')
    const request = accessToken => fetch(`${BASE_URL}${url}`, {
        ...options,
        headers: requestHeaders(options, accessToken),
        credentials: 'include',
    })

    let response = await request(token)
    if (response.status === 401 && token && !url.endsWith('/refresh') && !url.endsWith('/login')) {
        try {
            // 다른 요청이 먼저 갱신했으면 회전된 쿠키를 또 쓰지 않고 새 access token으로 재시도한다.
            const latestToken = localStorage.getItem('token')
            const accessToken = latestToken && latestToken !== token ? latestToken : await refreshAccessToken(token)
            response = await request(accessToken)
        } catch (error) {
            // 다른 탭의 refresh가 먼저 끝났으면 새 토큰으로 한 번 더 시도한다.
            const latestToken = localStorage.getItem('token')
            if (latestToken && latestToken !== token) response = await request(latestToken)
            // 갱신 서버에 잠시 닿지 못한 것뿐이면 로그인을 지우지 않는다
            else if (latestToken && error.status !== 401) {
                throw Object.assign(new Error('서버에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.'), { status: error.status ?? 0 })
            }
        }
    }

    if (!response.ok && response.status === 401 && token) expireSession()
    return response
}

async function failure(response) {
    const text = await response.text()
    let message = text
    try {
        message = JSON.parse(text).message || text
    } catch {
        // Use the server response as-is when it is not JSON.
    }
    return Object.assign(new Error(message || '요청 실패'), { status: response.status })
}

export async function apiFetch(url, options = {}) {
    const hadToken = Boolean(localStorage.getItem('token'))
    const response = await apiFetchResponse(url, options)
    if (!response.ok && response.status === 401 && hadToken && !url.endsWith('/login')) {
        // 서버의 날것 JSON 대신 사람이 읽을 문구
        throw Object.assign(new Error(SESSION_EXPIRED_MESSAGE), { status: 401 })
    }
    if (!response.ok) {
        throw await failure(response)
    }

    const contentType = response.headers.get('content-type')
    return contentType?.includes('application/json') ? response.json() : response.text()
}
