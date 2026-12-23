import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiFetch } from '../api/auth'
import { readPhoto } from '../utils/ocrReader'
import { toPlainText } from '../utils/ocrText'
import '../ocr.css'

const MAX_BYTES = 20 * 1024 * 1024
const NOTE_LIMIT = 50_000 // 서버(MemberNoteController)의 본문 길이 제한

const DRAFT = 'boardspring:ocr-draft'

// 로그인하러 가거나 로그인이 만료되어 화면이 바뀌어도 고친 목록이 남게, 이 탭에만 보관한다.
// 다른 회원에게는 보이지 않게 주인을 함께 적는다 (로그인 전에 만든 목록은 로그인한 뒤에도 이어서 쓴다)
function readDraft() {
    try {
        const draft = JSON.parse(sessionStorage.getItem(DRAFT))
        if (!Array.isArray(draft?.items) || !Array.isArray(draft.unsure)) return null
        return !draft.owner || draft.owner === localStorage.getItem('userId') ? draft : null
    } catch { return null }
}

const withIds = lines => lines.map(line => ({ ...line, id: crypto.randomUUID() }))

// 사진 글자 추출 (/ocr). 읽기는 모두 브라우저 안에서 하고, "저장"을 눌렀을 때 글자만 서버로 보낸다
export default function OcrPage() {
    const [photo, setPhoto] = useState('')
    const [step, setStep] = useState('')
    const [draft] = useState(readDraft)
    const [owner] = useState(() => localStorage.getItem('userId')) // 만료되면 지워지므로 처음에 적어 둔다
    const [items, setItems] = useState(draft?.items ?? null)
    const [unsure, setUnsure] = useState(draft?.unsure ?? [])
    const [error, setError] = useState('')
    const [notice, setNotice] = useState('')
    const [saving, setSaving] = useState(false)
    const [savedText, setSavedText] = useState(null)
    const [over, setOver] = useState(false)
    const running = useRef(null)
    const loggedIn = !!localStorage.getItem('token')

    useEffect(() => () => running.current?.abort(), [])
    useEffect(() => {
        try {
            if (items?.length || unsure.length) sessionStorage.setItem(DRAFT, JSON.stringify({ owner, items: items ?? [], unsure }))
            else sessionStorage.removeItem(DRAFT)
        } catch { /* 보관하지 못해도 화면은 계속 쓴다 */ }
    }, [items, unsure, owner])
    useEffect(() => () => { if (photo) URL.revokeObjectURL(photo) }, [photo])

    const read = async file => {
        if (!file) return
        if (!file.type.startsWith('image/')) return setError('사진 파일만 읽을 수 있습니다.')
        if (file.size > MAX_BYTES) return setError('사진이 너무 큽니다. 20MB 이하로 골라 주세요.')
        if (items?.length && toPlainText(items) !== savedText
            && !window.confirm('지금 목록이 사라집니다. 새 사진을 읽을까요?')) return
        running.current?.abort()
        const control = new AbortController()
        running.current = control
        setPhoto(URL.createObjectURL(file))
        setItems(null)
        setUnsure([])
        setError('')
        setNotice('')
        setSavedText(null)
        try {
            const lines = withIds(await readPhoto(file, {
                signal: control.signal,
                onStep: text => { if (!control.signal.aborted) setStep(text) },
            }))
            if (control.signal.aborted) return
            setItems(lines.filter(line => line.sure))
            setUnsure(lines.filter(line => !line.sure))
        } catch (failure) {
            if (control.signal.aborted) return
            setError(failure?.message || '글자를 읽지 못했습니다. 다시 해 주세요.')
        }
        setStep('')
    }

    // 캡처한 그림을 Ctrl+V 로 바로 붙여 넣기
    useEffect(() => {
        const paste = event => {
            // 줄을 고치는 중에 글을 붙여 넣는 것은 막지 않는다 (엑셀은 글과 그림을 함께 복사한다)
            if (event.target.closest?.('input, textarea') && event.clipboardData?.getData('text/plain')) return
            const file = [...(event.clipboardData?.files ?? [])].find(one => one.type.startsWith('image/'))
            if (!file) return
            event.preventDefault()
            read(file)
        }
        window.addEventListener('paste', paste)
        return () => window.removeEventListener('paste', paste)
    })

    const pick = event => {
        const file = event.target.files[0]
        event.target.value = '' // 같은 사진을 다시 골라도 동작하게
        read(file)
    }
    const drop = event => {
        event.preventDefault()
        setOver(false)
        read(event.dataTransfer.files[0])
    }

    const change = (id, text) => setItems(now => now.map(item => item.id === id ? { ...item, text } : item))
    const remove = id => setItems(now => now.filter(item => item.id !== id))
    const add = (text = '') => setItems(now => [...now, { id: crypto.randomUUID(), text, sure: true }])
    const accept = line => {
        setUnsure(now => now.filter(item => item.id !== line.id))
        add(line.text)
    }

    const clear = () => {
        if (items.length && !window.confirm('목록을 모두 비울까요?')) return
        setPhoto('')
        setItems(null)
        setUnsure([])
        setNotice('')
        setError('')
    }

    const text = toPlainText(items ?? [])
    const count = text ? text.split('\n').length : 0

    const copy = async () => {
        setError('')
        try {
            await navigator.clipboard.writeText(text)
            setNotice(`${count}줄을 복사했습니다.`)
        } catch {
            setNotice('')
            setError('복사하지 못했습니다. 브라우저의 복사 권한을 확인해 주세요.')
        }
    }

    const save = async () => {
        if (saving) return
        setNotice('')
        if (text.length > NOTE_LIMIT) return setError('글자가 너무 많아 노트 하나에 담을 수 없습니다. 줄을 줄여 주세요.')
        setSaving(true)
        setError('')
        try {
            const day = new Date().toLocaleDateString('ko-KR')
            await apiFetch('/api/me/notes', {
                method: 'POST',
                body: JSON.stringify({ title: `사진 글자 목록 (${day})`, topic: '사진 글자 추출', body: text, tags: [] }),
            })
            setSavedText(text)
            setNotice('나의 학습노트에 저장했습니다.')
        } catch (failure) {
            setError(failure.message)
        } finally {
            setSaving(false)
        }
    }

    return (
        <div className="board-wrap ocr">
            <h2>사진 글자 추출</h2>
            <p className="muted">사진 속 글자를 읽어 한 줄씩 목록으로 만듭니다. 사진은 서버로 보내지 않고 이 브라우저 안에서만 읽습니다.</p>

            <label
                className={'ocr-drop' + (over ? ' over' : '')}
                onDragOver={event => { event.preventDefault(); setOver(true) }}
                onDragLeave={() => setOver(false)}
                onDrop={drop}
            >
                <strong>📷 사진 고르기</strong>
                <span className="muted">끌어다 놓거나, 캡처한 뒤 Ctrl+V 로 붙여 넣어도 됩니다.</span>
                <input type="file" accept="image/*" onChange={pick} />
            </label>

            {error && <p className="error" role="alert">{error}</p>}

            {(photo || items) && <div className={'ocr-work' + (photo ? '' : ' no-photo')}>
                {photo && <img className="ocr-photo" src={photo} alt="고른 사진" />}
                <section className="ocr-result" aria-label="읽은 글자">
                    {step && <p role="status">⏳ {step}</p>}
                    {items && <>
                        <h3>읽은 글자 {count}줄</h3>
                        {!items.length && <p className="muted">{unsure.length
                            ? '확실하게 읽은 줄이 없습니다. 아래에서 맞는 줄을 골라 넣어 주세요.'
                            : '글자를 찾지 못했습니다. 글자가 크게 보이도록 잘라서 다시 해 보세요.'}</p>}
                        <ol className="ocr-lines">
                            {items.map((item, index) => <li key={item.id}>
                                <span className="ocr-number">{index + 1}</span>
                                <input value={item.text} aria-label={`${index + 1}번째 줄`} onChange={event => change(item.id, event.target.value)} />
                                <button type="button" aria-label={`${index + 1}번째 줄 지우기`} onClick={() => remove(item.id)}>✕</button>
                            </li>)}
                        </ol>
                        {unsure.length > 0 && <details>
                            <summary>확실하지 않은 줄 {unsure.length}개</summary>
                            <ul className="ocr-lines ocr-unsure">
                                {unsure.map(line => <li key={line.id}>
                                    <span>{line.text}</span>
                                    <button type="button" aria-label={`${line.text} 목록에 넣기`} onClick={() => accept(line)}>목록에 넣기</button>
                                </li>)}
                            </ul>
                        </details>}
                        <div className="ocr-actions">
                            <button type="button" className="action-button secondary-button" onClick={() => add()}>+ 줄 추가</button>
                            <button type="button" className="action-button secondary-button" onClick={clear}>모두 비우기</button>
                            <button type="button" className="write-button" disabled={!count} onClick={copy}>전체 복사</button>
                            {loggedIn && <button type="button" className="action-button secondary-button" disabled={!count || saving || text === savedText} onClick={save}>
                                {saving ? '저장하는 중...' : '내 노트에 저장'}
                            </button>}
                        </div>
                        {!loggedIn && <p className="muted"><Link to="/login">로그인</Link>하면 나의 학습노트에 저장할 수 있습니다. 지금 목록은 이 탭에 남아 있으니, 로그인한 뒤 이 메뉴로 다시 오세요.</p>}
                        {notice && <p role="status">✅ {notice} {savedText !== null && text === savedText && <Link to="/me/notes">노트 보기</Link>}</p>}
                        <p className="muted">사람 이름과 숫자는 잘못 읽을 수 있으니 사진과 한 번 비교해 주세요.</p>
                    </>}
                </section>
            </div>}
        </div>
    )
}
