import test from 'node:test'
import assert from 'node:assert/strict'
import { backgroundOf, cleanLine, erasePictures, evenLight, mergeReads, splitTall, toGray, toPlainText } from '../src/utils/ocrText.js'

const line = (text, confidence, y, x = 0) => ({ text, confidence, box: { x0: x, x1: x + 100, y0: y, y1: y + 20 } })
const canvas = (width, height, value) => new Uint8ClampedArray(width * height).fill(value)
const paint = (gray, width, x0, y0, w, h, value) => {
    for (let y = y0; y < y0 + h; y++) gray.fill(value, y * width + x0, y * width + x0 + w)
}

test('투명한 점은 흰색으로 본다', () => {
    assert.deepEqual([...toGray([0, 0, 0, 0, 0, 0, 0, 255])], [255, 0])
})

test('프로필 사진은 지우고 글자와 바깥 테두리 안쪽은 남긴다', () => {
    const w = 200, h = 200, gray = canvas(w, h, 255)
    for (let i = 0; i < 6; i++) paint(gray, w, 80 + i * 14, 40, 3, 16, 0) // 글자 획
    paint(gray, w, 20, 20, 50, 50, 90) // 사진
    paint(gray, w, 2, 2, 190, 1, 0) // 테두리
    paint(gray, w, 2, 2, 1, 190, 0)
    const cleaned = erasePictures(gray, w, h)
    assert.equal(backgroundOf(cleaned), 255)
    assert.equal(cleaned[40 * w + 40], 255)
    assert.equal(cleaned[2 * w + 50], 255)
    assert.equal(cleaned[45 * w + 81], 0)
    assert.equal(gray[40 * w + 40], 90) // 원본은 그대로
})

test('빈 그림도 오류 없이 지나간다', () => {
    assert.deepEqual([...erasePictures(canvas(4, 4, 200), 4, 4)], [...canvas(4, 4, 200)])
    assert.deepEqual(mergeReads([[], []]), [])
})

test('바탕색이 다른 곳의 글자도 진하게 남긴다', () => {
    const w = 100, h = 60, gray = canvas(w, h, 180)
    paint(gray, w, 50, 0, 50, 60, 230)
    paint(gray, w, 20, 25, 3, 10, 30)
    paint(gray, w, 75, 25, 3, 10, 30)
    const even = evenLight(gray, w, h)
    assert.equal(even[30 * w + 21], 0)
    assert.equal(even[30 * w + 76], 0)
    assert.equal(even[10 * w + 5], 255)
})

test('가장 잘 읽힌 결과를 바탕으로 빠진 줄만 채운다', () => {
    const merged = mergeReads([
        [line('박민식', 93, 100), line('유왕우', 93, 200)],
        [line('읍이', 10, 0), line('박민', 80, 100)],
        [line('상범', 90, 0), line('aN', 85, 300)],
    ])
    assert.deepEqual(merged, [
        { text: '상범', sure: true }, { text: '박민식', sure: true },
        { text: '유왕우', sure: true }, { text: 'aN', sure: false },
    ])
})

test('기호만 있는 줄은 버리고 자모가 풀린 글자는 합친다', () => {
    assert.deepEqual(mergeReads([[line('| = _', 95, 0)]]), [])
    assert.equal(cleanLine(' 한글   둘 '.normalize('NFD')), '한글 둘')
})

test('복사하거나 저장할 글은 빈 줄을 뺀다', () => {
    const items = [{ text: ' 가 ' }, { text: ' ' }, { text: '*나*' }]
    assert.equal(toPlainText(items), '가\n*나*')
})

test('구석의 검은 여백이 있어도 종이 색을 바탕으로 고른다', () => {
    const gray = canvas(100, 100, 0)
    for (let y = 0; y < 90; y++) for (let x = 0; x < 100; x++) gray[y * 100 + x] = 200 + x % 12
    const background = backgroundOf(gray)
    assert.ok(background >= 200 && background <= 211)
    assert.equal(evenLight(gray, 100, 100)[50 * 100 + 50], 255)
})

test('같은 줄의 옆 칸은 남기고 왼쪽부터 늘어놓는다', () => {
    const merged = mergeReads([[line('이름표', 90, 12)], [line('홍길동', 90, 10, 400)], [line('이름', 70, 12)]])
    assert.deepEqual(merged.map(item => item.text), ['이름표', '홍길동'])
})

test('짧은 조각이 더 긴 줄을 숨기지 않는다', () => {
    const long = { text: '합계 12,000원', confidence: 40, box: { x0: 0, x1: 400, y0: 0, y1: 20 } }
    const short = { text: '합계', confidence: 70, box: { x0: 0, x1: 60, y0: 0, y1: 20 } }
    assert.deepEqual(mergeReads([[short], [long]]).map(item => [item.text, item.sure]), [['합계', true], ['합계 12,000원', false]])
})

test('부스러기 글자가 붙은 줄과 확실하지 않은 짧은 영문은 보여 주지 않는다', () => {
    const wide = { text: '0 이윤석', confidence: 20, box: { x0: 0, x1: 900, y0: 0, y1: 20 } }
    assert.deepEqual(mergeReads([[line('이윤석', 95, 0, 500)], [wide, line('ry', 30, 100), line('TV', 90, 200)]]),
        [{ text: '이윤석', sure: true }, { text: 'TV', sure: false }])
})

test('긴 캡처는 글자 사이 빈 곳에서 빠짐없이 나눈다', () => {
    const w = 100, h = 1000, even = canvas(w, h, 255)
    for (let y = 5; y + 20 < h; y += 40) paint(even, w, 10, y, 60, 20, 0)
    const parts = splitTall(even, w, h)
    assert.ok(parts.length > 4)
    assert.equal(parts[0][0], 0)
    assert.equal(parts.at(-1)[1], h)
    parts.slice(1).forEach(([start], index) => {
        assert.equal(start, parts[index][1])
        assert.equal(even[start * w + 30], 255)
    })
    assert.deepEqual(splitTall(even.slice(0, w * 200), w, 200), [[0, 200]])
})

test('옆 칸 글이 앞 칸 글을 포함해도 남긴다', () => {
    assert.deepEqual(mergeReads([[line('3', 90, 0)], [line('3층', 90, 0, 300)]]).map(item => item.text), ['3', '3층'])
})
