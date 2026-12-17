import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { apiFetch } from "../api/auth";
import { formatDate, isAdmin } from "../utils/notice";

// 관리자 전용 파일 보관함
// 서버 API: GET/POST /api/admin/files, GET /api/admin/files/{id}/download, DELETE /api/admin/files/{id}
// ※ 일반 회원에게 메뉴를 숨기는 건 화면일 뿐, 실제 보호는 서버(/api/admin/** → ADMIN 만)가 함
const BASE_URL = import.meta.env.VITE_API_BASE_URL
const MAX_SIZE = 1024 * 1024 * 1024   // 서버 제한과 같게 (1GB)

const formatSize = (bytes) => {
    if (bytes < 1024) return `${bytes} B`
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
    if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
    return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
}

const fileIcon = (name = '') => {
    const ext = name.split('.').pop().toLowerCase()
    if (['png', 'jpg', 'jpeg', 'gif', 'webp', 'svg', 'bmp'].includes(ext)) return '🖼️'
    if (['pdf'].includes(ext)) return '📕'
    if (['zip', '7z', 'rar', 'tar', 'gz'].includes(ext)) return '🗜️'
    if (['xls', 'xlsx', 'csv'].includes(ext)) return '📊'
    if (['doc', 'docx', 'hwp', 'hwpx', 'txt', 'md'].includes(ext)) return '📄'
    if (['ppt', 'pptx'].includes(ext)) return '📽️'
    if (['mp4', 'mov', 'avi', 'mkv'].includes(ext)) return '🎞️'
    if (['mp3', 'wav', 'm4a'].includes(ext)) return '🎵'
    return '📁'
}

// 서버 오류 응답 { "message": "..." } 에서 문장만 꺼냄
const readError = (status, text) => {
    try {
        const msg = JSON.parse(text).message
        if (msg) return msg
    } catch {
        // JSON 이 아님
    }
    if (status === 401 || status === 403) return '관리자만 사용할 수 있습니다. 관리자 계정으로 다시 로그인하세요.'
    if (status === 413) return '요청이 너무 큽니다.'
    return `요청 실패 (${status})`
}

// ===== 큰 파일 나눠 올리기 =====
// Cloudflare 무료 터널은 요청 하나에 약 100MB 까지만 받으므로, 파일을 조각(서버가 정함, 20MB)으로 잘라 차례로 보냄
// 조각 하나가 실패하면 그 조각만 최대 3번 다시 보냄
function sendChunk(url, blob, onProgress, xhrRef) {
    return new Promise((resolve, reject) => {
        const xhr = new XMLHttpRequest()
        xhrRef.current = xhr
        xhr.open('PUT', url)
        const token = localStorage.getItem('token')
        if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`)
        xhr.setRequestHeader('Content-Type', 'application/octet-stream')
        xhr.upload.onprogress = (e) => onProgress(e.loaded)
        xhr.onload = () => {
            if (xhr.status >= 200 && xhr.status < 300) resolve()
            else {
                const error = new Error(readError(xhr.status, xhr.responseText))
                error.status = xhr.status
                reject(error)
            }
        }
        xhr.onerror = () => reject(new Error('네트워크 오류'))
        xhr.onabort = () => {
            const error = new Error('취소했습니다.')
            error.aborted = true
            reject(error)
        }
        xhr.send(blob)
    })
}

async function uploadInChunks(file, memo, { onProgress, xhrRef, cancelRef, onStart }) {
    const start = await apiFetch('/api/admin/files/uploads', {
        method: 'POST',
        body: JSON.stringify({ name: file.name, size: file.size, memo }),
    })
    onStart(start.uploadId)
    let done = 0
    for (let i = 0; i < start.totalChunks; i++) {
        const from = i * start.chunkSize
        const blob = file.slice(from, Math.min(from + start.chunkSize, file.size))
        for (let attempt = 1; ; attempt++) {
            if (cancelRef.current) throw Object.assign(new Error('취소했습니다.'), { aborted: true })
            try {
                await sendChunk(`${BASE_URL}/api/admin/files/uploads/${start.uploadId}/chunks/${i}`, blob,
                    (loaded) => onProgress(done + loaded), xhrRef)
                break
            } catch (error) {
                // 취소, 권한 없음(401/403), 서버가 거절한 요청(400)은 다시 보내도 같음
                if (error.aborted || [400, 401, 403].includes(error.status) || attempt >= 3) throw error
                await new Promise((r) => setTimeout(r, 1500 * attempt))
            }
        }
        done += blob.size
        onProgress(done)
    }
    return apiFetch(`/api/admin/files/uploads/${start.uploadId}/complete`, { method: 'POST' })
}

// 받기: 서버가 5분짜리 받기 주소를 만들어 주면 브라우저가 직접 내려받음
// (1GB 를 fetch 로 받으면 브라우저 메모리에 통째로 올라가므로)
async function downloadFile(file) {
    const { url } = await apiFetch(`/api/admin/files/${file.id}/download-link`, { method: 'POST' })
    const a = document.createElement('a')
    a.href = `${BASE_URL}${url}`
    a.rel = 'noopener'
    document.body.appendChild(a)
    a.click()
    a.remove()
}

const formatTime = (sec) => {
    if (!isFinite(sec) || sec <= 0) return ''
    if (sec < 60) return `${Math.ceil(sec)}초`
    if (sec < 3600) return `${Math.floor(sec / 60)}분 ${Math.ceil(sec % 60)}초`
    return `${Math.floor(sec / 3600)}시간 ${Math.ceil((sec % 3600) / 60)}분`
}

function AdminFilesPage() {
    const admin = isAdmin()
    const [files, setFiles] = useState([])
    const [loading, setLoading] = useState(true)
    const [message, setMessage] = useState('')
    const [notice, setNotice] = useState('')

    const [picked, setPicked] = useState(null)
    const [memo, setMemo] = useState('')
    const [progress, setProgress] = useState(null)   // null = 올리는 중 아님
    const [speed, setSpeed] = useState('')
    const xhrRef = useRef(null)
    const cancelRef = useRef(false)
    const uploadIdRef = useRef(null)
    const [dragging, setDragging] = useState(false)
    const [busyId, setBusyId] = useState(null)
    const inputRef = useRef(null)

    const load = async () => {
        try {
            setFiles(await apiFetch('/api/admin/files'))
            setMessage('')
        } catch (error) {
            setMessage(error.status === 403 || error.status === 401
                ? '관리자만 볼 수 있습니다. 관리자 계정으로 다시 로그인하세요.'
                : error.message)
            setFiles([])
        } finally {
            setLoading(false)
        }
    }

    useEffect(() => {
        if (admin) load()
    }, [admin])

    const pick = (file) => {
        setNotice('')
        if (!file) return
        if (file.size > MAX_SIZE) {
            setMessage(`"${file.name}" 은(는) ${formatSize(file.size)} 입니다. 1GB 이하만 올릴 수 있습니다.`)
            setPicked(null)
            return
        }
        setMessage('')
        setPicked(file)
    }

    const handleDrop = (e) => {
        e.preventDefault()
        setDragging(false)
        pick(e.dataTransfer.files?.[0])
    }

    // 올리는 동안 창을 닫으려 하면 경고
    useEffect(() => {
        if (progress === null) return
        const warn = (e) => { e.preventDefault(); e.returnValue = '' }
        window.addEventListener('beforeunload', warn)
        return () => window.removeEventListener('beforeunload', warn)
    }, [progress])

    const handleUpload = async (e) => {
        e.preventDefault()
        if (!picked || progress !== null) return
        setProgress(0)
        setSpeed('')
        setMessage('')
        cancelRef.current = false
        uploadIdRef.current = null
        const began = Date.now()
        const total = picked.size
        try {
            const saved = await uploadInChunks(picked, memo.trim(), {
                xhrRef,
                cancelRef,
                onStart: (id) => { uploadIdRef.current = id },
                onProgress: (sent) => {
                    setProgress(Math.min(100, Math.floor((sent / total) * 100)))
                    const sec = (Date.now() - began) / 1000
                    if (sec > 1 && sent > 0) {
                        const rate = sent / sec
                        setSpeed(`${formatSize(rate)}/s · 남은 시간 약 ${formatTime((total - sent) / rate) || '곧 끝'}`)
                    }
                },
            })
            setNotice(`"${saved.name}" (${formatSize(saved.size)}) 을(를) 올렸습니다.`)
            setPicked(null)
            setMemo('')
            if (inputRef.current) inputRef.current.value = ''
            load()
        } catch (error) {
            setMessage(error.aborted ? '올리기를 취소했습니다.' : `올리지 못했습니다: ${error.message}`)
            // 서버에 남은 임시 조각 지우기
            if (uploadIdRef.current) {
                apiFetch(`/api/admin/files/uploads/${uploadIdRef.current}`, { method: 'DELETE' }).catch(() => {})
            }
        } finally {
            setProgress(null)
            setSpeed('')
            xhrRef.current = null
        }
    }

    const handleCancel = () => {
        cancelRef.current = true
        xhrRef.current?.abort()
    }

    const handleDownload = async (file) => {
        setBusyId(file.id)
        try {
            await downloadFile(file)
        } catch (error) {
            setMessage(error.message)
        } finally {
            setBusyId(null)
        }
    }

    const handleDelete = async (file) => {
        if (!confirm(`"${file.name}" 을(를) 삭제할까요? 되돌릴 수 없습니다.`)) return
        try {
            await apiFetch(`/api/admin/files/${file.id}`, { method: 'DELETE' })
            setNotice(`"${file.name}" 을(를) 삭제했습니다.`)
            load()
        } catch (error) {
            setMessage(error.message)
        }
    }

    // 화면에서도 먼저 막음 (일반 회원이 주소를 직접 쳐서 들어온 경우)
    if (!admin) {
        return (
            <div className="board-wrap">
                <h2>🗂️ 관리자 파일함</h2>
                <p className="error">관리자만 볼 수 있는 페이지입니다.</p>
                <Link to="/" className="secondary-button">게시판으로</Link>
            </div>
        )
    }

    const totalSize = files.reduce((sum, f) => sum + f.size, 0)

    return (
        <div className="board-wrap">
            <div className="board-head">
                <h2>🗂️ 관리자 파일함</h2>
                <span className="files-summary">{files.length}개 · {formatSize(totalSize)}</span>
            </div>
            <p className="files-lead">관리자만 올리고 받을 수 있습니다. 일반 회원과 방문자에게는 메뉴도 보이지 않고, 주소를 알아도 서버가 막습니다.</p>

            <form className="files-upload" onSubmit={handleUpload}>
                <label
                    className={'drop-zone' + (dragging ? ' dragging' : '') + (picked ? ' picked' : '')}
                    onDragOver={(e) => { e.preventDefault(); setDragging(true) }}
                    onDragLeave={() => setDragging(false)}
                    onDrop={handleDrop}
                >
                    <input ref={inputRef} type="file" onChange={(e) => pick(e.target.files?.[0])} disabled={progress !== null} />
                    {picked ? (
                        <>
                            <span className="drop-icon">{fileIcon(picked.name)}</span>
                            <strong>{picked.name}</strong>
                            <small>{formatSize(picked.size)} · 다른 파일을 고르려면 다시 누르세요</small>
                        </>
                    ) : (
                        <>
                            <span className="drop-icon">📤</span>
                            <strong>파일을 끌어다 놓거나 눌러서 고르세요</strong>
                            <small>한 번에 한 파일 · 1GB 이하 (큰 파일은 나눠서 올라갑니다)</small>
                        </>
                    )}
                </label>

                <div className="files-upload-row">
                    <input
                        type="text"
                        className="files-memo"
                        placeholder="메모 (선택) — 예: 12월 회의 자료"
                        maxLength={500}
                        value={memo}
                        onChange={(e) => setMemo(e.target.value)}
                        disabled={progress !== null}
                    />
                    <button type="submit" className="write-button" disabled={!picked || progress !== null}>
                        {progress !== null ? `올리는 중 ${progress}%` : '⬆️ 올리기'}
                    </button>
                </div>

                {progress !== null && (
                    <div className="upload-status">
                        <div className="progress"><div className="progress-bar" style={{ width: `${progress}%` }} /></div>
                        <div className="upload-status-row">
                            <small>{speed || '준비 중...'}</small>
                            <button type="button" className="secondary-button" onClick={handleCancel}>취소</button>
                        </div>
                    </div>
                )}
            </form>

            {message && <p className="error">{message}</p>}
            {notice && <p className="success">{notice}</p>}

            <table className="board-table card-table files-table">
                <thead>
                    <tr>
                        <th>파일</th>
                        <th className="col-size">크기</th>
                        <th className="col-writer">올린 사람</th>
                        <th className="col-date">올린 날</th>
                        <th className="col-actions">받기 / 삭제</th>
                    </tr>
                </thead>
                <tbody>
                    {loading ? (
                        <tr><td colSpan="5" className="empty">불러오는 중...</td></tr>
                    ) : files.length === 0 ? (
                        <tr><td colSpan="5" className="empty">아직 올린 파일이 없습니다.</td></tr>
                    ) : (
                        files.map((file) => (
                            <tr key={file.id}>
                                <td className="title-cell" data-label="파일">
                                    <span className="file-name">{fileIcon(file.name)} {file.name}</span>
                                    {file.memo && <small className="file-memo">{file.memo}</small>}
                                </td>
                                <td data-label="크기">{formatSize(file.size)}</td>
                                <td data-label="올린 사람">{file.uploaderName}</td>
                                <td data-label="올린 날">{formatDate(file.createdAt)}</td>
                                <td className="cell-actions" data-label="받기 / 삭제">
                                    <button className="write-button" onClick={() => handleDownload(file)} disabled={busyId === file.id}>
                                        {busyId === file.id ? '준비 중...' : '⬇️ 받기'}
                                    </button>{' '}
                                    <button className="secondary-button" onClick={() => handleDelete(file)}>
                                        삭제
                                    </button>
                                </td>
                            </tr>
                        ))
                    )}
                </tbody>
            </table>
        </div>
    )
}

export default AdminFilesPage
