// 본문 안의 http(s) 주소를 눌러지는 링크로 바꿔서 보여 줌
// (HTML 을 그대로 넣지 않으므로 <script> 같은 걸 써도 실행되지 않음 — 안전)
const URL_RE = /(https?:\/\/[^\s]+)/g

function LinkifiedText({ text }) {
    return text.split(URL_RE).map((part, i) =>
        i % 2 === 1 ? (
            <a key={i} href={part} target="_blank" rel="noopener noreferrer" className="notice-link">
                {part}
            </a>
        ) : (
            part
        )
    )
}

export default LinkifiedText
