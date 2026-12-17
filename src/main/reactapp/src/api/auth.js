const BASE_URL = import.meta.env.VITE_API_BASE_URL

export async function apiFetch(url, options={}) {
    const token = localStorage.getItem('token')

    const headers = {
          'Content-Type': 'application/json',
            ...(options.headers || {}),
    }

    if(token){
        headers.Authorization = `Bearer ${token}`
    }
    const response = await fetch(`${BASE_URL}${url}`, {
    ...options,
    headers,
  })

  if (!response.ok) {
    const text = await response.text()
    // 서버(GlobalExceptionHandler)는 { "message": "..." } 로 오류를 보냄 → 그 문장만 꺼냄
    let message = text
    try {
      message = JSON.parse(text).message || text
    } catch {
      // JSON 이 아니면 받은 글자 그대로
    }
    const error = new Error(message || '요청 실패')
    error.status = response.status   // 403(승인 대기) 등 상태 코드로 화면 처리를 나눌 때 사용
    throw error
  }

  const contentType = response.headers.get('content-type')

  if (contentType && contentType.includes('application/json')) {
    return response.json()
  }

  return response.text()
}