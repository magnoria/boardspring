import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { describeNotification, timeAgo } from '../utils/notification'
import { rememberAfterLogin, takeAfterLogin } from '../utils/afterLogin'
import '../notifications.css'

const POLL_MS = 60 * 1000

// 🔔 알림 종: 읽지 않은 수를 보여 주고, 누르면 최근 알림이 열린다
//  - 화면을 옮길 때, 탭으로 돌아올 때, 1분마다 읽지 않은 수를 다시 확인한다 (안 보는 탭은 쉼)
export default function NotificationBell() {
    const navigate = useNavigate()
    const { pathname, search, hash } = useLocation()
    const [count, setCount] = useState(0)
    const [open, setOpen] = useState(false)
    const [list, setList] = useState({ items: [], page: -1, last: true, loading: false, error: '' })
    const root = useRef(null)
    const button = useRef(null)
    const latestCount = useRef(0)
    const latestList = useRef(0)

    // 응답이 뒤바뀌어 와도 마지막 요청의 값만 쓴다. 실패하면 다음 확인 때 맞춰진다
    const refreshCount = useCallback(async () => {
        const request = ++latestCount.current
        try {
            const result = await apiFetch('/api/me/notifications/unread-count')
            if (request === latestCount.current) setCount(result.count)
        } catch { /* 종은 보조 기능이라 화면에 오류를 띄우지 않는다 */ }
    }, [])

    useEffect(() => { refreshCount() }, [pathname, refreshCount])

    // 휴대폰 알림을 눌러 들어온 주소(?notification=번호): 그 알림을 읽음으로 바꾸고 주소를 정리한다
    useEffect(() => {
        const params = new URLSearchParams(search)
        const id = params.get('notification')
        if (id === null) return
        rememberAfterLogin(pathname + search)   // 확인해 보니 로그인이 만료됐으면 로그인한 뒤 다시 온다
        params.delete('notification')
        navigate({ pathname, search: params.toString(), hash }, { replace: true })
        if (!/^\d+$/.test(id)) return
        apiFetch(`/api/me/notifications/${id}/read`, { method: 'PATCH' }).catch(() => {}).finally(() => {
            if (localStorage.getItem('token')) takeAfterLogin()
            refreshCount()
        })
    }, [pathname, search, hash, navigate, refreshCount])

    useEffect(() => {
        const check = () => { if (document.visibilityState === 'visible') refreshCount() }
        const timer = setInterval(check, POLL_MS)
        document.addEventListener('visibilitychange', check)
        window.addEventListener('boardspring:notifications-changed', refreshCount)
        return () => {
            clearInterval(timer)
            document.removeEventListener('visibilitychange', check)
            window.removeEventListener('boardspring:notifications-changed', refreshCount)
        }
    }, [refreshCount])

    useEffect(() => {
        if (!open) return
        const onPointer = event => { if (!root.current?.contains(event.target)) setOpen(false) }
        const onKey = event => {
            if (event.key !== 'Escape') return
            setOpen(false)
            button.current?.focus()
        }
        document.addEventListener('pointerdown', onPointer)
        document.addEventListener('keydown', onKey)
        return () => {
            document.removeEventListener('pointerdown', onPointer)
            document.removeEventListener('keydown', onKey)
        }
    }, [open])

    const load = async page => {
        const request = ++latestList.current
        setList(now => ({ ...now, loading: true, error: '' }))
        try {
            const result = await apiFetch(`/api/me/notifications?page=${page}&size=20`)
            if (request !== latestList.current) return
            setList(now => {
                // 그사이 새 알림이 와서 쪽이 밀리면 같은 알림이 또 올 수 있다
                const old = page === 0 ? [] : now.items
                const known = new Set(old.map(item => item.id))
                return { items: [...old, ...result.content.filter(item => !known.has(item.id))],
                    page, last: result.last, loading: false, error: '' }
            })
        } catch (error) {
            if (request === latestList.current) setList(now => ({ ...now, loading: false, error: error.message }))
        }
    }

    const toggle = () => {
        if (!open) {
            load(0)
            refreshCount()
        }
        setOpen(!open)
    }

    const markLocally = matches => setList(now => ({ ...now,
        items: now.items.map(item => matches(item) && !item.readAt ? { ...item, readAt: new Date().toISOString() } : item) }))

    const openItem = async item => {
        setOpen(false)
        navigate(item.targetPath)
        if (item.readAt) return
        try {
            await apiFetch(`/api/me/notifications/${item.id}/read`, { method: 'PATCH' })
        } catch { /* 읽음 표시가 실패하면 읽지 않은 채로 남는다 */ }
        refreshCount()
    }

    const readAll = async () => {
        try {
            await apiFetch('/api/me/notifications/read-all', { method: 'PATCH' })
            markLocally(() => true)
        } catch (error) {
            setList(now => ({ ...now, error: error.message }))
        }
        refreshCount()
    }

    return (
        <div className="bell" ref={root}>
            <button ref={button} type="button" className="bell-button" aria-expanded={open} onClick={toggle}
                    aria-label={count > 0 ? `알림, 읽지 않음 ${count}개` : '알림'}>
                <span aria-hidden="true">🔔</span>
                {count > 0 && <span className="bell-count" aria-hidden="true">{count > 99 ? '99+' : count}</span>}
            </button>

            {open && (
                <section className="bell-panel" aria-label="알림 목록">
                    <header>
                        <strong>알림</strong>
                        <button type="button" onClick={readAll} disabled={count === 0}>모두 읽음</button>
                    </header>
                    {list.items.length > 0 && (
                        <ul>
                            {list.items.map(item => {
                                const { icon, text } = describeNotification(item)
                                return (
                                    <li key={item.id}>
                                        <button type="button" className={item.readAt ? '' : 'unread'} onClick={() => openItem(item)}>
                                            <span aria-hidden="true">{icon}</span>
                                            <span>
                                                {!item.readAt && <span className="bell-sr">읽지 않음. </span>}
                                                {text}
                                                {item.detail && <b>{item.detail}</b>}
                                                <small>{timeAgo(item.createdAt)}</small>
                                            </span>
                                        </button>
                                    </li>
                                )
                            })}
                        </ul>
                    )}
                    {list.error && <p role="alert">{list.error}</p>}
                    {list.loading && <p role="status">불러오는 중...</p>}
                    {!list.loading && !list.error && list.items.length === 0 && <p>아직 알림이 없습니다.</p>}
                    {!list.loading && list.error && <button type="button" className="bell-more" onClick={() => load(0)}>다시 불러오기</button>}
                    {!list.loading && !list.error && !list.last && (
                        <button type="button" className="bell-more" onClick={() => load(list.page + 1)}>더 보기</button>
                    )}
                </section>
            )}
        </div>
    )
}
