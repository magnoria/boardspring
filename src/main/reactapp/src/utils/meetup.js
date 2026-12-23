// 일정 시각은 한국 시간 "2026-12-30T18:30" 꼴의 글자로 주고받는다 (브라우저 시간대로 바꾸지 않음)
const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

export function formatDate(startsAt) {
    const [year, month, day] = startsAt.slice(0, 10).split('-').map(Number)
    const weekday = WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()]
    return `${year}년 ${month}월 ${day}일 (${weekday})`
}

export function formatTime(startsAt) {
    const [hour, minute] = startsAt.slice(11, 16).split(':').map(Number)
    return `${hour < 12 ? '오전' : '오후'} ${hour % 12 || 12}:${String(minute).padStart(2, '0')}`
}

export function formatMonth(month) {
    const [year, number] = month.split('-').map(Number)
    return `${year}년 ${number}월`
}

// 목록을 달별로 묶는다 (순서는 서버가 준 그대로)
export function groupByMonth(items) {
    const groups = []
    for (const item of items) {
        const month = item.startsAt.slice(0, 7)
        if (groups.at(-1)?.month !== month) groups.push({ month, items: [] })
        groups.at(-1).items.push(item)
    }
    return groups
}

// 날짜("2026-12-30") → 그날 일정들
export function groupByDay(items) {
    const days = new Map()
    for (const item of items) {
        const date = item.startsAt.slice(0, 10)
        if (!days.has(date)) days.set(date, [])
        days.get(date).push(item)
    }
    return days
}

export function shiftMonth(month, step) {
    const [year, number] = month.split('-').map(Number)
    return new Date(Date.UTC(year, number - 1 + step, 1)).toISOString().slice(0, 7)
}

// 달력 칸: 일요일부터 시작하도록 1일 앞은 null 로 채운다
export function calendarDays(month) {
    const [year, number] = month.split('-').map(Number)
    const blanks = new Date(Date.UTC(year, number - 1, 1)).getUTCDay()
    const count = new Date(Date.UTC(year, number, 0)).getUTCDate()
    return [...Array(blanks).fill(null),
        ...Array.from({ length: count }, (_, i) => `${month}-${String(i + 1).padStart(2, '0')}`)]
}

// 주소에 적힌 날짜가 실제로 있는 날인지 (2026-02-30 같은 값은 거른다)
export function isDate(value) {
    return /^20\d{2}-(0[1-9]|1[0-2])-\d{2}$/.test(value ?? '') && calendarDays(value.slice(0, 7)).includes(value)
}

// 한국 기준 오늘 "YYYY-MM-DD" (날짜 고르기의 최솟값)
export function todayInKorea(now = new Date()) {
    return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(now)
}

// 긴 변이 max 를 넘지 않게 줄인 크기 (작은 사진은 그대로)
export function fitWithin(width, height, max) {
    const scale = Math.min(1, max / Math.max(width, height))
    return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) }
}

// "18:30" ↔ { half: 'pm', hour: 6, minute: 30 } (hour 는 1~12)
export function splitTime(time) {
    const [hour, minute] = time.split(':').map(Number)
    return { half: hour < 12 ? 'am' : 'pm', hour: hour % 12 || 12, minute }
}

export function joinTime({ half, hour, minute }) {
    const hour24 = hour % 12 + (half === 'pm' ? 12 : 0)
    return `${String(hour24).padStart(2, '0')}:${String(minute).padStart(2, '0')}`
}
