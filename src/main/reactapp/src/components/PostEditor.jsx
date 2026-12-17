import { useEffect, useRef, useState } from 'react'
import LinkifiedText from './LinkifiedText'

// 글쓰기 폼 (글 작성 · 글 수정 · 공지 작성/수정 이 같이 씀)
//  - 제목: 크게, 글자 수 표시
//  - 내용: 쓰는 만큼 자동으로 늘어남, [작성 | 미리보기] 탭
//  - Ctrl + Enter 로 등록, 저장 안 한 채 나가려 하면 확인
//
//  props
//    kicker       제목 위 작은 글씨 (예: "자유게시판", "📌 공지사항")
//    heading      화면 제목 (예: "새 글 쓰기")
//    initial      { title, content }  — 수정할 때 원래 내용
//    submitLabel  버튼 글자 (예: "등록", "수정")
//    onSubmit     async ({ title, content }) => {}   실패하면 throw → 화면에 오류 표시
//    onCancel     () => {}
const TITLE_MAX = 200

function PostEditor({ kicker, heading, initial, submitLabel, onSubmit, onCancel }) {
    // 수정 화면은 원래 내용을 다 불러온 "뒤에" 이 폼을 그리므로, 처음 값으로 바로 채우면 됨
    const initialTitle = initial?.title ?? ''
    const initialContent = initial?.content ?? ''
    const [form, setForm] = useState({ title: initialTitle, content: initialContent })
    const [tab, setTab] = useState('write')         // 'write' | 'preview'
    const [saving, setSaving] = useState(false)
    const [error, setError] = useState('')
    const textareaRef = useRef(null)
    const savedRef = useRef(false)                  // 저장 끝났으면 "나가기 확인" 안 띄움

    const dirty = form.title !== initialTitle || form.content !== initialContent
    const ready = form.title.trim() !== '' && form.content.trim() !== ''

    // 내용 칸 높이를 글 길이에 맞춤
    useEffect(() => {
        const el = textareaRef.current
        if (!el) return
        el.style.height = 'auto'
        el.style.height = `${Math.max(el.scrollHeight, 280)}px`
    }, [form.content, tab])

    // 저장 안 한 채 새로고침·창 닫기 → 브라우저가 확인 창
    useEffect(() => {
        const warn = (e) => {
            if (dirty && !savedRef.current) e.preventDefault()
        }
        window.addEventListener('beforeunload', warn)
        return () => window.removeEventListener('beforeunload', warn)
    }, [dirty])

    const handleChange = (e) => setForm({ ...form, [e.target.name]: e.target.value })

    const submit = async () => {
        if (!ready || saving) return
        setSaving(true)
        setError('')
        try {
            await onSubmit({ title: form.title.trim(), content: form.content })
            savedRef.current = true
        } catch (err) {
            setError(err.message || '저장하지 못했습니다.')
        } finally {
            setSaving(false)
        }
    }

    const handleSubmit = (e) => {
        e.preventDefault()
        submit()
    }

    // Ctrl(맥은 ⌘) + Enter = 등록
    const handleKeyDown = (e) => {
        if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
            e.preventDefault()
            submit()
        }
    }

    const handleCancel = () => {
        if (dirty && !confirm('작성 중인 내용이 사라집니다. 나갈까요?')) return
        onCancel()
    }

    return (
        <form className="editor" onSubmit={handleSubmit} onKeyDown={handleKeyDown}>
            <header className="editor-head">
                {kicker && <p className="editor-kicker">{kicker}</p>}
                <h2>{heading}</h2>
            </header>

            <div className="editor-field">
                <input
                    className="editor-title"
                    name="title"
                    placeholder="제목을 입력하세요"
                    maxLength={TITLE_MAX}
                    value={form.title}
                    onChange={handleChange}
                    autoFocus
                    aria-label="제목"
                />
                <span className={'editor-count' + (form.title.length > TITLE_MAX - 20 ? ' warn' : '')}>
                    {form.title.length} / {TITLE_MAX}
                </span>
            </div>

            <div className="editor-tabs" role="tablist">
                <button type="button" role="tab" aria-selected={tab === 'write'}
                        className={tab === 'write' ? 'active' : ''} onClick={() => setTab('write')}>
                    ✏️ 작성
                </button>
                <button type="button" role="tab" aria-selected={tab === 'preview'}
                        className={tab === 'preview' ? 'active' : ''} onClick={() => setTab('preview')}>
                    👀 미리보기
                </button>
            </div>

            {tab === 'write' ? (
                <textarea
                    ref={textareaRef}
                    className="editor-body"
                    name="content"
                    placeholder={'내용을 입력하세요.\nhttps:// 로 시작하는 주소는 자동으로 링크가 됩니다.'}
                    value={form.content}
                    onChange={handleChange}
                    aria-label="내용"
                />
            ) : (
                <div className="editor-preview">
                    {form.title.trim() && <h3>{form.title}</h3>}
                    {form.content.trim() ? (
                        <p className="post-content"><LinkifiedText text={form.content} /></p>
                    ) : (
                        <p className="muted">아직 내용이 없습니다.</p>
                    )}
                </div>
            )}

            {error && <p className="error editor-error">{error}</p>}

            <footer className="editor-foot">
                <span className="editor-hint">
                    {form.content.length.toLocaleString()}자 · <kbd>Ctrl</kbd> + <kbd>Enter</kbd> 로 {submitLabel}
                </span>
                <div className="editor-actions">
                    <button type="button" className="action-button secondary-button" onClick={handleCancel}>
                        취소
                    </button>
                    <button type="submit" className="write-button" disabled={!ready || saving}>
                        {saving ? `${submitLabel} 중...` : submitLabel}
                    </button>
                </div>
            </footer>
        </form>
    )
}

export default PostEditor
