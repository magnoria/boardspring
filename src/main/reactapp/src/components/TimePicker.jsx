import { formatTime, joinTime, splitTime } from '../utils/meetup'

const QUICK = ['10:00', '12:00', '15:00', '18:00', '19:00', '20:00']
const HOURS = [12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11]

// 시간 고르기: 자주 쓰는 시간은 한 번에, 나머지는 오전/오후·시·분 목록으로. value 는 "18:30" 꼴
export default function TimePicker({ value, onChange }) {
    const { half, hour, minute } = splitTime(value)
    const change = next => onChange(joinTime({ half, hour, minute, ...next }))
    const minutes = Array.from({ length: 12 }, (_, i) => i * 5)
    if (!minutes.includes(minute)) minutes.push(minute)   // 전에 18:33 처럼 정한 일정도 그대로 보이게
    minutes.sort((a, b) => a - b)

    return (
        <fieldset className="time-picker">
            <legend>시간</legend>
            <div className="time-picker-selects">
                <select aria-label="오전 오후" value={half} onChange={e => change({ half: e.target.value })}>
                    <option value="am">오전</option>
                    <option value="pm">오후</option>
                </select>
                <select aria-label="시" value={hour} onChange={e => change({ hour: Number(e.target.value) })}>
                    {HOURS.map(h => <option key={h} value={h}>{h}시</option>)}
                </select>
                <select aria-label="분" value={minute} onChange={e => change({ minute: Number(e.target.value) })}>
                    {minutes.map(m => <option key={m} value={m}>{String(m).padStart(2, '0')}분</option>)}
                </select>
            </div>
            <div className="time-picker-quick" role="group" aria-label="자주 쓰는 시간">
                {QUICK.map(time => (
                    <button key={time} type="button" aria-pressed={value === time} onClick={() => onChange(time)}>
                        {formatTime(`2026-01-01T${time}`)}
                    </button>
                ))}
            </div>
        </fieldset>
    )
}
