import { useEffect, useState } from 'react'
import { apiFetch, apiFetchResponse } from '../api/auth'
import './StudyNotesPage.css'

const endpoint = '/api/admin/study-notes'
const emptyNote = { title: '', topic: '', body: '', tags: [], attachments: [] }

function Preview({ body }) {
    return <div className="study-preview">{body.split(/^\s*```[^\n]*$/m).map((part, index) =>
        index % 2 ? <pre key={index}><code>{part.trim()}</code></pre> :
            <div key={index}>{part.trim().split('\n').map((line, row) => {
                const heading = /^(#{1,3})\s+(.+)$/.exec(line)
                if (heading) {
                    const Tag = 'h' + (heading[1].length + 2)
                    return <Tag key={row}>{heading[2]}</Tag>
                }
                const bullet = /^[-*] (.*)$/.exec(line)
                return <div className="study-line" key={row}>{bullet ? '• ' + bullet[1] : line || '\u00a0'}</div>
            })}</div>
    )}</div>
}

function NoteEditor({ id, onSaved, onDenied }) {
    const [draft, setDraft] = useState(id === 'new' ? emptyNote : null)
    const [editing, setEditing] = useState(id === 'new')
    const [saving, setSaving] = useState(false)
    const [error, setError] = useState('')
    const [tagsInput, setTagsInput] = useState('')
    const [uploading, setUploading] = useState(false)

    useEffect(() => {
        setTagsInput((draft?.tags || []).join(', '))
    }, [draft?.id, draft?.tags])

    useEffect(() => {
        if (id === 'new') return
        const controller = new AbortController()
        apiFetch(endpoint + '/' + id, { signal: controller.signal })
            .then(setDraft)
            .catch(error => {
                if (!controller.signal.aborted) {
                    if (error.status === 403) onDenied(true)
                    else if (error.status === 401) setError('로그인 세션을 갱신하지 못했습니다. 다시 로그인해 주세요.')
                    else setError('노트를 불러오지 못했습니다.')
                }
            })
        return () => controller.abort()
    }, [id, onDenied])

    async function save(event) {
        event.preventDefault()
        if (saving) return
        if (![draft.title, draft.topic, draft.body].every(value => value.trim())) {
            setError('제목, 주제, 내용을 모두 입력하세요.')
            return
        }
        setSaving(true)
        setError('')
        try {
            const note = await apiFetch(id === 'new' ? endpoint : endpoint + '/' + id, {
                method: id === 'new' ? 'POST' : 'PUT',
                body: JSON.stringify({ ...draft, tags: tagsInput.split(',').map(tag => tag.trim()).filter(Boolean) }),
            })
            setDraft(note)
            setEditing(false)
            onSaved(note, id)
        } catch (error) {
            if (error.status === 403) onDenied(true)
            else if (error.status === 401) setError('로그인 세션을 갱신하지 못했습니다. 다시 로그인해 주세요.')
            else setError('저장하지 못했습니다. 입력한 내용을 확인한 뒤 다시 시도하세요.')
        } finally {
            setSaving(false)
        }
    }

    async function upload(event) {
        const file = event.target.files?.[0]
        if (!file || !draft.id) return
        setUploading(true)
        setError('')
        try {
            const form = new FormData()
            form.append('file', file)
            const response = await apiFetchResponse(endpoint + '/' + draft.id + '/attachments', {
                method: 'POST',
                body: form,
            })
            if (!response.ok) throw new Error('upload failed')
            const attachment = await response.json()
            setDraft(current => ({ ...current, attachments: [...current.attachments, attachment] }))
        } catch {
            setError('파일을 올리지 못했습니다.')
        } finally {
            setUploading(false)
            event.target.value = ''
        }
    }

    async function download(file) {
        const response = await apiFetchResponse('/api/admin/files/' + file.id + '/download')
        if (!response.ok) {
            setError('파일을 내려받지 못했습니다.')
            return
        }
        const url = URL.createObjectURL(await response.blob())
        const link = document.createElement('a')
        link.href = url
        link.download = file.name
        link.click()
        setTimeout(() => URL.revokeObjectURL(url), 1000)
    }

    async function detach(file) {
        try {
            await apiFetch(endpoint + '/' + draft.id + '/attachments/' + file.id, { method: 'DELETE' })
            setDraft(current => ({ ...current, attachments: current.attachments.filter(item => item.id !== file.id) }))
        } catch {
            setError('첨부를 해제하지 못했습니다.')
        }
    }

    const attachments = <div className="study-attachments">
        <h4>첨부 파일</h4>
        {(draft?.attachments || []).map(file => <div key={file.id}>
            <button type="button" onClick={() => download(file)}>{file.name}</button>
            <button type="button" onClick={() => detach(file)} aria-label={file.name + ' 첨부 해제'}>×</button>
        </div>)}
        {draft?.id && <label>파일 추가<input type="file" onChange={upload} disabled={uploading} /></label>}
        {!draft?.id && <p>노트를 저장한 뒤 파일을 첨부할 수 있습니다.</p>}
    </div>

    if (!draft) return <p className="study-loading" role="status">{error || '노트를 불러오는 중…'}</p>
    if (!editing) return <article className="study-reading">
        <header className="study-reading-header">
            <div className="study-reading-meta">
                <span className="study-topic">{draft.topic}</span>
                <span className="study-updated">최근 수정 {new Date(draft.updatedAt).toLocaleDateString('ko-KR')}</span>
            </div>
            <button type="button" className="secondary-button study-edit-button" onClick={() => setEditing(true)}>
                <span aria-hidden="true">✎</span> 노트 수정
            </button>
        </header>
        <h3 className="study-reading-title">{draft.title}</h3>
        <div className="study-reading-tags">{(draft.tags || []).map(tag => <span className="study-tag" key={tag}>#{tag}</span>)}</div>
        <div className="study-reading-body"><Preview body={draft.body} /></div>
        {attachments}
    </article>

    return <form className="study-form" onSubmit={save}>
        <div className="study-editor-heading">
            <span className="study-section-label">{id === 'new' ? 'NEW NOTE' : 'EDIT NOTE'}</span>
            <h3>{id === 'new' ? '새 학습 노트 작성' : '노트 내용 수정'}</h3>
            <p>제목과 주제를 정하고, 나중에 찾기 쉽도록 태그를 더해 보세요.</p>
        </div>
        <fieldset disabled={saving}>
            <label>제목<input required maxLength={120} value={draft.title}
                onChange={e => setDraft({ ...draft, title: e.target.value })} /></label>
            <label>주제<input required maxLength={60} value={draft.topic} placeholder="예: Spring Boot"
                onChange={e => setDraft({ ...draft, topic: e.target.value })} /></label>
            <label>태그 (쉼표로 구분)<input value={tagsInput} onChange={e => setTagsInput(e.target.value)}
                placeholder="예: Java, 백엔드" /></label>
            <p className="study-publish-hint">프로젝트 소개에 표시하려면 <strong>프로젝트소개</strong> 태그를 넣고 본문에 <strong>## 프로젝트 소개 요약</strong> 문단을 작성하세요. 이 문단의 앞 240자만 공개됩니다.</p>
            <label>내용<textarea required maxLength={50000} rows={14} value={draft.body}
                onChange={e => setDraft({ ...draft, body: e.target.value })}
                aria-describedby="study-format" /></label>
            <p id="study-format"># 제목, - 목록, 백틱 세 개로 묶은 코드 블록을 사용할 수 있습니다.</p>
            <button className="primary-button" type="submit">{saving ? '저장 중…' : '저장'}</button>
        </fieldset>
        {error && <p role="alert">{error}</p>}
        {draft.body && <details className="study-preview-toggle"><summary>미리 보기</summary><Preview body={draft.body} />
        </details>}
        {attachments}
    </form>
}

export default function StudyNotesPage() {
    const [notes, setNotes] = useState(null)
    const [selected, setSelected] = useState(null)
    const [search, setSearch] = useState('')
    const [topic, setTopic] = useState('')
    const [denied, setDenied] = useState(localStorage.getItem('role') !== 'ADMIN')
    const [error, setError] = useState('')

    useEffect(() => {
        if (denied) return
        const controller = new AbortController()
        const timer = setTimeout(() => apiFetch(endpoint + '?q=' + encodeURIComponent(search.trim()), { signal: controller.signal }).then(setNotes).catch(error => {
            if (controller.signal.aborted) return
            if (error.status === 403) setDenied(true)
            else if (error.status === 401) setError('로그인 세션을 갱신하지 못했습니다. 다시 로그인해 주세요.')
            else setError('노트 목록을 불러오지 못했습니다. 페이지를 다시 열어 주세요.')
        }), 250)
        return () => {
            clearTimeout(timer)
            controller.abort()
        }
    }, [denied, search])

    function saved(note, editorId) {
        const { id, title, topic, updatedAt, tags } = note
        setNotes(previous => [{ id, title, topic, updatedAt, tags }, ...previous.filter(item => item.id !== id)])
        setSelected(current => current === editorId ? id : current)
        setSearch('')
        setTopic('')
    }

    if (denied) return <p className="board-wrap" role="alert">관리자 계정으로 로그인하면 학습 노트를 볼 수 있습니다.</p>

    const topics = [...new Set((notes ?? []).map(note => note.topic))].sort((a, b) => a.localeCompare(b, 'ko'))
    const visible = (notes ?? []).filter(note => !topic || note.topic === topic)

    return <section className="board-wrap study-notes">
        <header className="study-header">
            <div className="study-page-heading">
                <span className="study-section-label"><span className="study-kicker-dot" /> ADMIN LEARNING SPACE</span>
                <h2>학습 노트</h2>
                <p>배운 내용을 차곡차곡 기록하고, 필요할 때 빠르게 찾아보세요.</p>
            </div>
            <button type="button" className="primary-button study-new-button" disabled={!notes} onClick={() => setSelected('new')}>
                <span aria-hidden="true">＋</span> 새 노트
            </button>
        </header>
        <div className="study-layout">
            <aside className="study-index" aria-label="노트 목록">
                <div className="study-index-heading">
                    <div><span className="study-section-label">YOUR LIBRARY</span><h3>노트 모아보기</h3></div>
                    <span className="study-note-count" aria-label={`노트 ${notes?.length ?? 0}개`}>{notes ? notes.length : '—'}</span>
                </div>
                <label className="study-filter-label">노트 검색<input type="search" placeholder="제목, 본문, 태그 검색" value={search} onChange={e => setSearch(e.target.value)} /></label>
                <label className="study-filter-label">주제별 보기<select value={topic} onChange={e => setTopic(e.target.value)}>
                    <option value="">모든 주제</option>
                    {topics.map(item => <option key={item}>{item}</option>)}
                </select></label>
                {error && <p role="alert">{error}</p>}
                {!notes && !error && <p className="study-loading" role="status">노트를 불러오는 중…</p>}
                {notes && visible.length === 0 && <p className="study-list-empty">{notes.length ? '검색 결과가 없습니다.' : '아직 작성한 노트가 없습니다.'}</p>}
                <ul>{visible.map(note => <li key={note.id}>
                    <button type="button" aria-pressed={selected === note.id} onClick={() => setSelected(note.id)}>
                        <span className="study-index-topic">{note.topic}</span>
                        <strong>{note.title}</strong>
                        <small><span>{new Date(note.updatedAt).toLocaleDateString('ko-KR')}</span>{(note.tags || []).length > 0 && <span>{(note.tags || []).slice(0, 2).map(tag => '#' + tag).join(' ')}</span>}</small>
                    </button>
                </li>)}</ul>
            </aside>
            <div className="study-content">
                {selected == null ? <div className="study-empty-state">
                    <span className="study-empty-icon" aria-hidden="true">✦</span>
                    <span className="study-section-label">A SPACE TO LEARN</span>
                    <h3>오늘 배운 것을 기록해 보세요</h3>
                    <p>왼쪽에서 노트를 선택하거나 새 노트를 만들어 학습 내용을 정리할 수 있습니다.</p>
                    <button type="button" className="secondary-button" disabled={!notes} onClick={() => setSelected('new')}>＋ 새 노트 시작하기</button>
                </div> :
                    <NoteEditor key={selected} id={selected} onSaved={saved} onDenied={setDenied} />}
            </div>
        </div>
    </section>
}
