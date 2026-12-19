import { useEffect, useMemo, useState } from "react";
import { createStatusLoader } from "./statusLoader";
import { apiFetch } from "../api/auth";

// 관리자 화면: 서버 상태 (WSL 운영 환경을 한눈에)
// 서버 API: GET /api/admin/status — API·DB·디스크·백업·systemd 서비스
// API 가 응답했다는 것 자체가 "API 살아 있음"이고, 응답이 없으면 API 칸을 빨간색으로 보여 줌
const REFRESH_MS = 30_000

const LEVELS = {
    OK: { icon: '🟢', text: '정상' },
    WARN: { icon: '🟡', text: '주의' },
    DOWN: { icon: '🔴', text: '문제' },
    UNKNOWN: { icon: '⚪', text: '확인 불가' },
}

const formatTime = (t) => (t ? t.slice(0, 19).replace('T', ' ') : '-')

const formatBytes = (bytes) => {
    if (bytes == null) return '-'
    const units = ['B', 'KB', 'MB', 'GB', 'TB']
    let value = bytes
    let i = 0
    while (value >= 1024 && i < units.length - 1) {
        value /= 1024
        i++
    }
    return `${value.toFixed(i === 0 ? 0 : 1)} ${units[i]}`
}

const formatDuration = (seconds) => {
    const d = Math.floor(seconds / 86400)
    const h = Math.floor((seconds % 86400) / 3600)
    const m = Math.floor((seconds % 3600) / 60)
    if (d > 0) return `${d}일 ${h}시간`
    if (h > 0) return `${h}시간 ${m}분`
    return m > 0 ? `${m}분` : '1분 미만'
}

// "3시간 전", "21시간 뒤" 처럼
const relative = (t) => {
    if (!t) return ''
    const diff = (new Date(t).getTime() - Date.now()) / 1000
    const abs = Math.abs(diff)
    const text = abs < 3600 ? `${Math.max(1, Math.round(abs / 60))}분` : abs < 86400 ? `${Math.round(abs / 3600)}시간` : `${Math.round(abs / 86400)}일`
    return diff < 0 ? `${text} 전` : `${text} 뒤`
}

function Level({ level }) {
    const l = LEVELS[level] || LEVELS.UNKNOWN
    return <span className={`status-level ${(level || 'UNKNOWN').toLowerCase()}`}>{l.icon} {l.text}</span>
}

function Card({ title, level, children }) {
    return (
        <section className={`status-card ${(level || 'UNKNOWN').toLowerCase()}`}>
            <div className="status-card-head">
                <h3>{title}</h3>
                <Level level={level} />
            </div>
            <dl className="status-rows">{children}</dl>
        </section>
    )
}

function Row({ label, children }) {
    return (
        <>
            <dt>{label}</dt>
            <dd>{children}</dd>
        </>
    )
}

function AdminStatusPage() {
    const [data, setData] = useState(null)
    const [roundTrip, setRoundTrip] = useState(null)
    const [error, setError] = useState('')
    const [loading, setLoading] = useState(false)
    const [lastTry, setLastTry] = useState(null)

    const [denied, setDenied] = useState(false)
    const loader = useMemo(() => createStatusLoader(apiFetch, result => {
        if ('data' in result) setData(result.data)
        setDenied(Boolean(result.denied))
        setRoundTrip(result.roundTrip ?? null)
        setError(result.error || '')
        setLastTry(new Date())
        setLoading(false)
    }), [])

    function load() {
        setLoading(true)
        loader.load()
    }

    useEffect(() => {
        if (denied) return
        const refresh = () => {
            setLoading(true)
            loader.load()
        }
        const initial = setTimeout(refresh, 0)
        const timer = setInterval(refresh, REFRESH_MS)
        return () => {
            clearTimeout(initial)
            clearInterval(timer)
            loader.cancel()
        }
    }, [loader, denied])

    const apiDown = Boolean(error) && !denied

    const overall = apiDown ? 'DOWN' : data?.overall
    const { api, db, disk, backup, services } = data || {}
    // df 의 Use% 와 같은 계산 (root 예약 공간은 빼고)
    const diskUsedRatio = disk && disk.usedBytes + disk.usableBytes > 0 ? disk.usedBytes / (disk.usedBytes + disk.usableBytes) : null

    return (
        <div className="board-wrap status-wrap">
            <div className="status-top">
                <div>
                    <h2>서버 상태</h2>
                    <p className="files-lead">
                        WSL 서버의 API·DB·디스크·백업·서비스를 모아 봅니다. 30초마다 저절로 새로 고칩니다.
                    </p>
                </div>
                <button className="secondary-button" onClick={load} disabled={loading}>
                    {loading ? '확인 중…' : '🔄 지금 확인'}
                </button>
            </div>

            {(data || apiDown) && (
                <div className={`status-banner ${(overall || 'UNKNOWN').toLowerCase()}`}>
                    <strong><Level level={overall} /></strong>
                    <span>
                        {overall === 'OK' && '모든 항목이 정상입니다.'}
                        {overall === 'WARN' && '살펴볼 항목이 있습니다. 노란 칸을 확인하세요.'}
                        {overall === 'DOWN' && '문제가 있는 항목이 있습니다. 빨간 칸을 확인하세요.'}
                    </span>
                    <small>
                        확인 {lastTry ? lastTry.toLocaleTimeString('ko-KR', { hour12: false }) : '-'}
                        {data && ` · 서버 기준 ${formatTime(data.checkedAt)}`}
                    </small>
                </div>
            )}

            {error && <p role="alert" className="error">{error}{apiDown && data && " 아래는 마지막으로 확인한 값입니다."}</p>}

            {data && (
                <div className={'status-grid' + (apiDown ? ' stale' : '')}>
                    <Card title="🚀 API (Spring Boot)" level={apiDown ? 'DOWN' : api.level}>
                        <Row label="응답 시간">{roundTrip != null ? `${roundTrip} ms (브라우저 → 서버 → 브라우저)` : '응답 없음'}</Row>
                        <Row label="켜진 시각">{formatTime(api.startedAt)}</Row>
                        <Row label="켜진 지">{formatDuration(api.uptimeSeconds)}</Row>
                        <Row label="메모리">
                            {formatBytes(api.heapUsed)} / {formatBytes(api.heapMax)}
                        </Row>
                        <Row label="Java · 설정">{api.javaVersion} · {api.profile}</Row>
                    </Card>

                    <Card title="🐘 DB" level={db.level}>
                        {db.message ? (
                            <Row label="상태">{db.message}</Row>
                        ) : (
                            <>
                                <Row label="연결">SELECT 1 → {db.latencyMs} ms</Row>
                                <Row label="버전">{db.version}</Row>
                                <Row label="DB 크기">{formatBytes(db.sizeBytes)}</Row>
                            </>
                        )}
                    </Card>

                    <Card title="💽 디스크" level={disk.level}>
                        <Row label="남은 양">
                            {formatBytes(disk.usableBytes)} / {formatBytes(disk.totalBytes)}
                        </Row>
                        {diskUsedRatio != null && (
                            <Row label="사용">
                                <div className="status-meter" aria-label={`디스크 ${Math.round(diskUsedRatio * 100)}% 사용`}>
                                    <div style={{ width: `${Math.max(1, diskUsedRatio * 100)}%` }} />
                                </div>
                                <span className="status-meter-text">{(diskUsedRatio * 100).toFixed(1)}% 사용</span>
                            </Row>
                        )}
                        <Row label="기준 폴더"><code>{disk.path}</code></Row>
                    </Card>

                    <Card title="💾 DB 백업" level={backup.level}>
                        <Row label="마지막 백업">
                            {formatTime(backup.lastRunAt)}
                            {backup.lastRunAt && <small className="status-sub">{relative(backup.lastRunAt)}</small>}
                        </Row>
                        <Row label="결과">{backup.result === 'success' ? '성공' : backup.result || '-'}</Row>
                        <Row label="다음 백업">
                            {formatTime(backup.nextRunAt)}
                            {backup.nextRunAt && <small className="status-sub">{relative(backup.nextRunAt)}</small>}
                        </Row>
                        {backup.message && <Row label="알림">{backup.message}</Row>}
                        <Row label="방식">매일 03:00 · DB + 파일함 · 14일 보관</Row>
                    </Card>

                    <section className="status-card wide">
                        <div className="status-card-head">
                            <h3>⚙️ 서비스 (systemd)</h3>
                        </div>
                        <ul className="status-services">
                            {services.map((s) => (
                                <li key={s.unit}>
                                    <Level level={s.level} />
                                    <span className="status-service-name">
                                        {s.label}
                                        <code>{s.unit}</code>
                                    </span>
                                    <span className="status-service-since">
                                        {s.state === 'active' && s.since ? `${relative(s.since)}부터 실행 중` : s.state}
                                    </span>
                                </li>
                            ))}
                        </ul>
                    </section>
                </div>
            )}
        </div>
    )
}

export default AdminStatusPage

