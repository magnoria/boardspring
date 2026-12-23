// 사진 글자 추출에서 쓰는 순수 계산 (화면·브라우저 기능 없음 → node 시험 가능)

export const SURE = 60 // 이 점수(0~100)보다 낮으면 "확실하지 않은 줄"로 따로 보여 준다

// 회색 값(0~255) 배열. 투명한 곳은 흰색으로 본다
export function toGray(rgba) {
    const gray = new Uint8ClampedArray(rgba.length / 4)
    for (let i = 0, p = 0; p < gray.length; i += 4, p++) {
        const alpha = rgba[i + 3] / 255
        gray[p] = (rgba[i] * 0.299 + rgba[i + 1] * 0.587 + rgba[i + 2] * 0.114) * alpha + 255 * (1 - alpha)
    }
    return gray
}

// 가장 넓게 쓰인 밝기 = 바탕색. 그늘 때문에 조금씩 다른 밝기도 한데 모아서 센다
export function backgroundOf(gray) {
    const count = new Uint32Array(256)
    for (const value of gray) count[value]++
    let best = 0, most = -1
    for (let value = 0; value < 256; value++) {
        let near = 0
        for (let other = Math.max(0, value - 6); other <= Math.min(255, value + 6); other++) near += count[other]
        if (near > most || (near === most && count[value] > count[best])) { most = near; best = value }
    }
    return best
}

// 절반 넘는 점이 어두우면 어두운 바탕의 그림
function isDark(gray) {
    let dark = 0
    for (const value of gray) if (value < 128) dark++
    return dark > gray.length / 2
}

// 바탕과 다른 점들을 서로 붙은 것끼리 묶는다. labels[점] = 묶음 번호 (0 은 바탕)
function findShapes(gray, width, height, background) {
    const labels = new Int32Array(gray.length)
    const isInk = p => Math.abs(gray[p] - background) >= 12
    const stack = new Int32Array(gray.length)
    const shapes = []
    for (let start = 0; start < gray.length; start++) {
        if (labels[start] || !isInk(start)) continue
        const label = shapes.length + 1
        let top = 0, area = 0, x0 = width, x1 = 0, y0 = height, y1 = 0
        stack[top++] = start
        labels[start] = label
        while (top) {
            const p = stack[--top], x = p % width, y = (p - x) / width
            area++
            if (x < x0) x0 = x
            if (x > x1) x1 = x
            if (y < y0) y0 = y
            if (y > y1) y1 = y
            for (let ny = Math.max(0, y - 1); ny <= Math.min(height - 1, y + 1); ny++) {
                for (let nx = Math.max(0, x - 1); nx <= Math.min(width - 1, x + 1); nx++) {
                    const next = ny * width + nx
                    if (!labels[next] && isInk(next)) { labels[next] = label; stack[top++] = next }
                }
            }
        }
        shapes.push({ label, x0, x1, y0, y1, width: x1 - x0 + 1, height: y1 - y0 + 1, area })
    }
    return { shapes, labels }
}

// 프로필 사진·동그란 표시처럼 글자가 아닌 덩어리를 바탕색으로 지운 회색 그림을 돌려준다
export function erasePictures(gray, width, height) {
    const background = backgroundOf(gray)
    const { shapes, labels } = findShapes(gray, width, height, background)
    const heights = shapes.map(shape => shape.height).filter(size => size >= 8).sort((a, b) => a - b)
    const cleaned = gray.slice()
    if (!heights.length) return cleaned
    const letter = heights[Math.floor(heights.length / 2)]
    for (const shape of shapes) {
        const small = Math.min(shape.width, shape.height)
        const ratio = shape.width / shape.height
        // 화면을 둘러싼 테두리: 안쪽에 글자가 있으므로 선만 지운다
        const frame = shape.width > width / 2 || shape.height > height / 2
        const picture = small >= letter * 2
        // 속이 꽉 찬 동그라미·네모 (이름 옆의 "나" 표시 같은 것)
        const badge = small >= letter * 0.9 && small >= 14 && ratio > 0.8 && ratio < 1.25
            && shape.area / (shape.width * shape.height) > 0.6
        if (!frame && !picture && !badge) continue
        for (let y = shape.y0; y <= shape.y1; y++) {
            for (let p = y * width + shape.x0; p <= y * width + shape.x1; p++) {
                if (!frame || labels[p] === shape.label) cleaned[p] = background
            }
        }
    }
    return cleaned
}

// 자리마다 바탕 밝기가 다른 그림(색깔 말풍선, 그늘진 사진)을 흰 바탕의 검은 글자로 바꾼다
export function evenLight(gray, width, height) {
    const dark = isDark(gray)
    const reach = Math.max(12, Math.round(Math.min(width, height) / 24))
    const sum = new Float64Array((width + 1) * (height + 1))
    for (let y = 0; y < height; y++) {
        let row = 0
        for (let x = 0; x < width; x++) {
            row += gray[y * width + x]
            sum[(y + 1) * (width + 1) + x + 1] = sum[y * (width + 1) + x + 1] + row
        }
    }
    const even = new Uint8ClampedArray(gray.length)
    for (let y = 0; y < height; y++) {
        const top = Math.max(0, y - reach), bottom = Math.min(height, y + reach + 1)
        for (let x = 0; x < width; x++) {
            const left = Math.max(0, x - reach), right = Math.min(width, x + reach + 1)
            const total = sum[bottom * (width + 1) + right] - sum[top * (width + 1) + right]
                - sum[bottom * (width + 1) + left] + sum[top * (width + 1) + left]
            const around = total / ((bottom - top) * (right - left))
            const ink = dark ? gray[y * width + x] - around : around - gray[y * width + x]
            even[y * width + x] = 255 - Math.max(0, ink - 12) * 2.5
        }
    }
    return even
}

export function cleanLine(text) {
    return text.normalize('NFC').replace(/\s+/g, ' ').trim()
}

const letters = text => (text.match(/[\p{L}\p{N}]/gu) ?? []).length

const sameRow = (a, b) => Math.min(a.y1, b.y1) - Math.max(a.y0, b.y0) > Math.min(a.y1 - a.y0, b.y1 - b.y0) * 0.4

const widthOf = box => box.x1 - box.x0

// 한두 글자짜리 영문은 그림을 글자로 잘못 본 것일 때가 많다
const isScrap = text => letters(text) <= 2 && !/[가-힣\d]/.test(text)

// 여러 번 읽은 결과를 하나로 만든다. 가장 잘 읽힌 것을 바탕으로 삼고, 거기 없는 줄만 다른 결과에서 채운다
//  reads: [[{ text, confidence, box: { x0, y0, x1, y1 } }]]
export function mergeReads(reads) {
    const score = lines => lines.reduce((total, line) => total + letters(line.text) * (line.confidence - SURE), 0)
    const ranked = reads
        .map(lines => lines.map(line => ({ ...line, text: cleanLine(line.text) }))
            .filter(line => letters(line.text) && (line.confidence >= SURE || !isScrap(line.text))))
        .sort((a, b) => score(b) - score(a))
    const isSure = line => line.confidence >= SURE && !isScrap(line.text)
    const kept = []
    // 확실한 줄을 모두 채운 뒤에 확실하지 않은 줄을 채운다
    for (const sure of [true, false]) {
        // 같은 줄이라도 옆 칸이면 다른 글이다. 가로로도 많이 겹칠 때만 이미 읽은 것으로 본다
        const alreadyRead = (read, line) => {
            if (!sameRow(read.box, line.box)) return false
            const [a, b] = [read.box, line.box]
            const across = Math.min(a.x1, b.x1) - Math.max(a.x0, b.x0)
            if (across <= 0) return false // 옆 칸
            // 이미 읽은 글에 부스러기 한두 글자만 더 붙은 줄도 새로운 글이 아니다
            if (line.text.includes(read.text) && letters(line.text) - letters(read.text) <= 2) return true
            return across > (sure ? Math.min(widthOf(a), widthOf(b)) : widthOf(b)) * 0.4
        }
        for (const lines of ranked) {
            const before = kept.slice()
            for (const line of lines) {
                if (isSure(line) === sure && !before.some(read => alreadyRead(read, line))) kept.push(line)
            }
        }
    }
    // 위에서 아래로, 같은 줄 안에서는 왼쪽에서 오른쪽으로
    const rows = []
    for (const line of kept.sort((a, b) => a.box.y0 - b.box.y0)) {
        const row = rows.at(-1)
        if (row && sameRow(row[0].box, line.box)) row.push(line)
        else rows.push([line])
    }
    return rows.flatMap(row => row.sort((a, b) => a.box.x0 - b.box.x0))
        .map(line => ({ text: line.text, sure: isSure(line) }))
}

// 긴 화면 캡처를 나눌 자리. 글자가 가장 적은 가로줄에서 잘라서 글자가 반으로 갈리지 않게 한다
//  even: evenLight 결과 (흰 바탕의 검은 글자).  돌려주는 값: [[시작, 끝], ...]
export function splitTall(even, width, height) {
    const target = Math.round(width * 1.5)
    if (height <= target * 1.6) return [[0, height]]
    const ink = new Float64Array(height)
    for (let y = 0; y < height; y++) {
        for (let x = 0; x < width; x++) ink[y] += 255 - even[y * width + x]
    }
    const parts = []
    let start = 0
    while (height - start > target * 1.3) {
        const middle = start + target, reach = Math.round(target * 0.25)
        let from = middle - reach, best = from, bestLength = 0
        let least = Infinity
        for (let y = middle - reach; y <= middle + reach; y++) least = Math.min(least, ink[y])
        // 가장 넓은 빈틈의 한가운데
        for (let y = from; y <= middle + reach + 1; y++) {
            if (y <= middle + reach && ink[y] <= least + width * 0.5) continue
            if (y - from > bestLength) { bestLength = y - from; best = from + Math.floor((y - from) / 2) }
            from = y + 1
        }
        parts.push([start, best])
        start = best
    }
    return [...parts, [start, height]]
}

// 복사·저장할 글. 빈 줄은 뺀다
export function toPlainText(items) {
    return items.map(item => item.text.trim()).filter(Boolean).join('\n')
}
