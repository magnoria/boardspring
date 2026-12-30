// 휴대폰 알림을 받는 서비스 워커. 앱을 닫아 두어도 브라우저가 이 파일을 깨워 알림을 띄운다
//  - 화면 파일은 저장하지 않는다(fetch 처리 없음) → 배포한 뒤 옛 화면이 나올 일이 없다
self.addEventListener('install', () => self.skipWaiting())

self.addEventListener('push', event => {
    let message = {}
    try {
        message = event.data?.json() ?? {}
    } catch { /* 읽지 못해도 알림은 띄워야 한다 (안 띄우면 브라우저가 권한을 거둘 수 있음) */ }
    event.waitUntil(Promise.all([
        self.registration.showNotification(message.title || '새 알림이 있습니다', {
            body: message.body || '',
            icon: '/icons/app-v1-192.png',
            badge: '/icons/badge-v1-96.png',
            tag: message.id ? `notification-${message.id}` : 'notice',
            data: { path: message.path, id: message.id },
        }),
        // 열려 있는 화면의 알림 종도 바로 맞춘다
        openWindows().then(windows => windows.forEach(client => client.postMessage({ type: 'notifications-changed' }))),
    ]))
})

self.addEventListener('notificationclick', event => {
    event.notification.close()
    const { path, id } = event.notification.data ?? {}
    // 우리 사이트 안의 주소만 연다
    const url = new URL(typeof path === 'string' && /^\/(?!\/)/.test(path) ? path : '/', self.location.origin)
    if (id) url.searchParams.set('notification', id)
    const target = url.pathname + url.search
    event.waitUntil(openWindows().then(async windows => {
        if (windows.length === 0) return self.clients.openWindow(target)
        // 이미 열려 있으면 새로 띄우지 않고 그 화면을 앞으로 가져와 이동시킨다
        const client = windows.find(one => one.focused) ?? windows[0]
        const focused = await client.focus()
        ;(focused ?? client).postMessage({ type: 'open', target })
    }))
})

function openWindows() {
    return self.clients.matchAll({ type: 'window', includeUncontrolled: true })
}
