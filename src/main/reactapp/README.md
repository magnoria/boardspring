# magnoria 게시판 화면

React 19와 Vite로 만든 화면입니다. 프로젝트 설명은 [저장소 첫 화면의 README](../../../README.md)에 있습니다.

```text
src/pages        화면
src/components   여러 화면이 함께 쓰는 부품
src/api          서버 요청, 로그인 유지
src/utils        날짜, 임시저장 같은 계산
test             자동 시험 (node --test)
```

```powershell
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:8080'
npm run dev
```
