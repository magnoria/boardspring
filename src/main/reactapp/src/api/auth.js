const BASE_URL = import.meta.env.VITE_API_BASE_URL;

console.log('API BASE URL:', BASE_URL);

export async function apiFetch(path, options = {}) {
  const token = localStorage.getItem('token');

  const headers = {
    'Content-Type': 'application/json',
    ...(options.headers || {}),
  };

  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(`${BASE_URL}${path}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    const message = await response.text();
    throw new Error(message || '요청 처리 중 오류가 발생했습니다.');
  }

  const text = await response.text();
  return text ? JSON.parse(text) : null;
}