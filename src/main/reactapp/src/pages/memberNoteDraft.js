const prefix = 'boardspring:member-note-draft:'

export function draftKey(userId, noteId = 'new') {
  return `${prefix}${userId}:${noteId}`
}

export function readDraft(userId, noteId = 'new') {
  if (!userId) return null
  try {
    const saved = JSON.parse(localStorage.getItem(draftKey(userId, noteId)))
    return saved && typeof saved.title === 'string' && typeof saved.topic === 'string' &&
      typeof saved.body === 'string' ? saved : null
  } catch { return null }
}

export function writeDraft(userId, draft) {
  if (!userId || !draft) return
  try { localStorage.setItem(draftKey(userId, draft.id ?? 'new'), JSON.stringify(draft)) }
  catch { /* 저장 공간이 부족해도 편집 화면은 계속 사용한다. */ }
}

export function clearDraft(userId, noteId = 'new') {
  if (userId) localStorage.removeItem(draftKey(userId, noteId))
}
