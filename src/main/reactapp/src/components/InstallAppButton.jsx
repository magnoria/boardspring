import { useRef, useState, useSyncExternalStore } from 'react'
import { installGuide, isInstalled, openInstallPrompt, subscribeInstall } from '../utils/appInstall'

export default function InstallAppButton() {
    const installed = useSyncExternalStore(subscribeInstall, () => isInstalled())
    const [guideOpen, setGuideOpen] = useState(false)
    const busy = useRef(false)
    if (installed) return null

    const install = async () => {
        // 설치 창이 떠 있는 동안 또 누르면 무시한다
        if (busy.current) return
        busy.current = true
        const prompted = await openInstallPrompt()
        busy.current = false
        setGuideOpen(open => !prompted && !open)
    }

    return (
        <>
            <button type="button" className="side-link side-button" aria-expanded={guideOpen} onClick={install}>
                📲 앱으로 설치
            </button>
            {/* 칸은 늘 두고 글만 바꿔야 화면 낭독기가 읽어 준다 */}
            <div role="status">
                {guideOpen && <p className="install-guide">{installGuide(navigator)}</p>}
            </div>
        </>
    )
}
