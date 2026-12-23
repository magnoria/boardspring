import { apiFetch, apiFetchResponse } from './auth'
import { fitWithin } from '../utils/meetup'

const MAX_SIDE = 1920

// 올리기 전에 줄여서 JPEG 로 다시 만든다 → 용량이 작아지고, 사진에 담긴 GPS 위치 같은 정보도 빠진다
async function shrink(file) {
    let bitmap
    try {
        bitmap = await createImageBitmap(file)
    } catch {
        throw new Error(`"${file.name}"은(는) 이 브라우저에서 열 수 없는 사진입니다. JPG나 PNG로 올려 주세요.`)
    }
    try {
        const { width, height } = fitWithin(bitmap.width, bitmap.height, MAX_SIDE)
        const canvas = document.createElement('canvas')
        canvas.width = width
        canvas.height = height
        const context = canvas.getContext('2d')
        context.fillStyle = '#fff'   // 투명한 PNG 배경
        context.fillRect(0, 0, width, height)
        context.drawImage(bitmap, 0, 0, width, height)
        const blob = await new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.85))
        if (!blob) throw new Error(`"${file.name}"을(를) 처리하지 못했습니다.`)
        return blob
    } finally {
        bitmap.close()
    }
}

async function uploadPhoto(meetupId, file) {
    const form = new FormData()
    form.append('file', await shrink(file), 'photo.jpg')
    return apiFetch(`/api/meetups/${meetupId}/photos`, { method: 'POST', body: form })
}

// 한 장이 실패해도 나머지는 계속 올린다. detail 은 마지막으로 성공한 뒤의 일정, errors 는 실패 이유들
export async function uploadPhotos(meetupId, files, onProgress = () => {}) {
    let detail = null
    const errors = []
    for (const [index, file] of files.entries()) {
        onProgress(index + 1, files.length)
        try {
            detail = await uploadPhoto(meetupId, file)
        } catch (error) {
            errors.push(error.message)
        }
    }
    return { detail, errors: [...new Set(errors)] }
}

// <img> 는 로그인 토큰을 보낼 수 없으므로 직접 받아서 보여 준다
export async function fetchPhoto(meetupId, photoId, signal) {
    const response = await apiFetchResponse(`/api/meetups/${meetupId}/photos/${photoId}`, { signal })
    if (!response.ok) throw new Error('사진을 불러오지 못했습니다.')
    return response.blob()
}

export function meetupError(error) {
    return error.status === 404 ? '없는 일정이거나 삭제된 일정입니다.' : error.message
}
