export function createStatusLoader(request, publish, timeoutMs = 15000) {
    let current

    async function load() {
        if (current) return
        const controller = new AbortController()
        current = controller
        const start = performance.now()
        const timer = setTimeout(() => controller.abort(), timeoutMs)
        try {
            const data = await request('/api/admin/status', { signal: controller.signal })
            if (!data?.api || !data.db || !data.disk || !data.backup || !Array.isArray(data.services)) {
                throw new TypeError('Invalid status response')
            }
            if (current === controller) publish({ data, roundTrip: Math.round(performance.now() - start) })
        } catch (error) {
            if (current !== controller) return
            if (error.status === 401 || error.status === 403) {
                publish({ denied: true, data: null, error: '관리자만 볼 수 있습니다. 관리자 계정으로 다시 로그인하세요.' })
            } else {
                const message = controller.signal.aborted ? '서버 응답 시간이 초과되었습니다.'
                    : error.status ? `API 오류가 발생했습니다 (${error.status}).`
                    : '서버 상태를 확인할 수 없습니다. WSL과 터널 연결을 확인하세요.'
                publish({ error: message })
            }
        } finally {
            clearTimeout(timer)
            if (current === controller) current = null
        }
    }

    function cancel() {
        current?.abort()
        current = null
    }

    return { load, cancel }
}
