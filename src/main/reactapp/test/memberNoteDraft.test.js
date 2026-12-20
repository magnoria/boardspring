import test from 'node:test'
import assert from 'node:assert/strict'
import { clearDraft, readDraft, writeDraft, draftKey } from '../src/pages/memberNoteDraft.js'

test('회원과 노트별 임시 내용이 분리되고 저장 후 제거된다', () => {
  const values = new Map()
  globalThis.localStorage = {
    getItem: key => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: key => values.delete(key),
  }
  const draft = { title: '학습 중', topic: 'Java', body: '새로고침 뒤에도 남을 내용', tags: ['복습'] }
  writeDraft('member-1', draft)
  assert.deepEqual(readDraft('member-1'), draft)
  assert.equal(readDraft('member-2'), null)
  assert.equal(readDraft('member-1', 5), null)
  clearDraft('member-1')
  assert.equal(readDraft('member-1'), null)
  values.set(draftKey('member-1'), '{broken')
  assert.equal(readDraft('member-1'), null)
})
