// 앱을 닫아 두어도 오는 휴대폰 알림 (Web Push)
//  상태: hidden 쓸 수 없음 · install 아이폰은 설치부터 · denied 브라우저가 막음 · off 꺼짐 · on 켜짐
import { apiFetch, isDemoAccount } from '../api/auth.js'
import { isInstalled } from './appInstall.js'

const OWNER_KEY = 'pushOwner'   // 이 기기에서 알림을 켠 회원. 다른 회원이 로그인하면 끈다
const OFF_KEY = 'pushTurningOff'   // 끄다가 앱이 닫히면 다음에 열 때 마저 끈다
const RECHECK_MS = 10 * 60 * 1000
export const PUSH_FAILED_MESSAGE = '알림을 켜지 못했습니다. 잠시 후 다시 시도해 주세요.'

let state = 'hidden'
let queue = Promise.resolve()
let checked = { at: 0, permission: null }
const listeners = new Set()

function setState(next) {
    state = next
    listeners.forEach(listener => listener())
}

export const pushState = () => state

export function subscribePush(listener) {
    listeners.add(listener)
    return () => listeners.delete(listener)
}

// 켜기·끄기·확인이 겹치지 않게 하나씩 한다
function inOrder(work) {
    const result = queue.then(work)
    queue = result.catch(() => {})
    return result
}

const isSupported = () => 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window

const isAppleMobile = () => /iPhone|iPad|iPod/.test(navigator.userAgent)
    || (/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1)

async function currentSubscription() {
    const registration = await navigator.serviceWorker.getRegistration('/')
    return await registration?.pushManager.getSubscription() ?? null
}

// 등록을 없애고, 이미 떠 있는 알림도 치운다 (다음에 쓰는 사람이 읽지 못하게)
async function disconnect() {
    const registration = await navigator.serviceWorker.getRegistration('/')
    const shown = await registration?.getNotifications().catch(() => []) ?? []
    shown.forEach(notification => notification.close())
    await (await registration?.pushManager.getSubscription())?.unsubscribe()
    localStorage.removeItem(OWNER_KEY)
    localStorage.removeItem(OFF_KEY)
}

const api = options => apiFetch('/api/me/push', { ...options, signal: AbortSignal.timeout(10000) })

function keyOf(subscription) {
    const bytes = new Uint8Array(subscription.options.applicationServerKey ?? [])
    return btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

async function connect(publicKey, existing) {
    const userId = localStorage.getItem('userId')
    let subscription = existing
    // 서버의 키가 바뀌었으면 옛 등록으로는 받을 수 없다
    if (subscription && keyOf(subscription) !== publicKey) {
        await subscription.unsubscribe()
        subscription = null
    }
    if (!subscription) {
        await navigator.serviceWorker.register('/sw.js', { updateViaCache: 'none' })
        const registration = await navigator.serviceWorker.ready
        subscription = await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: publicKey })
    }
    localStorage.setItem(OWNER_KEY, userId)
    const { endpoint, keys } = subscription.toJSON()
    try {
        await api({ method: 'POST', body: JSON.stringify({ endpoint, keys }) })
    } finally {
        // 등록하는 사이 알림을 끄거나 로그아웃했으면 남기지 않는다
        if (localStorage.getItem(OFF_KEY)) await disconnect()
    }
    setState(localStorage.getItem(OWNER_KEY) ? 'on' : localStorage.getItem('token') ? 'off' : 'hidden')
}

// 화면을 열거나 로그인할 때: 지금 상태를 확인하고, 켜져 있으면 서버의 등록을 다시 맞춘다
export function syncPush() {
    return inOrder(async () => {
        try {
            const userId = localStorage.getItem('userId')
            const loggedIn = Boolean(localStorage.getItem('token') && userId)
            if (!isSupported()) return setState(loggedIn && isAppleMobile() && !isInstalled() && !isDemoAccount() ? 'install' : 'hidden')
            if (localStorage.getItem(OFF_KEY)) await disconnect()
            let subscription = await currentSubscription()
            // 로그인이 만료돼도 알림은 계속 온다 → 로그인하지 않고도 끌 수 있게 끄기 버튼은 남긴다
            if (!loggedIn) return setState(subscription && localStorage.getItem(OWNER_KEY) ? 'on' : 'hidden')
            if (subscription && localStorage.getItem(OWNER_KEY) !== userId) {
                await disconnect()
                subscription = null
            }
            checked = { at: Date.now(), permission: Notification.permission }
            if (isDemoAccount()) return setState('hidden')
            const { publicKey } = await api()
            if (!publicKey) return setState('hidden')
            if (Notification.permission === 'denied') return setState('denied')
            if (!subscription || Notification.permission !== 'granted') return setState('off')
            await connect(publicKey, subscription)
        } catch {
            // 보조 기능이라 화면에 오류를 띄우지 않는다. 다음에 화면으로 돌아올 때 다시 맞춘다
            checked = { at: 0, permission: null }
        }
    })
}

// 휴대폰 앱은 껐다 켜지 않고 이어서 열릴 때가 많다. 설정에서 권한을 바꾸고 돌아왔거나, 지난번에 실패했거나, 오래됐으면 다시 맞춘다
export function recheckPush() {
    if (!isSupported()) return
    if (checked.permission !== Notification.permission || Date.now() - checked.at > RECHECK_MS) return syncPush()
}

// 버튼을 누른 순간에 바로 불러야 한다 (아이폰은 누른 직후에만 허용 창을 띄워 준다)
export async function turnOnPush() {
    const permission = await Notification.requestPermission()
    if (permission === 'denied') return setState('denied')
    if (permission !== 'granted') return
    await inOrder(async () => {
        if (localStorage.getItem(OFF_KEY)) await disconnect()
        const { publicKey } = await api()
        if (!publicKey) return setState('hidden')
        await connect(publicKey, await currentSubscription())
    })
}

// 이 기기의 등록을 없앤다. 서버는 다음에 보낼 때 "없는 기기"라는 답을 받고 지운다
// 앞의 일이 느려도 기다리지 않고 바로 끈다. 등록하던 중이면 connect 가 표시를 보고 마저 없앤다
export async function turnOffPush() {
    if (isSupported()) {
        localStorage.setItem(OFF_KEY, 'true')
        const connecting = queue
        await (await currentSubscription())?.unsubscribe()
        await connecting
        await disconnect()
    }
    setState(localStorage.getItem('token') ? 'off' : 'hidden')
}
