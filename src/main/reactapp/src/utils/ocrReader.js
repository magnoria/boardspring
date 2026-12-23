import { OCR_FILES } from './ocrFiles'
import { backgroundOf, erasePictures, evenLight, mergeReads, splitTall, toGray } from './ocrText'

const MAX_AREA = 2000 * 1500 // 휴대폰 사진(4000x3000)은 이 넓이로 줄여서 읽는다
const TALL = 2.4 // 세로가 가로의 이 배수보다 길면 긴 화면 캡처로 보고, 줄이지 않고 나누어 읽는다
const TALL_AREA = 16_000_000 // 휴대폰 브라우저가 다룰 수 있는 캔버스 넓이
const SMALL_SIDE = 1200 // 이보다 작은 그림은 1.5배로 키워서도 읽는다
const START_LIMIT = 60_000 // 파일을 다 받은 뒤 도구가 켜지기를 기다리는 시간(ms)
const MIN_TILT = 0.004 // 라디안. 이보다 덜 기울었으면 그대로 둔다
const MAX_TILT = 0.15 // 약 9도. 이보다 크면 잘못 잰 것으로 본다

function makeCanvas(width, height) {
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    return canvas
}

function grayCanvas(gray, width, height, scale) {
    const canvas = makeCanvas(width, height)
    const context = canvas.getContext('2d')
    const image = context.createImageData(width, height)
    for (let p = 0, i = 0; p < gray.length; p++, i += 4) {
        image.data[i] = image.data[i + 1] = image.data[i + 2] = gray[p]
        image.data[i + 3] = 255
    }
    context.putImageData(image, 0, 0)
    if (scale === 1) return canvas
    const bigger = makeCanvas(Math.round(width * scale), Math.round(height * scale))
    const target = bigger.getContext('2d')
    target.imageSmoothingQuality = 'high'
    target.drawImage(canvas, 0, 0, bigger.width, bigger.height)
    return bigger
}

// 기울기만큼 돌려서 반듯하게 만든 그림. 모서리가 잘리지 않게 조금 넓힌다
function straighten({ gray, width, height }, tilt) {
    const cos = Math.cos(tilt), sin = Math.abs(Math.sin(tilt))
    const wide = Math.ceil(width * cos + height * sin), tall = Math.ceil(height * cos + width * sin)
    const context = makeCanvas(wide, tall).getContext('2d', { willReadFrequently: true })
    const background = backgroundOf(gray)
    context.fillStyle = `rgb(${background} ${background} ${background})`
    context.fillRect(0, 0, wide, tall)
    context.translate(wide / 2, tall / 2)
    context.rotate(tilt)
    context.drawImage(grayCanvas(gray, width, height, 1), -width / 2, -height / 2)
    return { gray: toGray(context.getImageData(0, 0, wide, tall).data), width: wide, height: tall }
}

async function loadGray(file) {
    let bitmap
    try {
        bitmap = await createImageBitmap(file)
    } catch {
        throw new Error('이 사진은 열 수 없습니다. JPG나 PNG 사진으로 다시 골라 주세요.')
    }
    const shrink = Math.min(1, Math.sqrt((bitmap.height > bitmap.width * TALL ? TALL_AREA : MAX_AREA) / (bitmap.width * bitmap.height)))
    const width = Math.max(1, Math.round(bitmap.width * shrink))
    const height = Math.max(1, Math.round(bitmap.height * shrink))
    const context = makeCanvas(width, height).getContext('2d', { willReadFrequently: true })
    context.drawImage(bitmap, 0, 0, width, height)
    bitmap.close()
    return { gray: toGray(context.getImageData(0, 0, width, height).data), width, height }
}

// 도구 파일을 미리 받는다. 라이브러리는 받기에 실패해도 알려 주지 않고 계속 기다리기 때문이다
async function downloadTools(signal) {
    await Promise.all(['worker.min.js', 'core.wasm.js', 'kor.traineddata.gz', 'eng.traineddata.gz'].map(async name => {
        const response = await fetch(`${OCR_FILES}/${name}`, { signal })
        if (!response.ok) throw new Error(`${name} ${response.status}`)
        await response.arrayBuffer()
    }))
}

async function startWorker() {
    const { createWorker } = await import('tesseract.js')
    let fail
    const failed = new Promise((_, reject) => { fail = reject })
    failed.catch(() => {})
    const timer = setTimeout(() => fail(new Error('시간 초과')), START_LIMIT)
    const starting = createWorker(['kor', 'eng'], 1, {
        workerPath: `${OCR_FILES}/worker.min.js`,
        corePath: `${OCR_FILES}/core.wasm.js`,
        langPath: OCR_FILES,
        workerBlobURL: false,
        cacheMethod: 'none', // 브라우저 캐시로 충분하다
        errorHandler: fail,
    })
    return Promise.race([starting, failed]).finally(() => clearTimeout(timer))
}

// 사진 한 장을 읽어 [{ text, sure }] 로 돌려준다. 사진은 이 브라우저 밖으로 나가지 않는다.
//  onStep(글): 진행 안내,  signal: 다른 사진을 고르거나 화면을 떠나면 멈춘다
export async function readPhoto(file, { onStep, signal }) {
    const stopped = new Promise((_, reject) => {
        signal.addEventListener('abort', () => reject(new DOMException('중단', 'AbortError')), { once: true })
    })
    stopped.catch(() => {})
    const step = work => Promise.race([work, stopped])

    onStep('사진을 여는 중...')
    let picture = await step(loadGray(file))
    signal.throwIfAborted()

    onStep('글자 읽는 도구를 준비하는 중... (처음에는 약 9MB를 받습니다)')
    let worker, starting
    try {
        try {
            await step(downloadTools(signal))
            starting = startWorker()
            worker = await step(starting)
        } catch (failure) {
            if (failure?.name === 'AbortError') throw failure
            throw new Error('글자 읽는 도구를 받지 못했습니다. 인터넷 연결을 확인하고 다시 해 주세요.', { cause: failure })
        }
        const readPart = async ({ gray, width, height }, partIndex, total) => {
            const cleaned = erasePictures(gray, width, height)
            const even = evenLight(gray, width, height)
            const evenCleaned = erasePictures(even, width, height)
            const larger = Math.max(width, height) <= SMALL_SIDE ? 1.5 : 1
            // 사진마다 잘 읽히는 방법이 달라서 여러 번 읽고 합친다. mode 6 = 한 덩어리 글, 11 = 흩어진 글자
            const ways = [
                { from: cleaned, scale: larger, mode: '6' },
                { from: gray, scale: 1, mode: '6' },
                { from: gray, scale: 1, mode: '11' },
                { from: even, scale: 1, mode: '6' },
                { from: evenCleaned, scale: larger, mode: '6' },
                { from: evenCleaned, scale: 1, mode: '11' },
            ]
            const reads = []
            for (const [index, { from, scale, mode }] of ways.entries()) {
                onStep(`글자를 읽는 중... ${Math.round((partIndex + index / ways.length) / total * 100)}%`)
                await step(worker.setParameters({ tessedit_pageseg_mode: mode, user_defined_dpi: '150' }))
                const { data } = await step(worker.recognize(grayCanvas(from, width, height, scale), {}, { text: true, blocks: true }))
                reads.push((data.blocks ?? []).flatMap(block => block.paragraphs).flatMap(part => part.lines).map(line => ({
                    text: line.text,
                    confidence: line.confidence,
                    box: { x0: line.bbox.x0 / scale, y0: line.bbox.y0 / scale, x1: line.bbox.x1 / scale, y1: line.bbox.y1 / scale },
                })))
            }
            return mergeReads(reads)
        }

        onStep('사진을 반듯하게 맞추는 중...')
        const measureTilt = async ({ gray, width, height }) => {
            await step(worker.setParameters({ tessedit_pageseg_mode: '6', user_defined_dpi: '150' }))
            const canvas = grayCanvas(evenLight(gray, width, height), width, height, 1)
            const { data } = await step(worker.recognize(canvas, { rotateAuto: true }, { text: true }))
            return data.rotateRadians ?? 0
        }
        const parts = splitTall(evenLight(picture.gray, picture.width, picture.height), picture.width, picture.height)
        const tilt = parts.length > 1 ? 0 : await measureTilt(picture) // 긴 캡처는 기울 일이 없다
        if (Math.abs(tilt) > MIN_TILT && Math.abs(tilt) < MAX_TILT) {
            // 글자가 적은 그림은 기울기를 잘못 재기도 한다 → 돌린 뒤 정말 반듯해졌을 때만 쓴다
            const straight = straighten(picture, tilt)
            if (Math.abs(await measureTilt(straight)) < Math.abs(tilt) / 2) picture = straight
        }

        if (parts.length === 1) return await readPart(picture, 0, 1)
        const lines = []
        for (const [index, [top, bottom]] of parts.entries()) {
            const { width } = picture
            const part = { gray: picture.gray.slice(top * width, bottom * width), width, height: bottom - top }
            lines.push(...await readPart(part, index, parts.length))
        }
        return lines
    } finally {
        // 준비 중에 멈췄어도 나중에 만들어진 도구까지 정리한다
        starting?.then(made => made.terminate()).catch(() => {})
    }
}
