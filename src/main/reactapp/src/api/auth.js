const BASE_URL = import.meta.env?.VITE_API_BASE_URL ?? ''
const REFRESH_EARLY_MS = 5 * 60 * 1000

let refreshPromise = null
let refreshTimer = null

function dispatch(name) {
    if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent(name))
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
    refreshTimer = setTimeout(() => {
        refreshAccessToken().catch(() => dispatch('boardspring:session-expired'))
    }, delay)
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
                refreshAccessToken().catch(() => dispatch('boardspring:session-expired'))
            }
        }
    }
    const onStorage = event => {
        if (event.key === 'token') scheduleTokenRefresh(event.newValue)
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
        const issueRefresh = () => fetch(`${BASE_URL}/api/users/refresh`, {
            method: 'POST',
            credentials: 'include',
        }).then(async response => {
            if (!response.ok) throw Object.assign(new Error('세션 갱신 실패'), { status: response.status })
            const data = await response.json()
            localStorage.setItem('token', data.token)
            scheduleTokenRefresh(data.token)
            dispatch('boardspring:session-refreshed')
            return data.token
        })

        const lockedRefresh = globalThis.navigator?.locks?.request
            ? navigator.locks.request('boardspring-refresh-token', async () => {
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
        } catch {
            // 다른 탭의 refresh가 먼저 끝났으면 새 토큰으로 한 번 더 시도한다.
            const latestToken = localStorage.getItem('token')
            if (latestToken && latestToken !== token) response = await request(latestToken)
        }
    }

    if (!response.ok && response.status === 401 && token) dispatch('boardspring:session-expired')
    return response
}

export async function apiFetch(url, options = {}) {
    const response = await apiFetchResponse(url, options)
    if (!response.ok) {
        const text = await response.text()
        let message = text
        try {
            message = JSON.parse(text).message || text
        } catch {
            // Use the server response as-is when it is not JSON.
        }
        throw Object.assign(new Error(message || '요청 실패'), { status: response.status })
    }

    const contentType = response.headers.get('content-type')
    return contentType?.includes('application/json') ? response.json() : response.text()
}
