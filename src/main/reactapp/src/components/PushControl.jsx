import { useState, useSyncExternalStore } from 'react'
import { isInstalled, subscribeInstall } from '../utils/appInstall'
import { PUSH_FAILED_MESSAGE, pushState, subscribePush, syncPush, turnOffPush, turnOnPush } from '../utils/push'

const LATER_KEY = 'pushPromptLater'
const GUIDES = {
    install: '아이폰은 먼저 "앱으로 설치"를 한 뒤, 홈 화면의 magnoria 앱을 열어 알림을 켜 주세요.',
    denied: '이 사이트의 알림이 막혀 있습니다. 휴대폰이나 브라우저 설정에서 magnoria 알림을 허용한 뒤 이 버튼을 다시 눌러 주세요.',
}

function usePushSwitch() {
    const state = useSyncExternalStore(subscribePush, pushState)
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState('')
    const run = async work => {
        setBusy(true)
        setError('')
        try {
            await work()
        } catch (failed) {
            // 브라우저의 영어 오류(DOMException)는 그대로 보여 주지 않는다
            setError(failed.status ? failed.message : PUSH_FAILED_MESSAGE)
        } finally {
            setBusy(false)
        }
    }
    return { state, busy, error, turnOn: () => run(turnOnPush), turnOff: () => run(turnOffPush) }
}

// 메뉴의 "알림 받기 / 알림 끄기"
export function PushMenuButton() {
    const { state, busy, error, turnOn, turnOff } = usePushSwitch()
    const [guideOpen, setGuideOpen] = useState(false)
    if (state === 'hidden') return null

    const press = async () => {
        if (state === 'on') return turnOff()
        if (state === 'off') return turnOn()
        // 설정에서 허용하고 돌아왔을 수 있다
        await syncPush()
        if (pushState() !== state) return
        setGuideOpen(!guideOpen)
    }
    const guide = GUIDES[state]
    const text = error || (guideOpen && guide)
    return (
        <>
            <button type="button" className="side-link side-button" disabled={busy} onClick={press}
                    aria-expanded={guide ? guideOpen : undefined}>
                {state === 'on' ? '🔕 이 기기 알림 끄기' : '🔔 이 기기로 알림 받기'}
            </button>
            <div role="status">{text && <p className="install-guide">{text}</p>}</div>
        </>
    )
}

// 앱으로 처음 열었을 때 한 번 권한다. "나중에"를 누르면 메뉴에서만 켤 수 있다
export function PushPrompt() {
    const { state, busy, error, turnOn } = usePushSwitch()
    const installed = useSyncExternalStore(subscribeInstall, () => isInstalled())
    const [later, setLater] = useState(() => localStorage.getItem(LATER_KEY) === 'true')
    const [pressed, setPressed] = useState(false)
    // 누른 뒤에는 결과를 읽을 수 있게 칸을 남겨 둔다
    if (!installed || later || (state !== 'off' && !(pressed && (state === 'on' || state === 'denied')))) return null

    const result = state === 'on' ? '알림을 켰습니다. 메뉴에서 언제든 끌 수 있습니다.' : state === 'denied' ? GUIDES.denied : ''
    const dismiss = () => {
        localStorage.setItem(LATER_KEY, 'true')
        setLater(true)
    }
    return (
        <section className="push-prompt" aria-label="이 기기로 알림 받기">
            {!result && <p><strong>앱을 닫아 두어도 알림을 받을까요?</strong> 새 댓글과 일정 소식을 이 기기로 알려 드립니다.</p>}
            <div className="push-result" role="status">{result}</div>
            <div className="push-actions">
                {!result && <button type="button" className="action-button" disabled={busy} onClick={() => { setPressed(true); turnOn() }}>알림 받기</button>}
                <button type="button" className="action-button secondary-button" disabled={busy} onClick={dismiss}>{result ? '닫기' : '나중에'}</button>
            </div>
            {error && <p role="alert">{error}</p>}
        </section>
    )
}
