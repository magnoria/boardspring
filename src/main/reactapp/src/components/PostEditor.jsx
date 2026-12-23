import { useCallback, useEffect, useRef, useState } from 'react'
import LinkifiedText from './LinkifiedText'
import { clearPostDraft, readPostDraft, writePostDraft } from '../utils/postDraft'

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
//    draftKey     있으면 쓰는 동안 이 이름으로 임시저장하고, 다시 열면 이어서 쓴다
//    contentMax   내용 최대 글자 수 (없으면 제한 없음)
const TITLE_MAX = 200

function PostEditor({ kicker, heading, initial, submitLabel, onSubmit, onCancel, draftKey = null, contentMax = Infinity }) {
    // 수정 화면은 원래 내용을 다 불러온 "뒤에" 이 폼을 그리므로, 처음 값으로 바로 채우면 됨
    const initialTitle = initial?.title ?? ''
    const initialContent = initial?.content ?? ''
    const [restored, setRestored] = useState(() => readPostDraft(draftKey))
    const [form, setForm] = useState(() => ({ title: restored?.title ?? initialTitle, content: restored?.content ?? initialContent }))
    const [draftSaved, setDraftSaved] = useState(Boolean(restored))
    // 임시저장한 뒤에 다른 곳에서 글이 바뀌었으면, 이대로 저장할 때 그 내용이 지워진다
    const outdated = Boolean(restored?.base) && (restored.base.title !== initialTitle || restored.base.content !== initialContent)
    const [tab, setTab] = useState('write')         // 'write' | 'preview'
    const [saving, setSaving] = useState(false)
    const [error, setError] = useState('')
    const textareaRef = useRef(null)
    const savedRef = useRef(false)                  // 저장 끝났으면 "나가기 확인" 안 띄움

    const dirty = form.title !== initialTitle || form.content !== initialContent
    const tooLong = form.content.length > contentMax
    const ready = form.title.trim() !== '' && form.content.trim() !== '' && !tooLong

    // 다른 탭이 임시저장을 지우거나 바꿨을 수 있으므로, 나갈 때는 실제로 저장된 내용을 확인한다
    const draftStored = useCallback(() => {
        const saved = readPostDraft(draftKey)
        return saved?.title === form.title && saved?.content === form.content
    }, [draftKey, form])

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
            if (dirty && !savedRef.current && !draftStored()) e.preventDefault()
        }
        window.addEventListener('beforeunload', warn)
        return () => window.removeEventListener('beforeunload', warn)
    }, [dirty, draftStored])

    const handleChange = (e) => {
        const next = { ...form, [e.target.name]: e.target.value }
        setForm(next)
        if (next.title === initialTitle && next.content === initialContent) {
            clearPostDraft(draftKey)
            setDraftSaved(false)
        } else {
            setDraftSaved(writePostDraft(draftKey, { ...next, base: restored?.base ?? { title: initialTitle, content: initialContent } }))
        }
    }

    const discardDraft = () => {
        if (!confirm('임시저장한 내용을 지울까요?')) return
        clearPostDraft(draftKey)
        setForm({ title: initialTitle, content: initialContent })
        setRestored(null)
        setDraftSaved(false)
    }

    const submit = async () => {
        if (!ready || saving) return
        setSaving(true)
        setError('')
        try {
            await onSubmit({ title: form.title.trim(), content: form.content })
            savedRef.current = true
            clearPostDraft(draftKey)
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
        if (dirty && !draftStored() && !confirm('작성 중인 내용이 사라집니다. 나갈까요?')) return
        onCancel()
    }

    return (
        <form className="editor" onSubmit={handleSubmit} onKeyDown={handleKeyDown}>
            <header className="editor-head">
                {kicker && <p className="editor-kicker">{kicker}</p>}
                <h2>{heading}</h2>
            </header>

            {restored && (
                <div className="editor-draft" role="status">
                    <span>
                        📝 임시저장한 내용을 불러왔습니다.
                        {outdated && ' 그 뒤에 글이 다른 곳에서 수정되었습니다. 이대로 저장하면 그 수정이 사라집니다.'}
                    </span>
                    <button type="button" className="link-button" onClick={discardDraft}>{initial ? '원래 글로 되돌리기' : '지우고 새로 쓰기'}</button>
                </div>
            )}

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

            {/* 붙여 넣은 글이 말없이 잘리지 않도록, 입력은 받고 등록만 막는다 */}
            {tooLong && <p className="error editor-error" role="alert">내용은 {contentMax.toLocaleString()}자까지 쓸 수 있습니다. {(form.content.length - contentMax).toLocaleString()}자를 줄여 주세요.</p>}
            {error && <p className="error editor-error">{error}</p>}

            <footer className="editor-foot">
                <span className="editor-hint">
                    {form.content.length.toLocaleString()}자 · {draftSaved && '임시저장됨 · '}<kbd>Ctrl</kbd> + <kbd>Enter</kbd> 로 {submitLabel}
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
