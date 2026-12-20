<div align="center">

# 🦊 magnoria 게시판

**Spring Boot + React 게시판을 내 PC의 WSL에서 회사 서버처럼 운영하는 1인 프로젝트**

글쓰기에서 시작해 학습노트·공유 노트·관리자 운영 도구까지 직접 설계하고,
nginx · systemd · PostgreSQL · 자동 백업 · 배포 스크립트로 실제 운영 흐름을 따라 했습니다.

[**🚀 게시판 체험하기**](https://boardspring-wsl.vercel.app/) · [**📖 프로젝트 소개**](https://boardspring-wsl.vercel.app/about) · [**🛠 운영 설명서 (1~14부)**](deploy/wsl/README.md)

![Java](https://img.shields.io/badge/Java_17-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3.5-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React_19-20232A?logo=react&logoColor=61DAFB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_18-4169E1?logo=postgresql&logoColor=white)
![nginx](https://img.shields.io/badge/nginx-009639?logo=nginx&logoColor=white)
![Vercel](https://img.shields.io/badge/Vercel-000000?logo=vercel&logoColor=white)

</div>

> 💡 체험 사이트의 API와 DB는 개인 PC의 WSL에서 돌아갑니다. PC나 터널이 꺼져 있으면 화면만 열리고 데이터는 불러오지 못할 수 있습니다.
> **"체험 계정으로 둘러보기"** 버튼을 누르면 가입 없이 일반 회원 화면을 써 볼 수 있습니다.

<br>

## 📸 화면

| 게시판 | 프로젝트 소개 |
| :---: | :---: |
| ![게시판](docs/images/board.jpg) | ![프로젝트 소개](docs/images/about.jpg) |
| **공유 학습노트** | **휴대폰 화면** |
| ![공유 학습노트](docs/images/shared-notes.jpg) | <img src="docs/images/mobile.jpg" alt="휴대폰 화면" width="220"> |

<br>

## 🎯 이 프로젝트에서 보여 주고 싶은 것

| | 내용 |
| --- | --- |
| **운영까지 직접** | 코드만 짜고 끝내지 않고, WSL2 Ubuntu에 nginx·systemd·PostgreSQL을 설치해 서비스로 띄우고, 매일 03:00 DB 자동 백업(14일 보관)과 백업·md5 비교·응답 확인이 들어간 배포 스크립트를 만들었습니다. |
| **보안을 설계로** | 접근 토큰과 갱신 토큰을 나누고, 갱신 토큰은 HttpOnly 쿠키 + DB 해시 저장 + 매번 교체로 다뤘습니다. 저장소에 새어 나간 비밀값은 교체하고 환경 변수로 옮겼습니다. |
| **관리자 운영 도구** | 회원 가입 승인, 공지 관리, 관리자 파일함, 회원·관리자 활동 기록, 그리고 API·DB·디스크·백업·서비스를 한 화면에서 보는 **서버 상태 페이지**를 만들었습니다. |
| **기록하며 개발** | 구축·배포·문제 해결 과정을 [운영 설명서](deploy/wsl/README.md)에 1부~14부로 남겼습니다. 관리자 개발 기록 중 공개용 요약은 소개 페이지에 자동으로 나옵니다. |

<br>

## ✨ 주요 기능

<table>
<tr><td width="140"><b>📝 게시판</b></td><td>글 작성·수정·삭제, 페이지 이동, 작성자·본문 검색, 댓글, 반응 버튼(👍 ❤️ 😂 😮 😢), 인기글, 공지사항</td></tr>
<tr><td><b>👤 회원</b></td><td>가입 후 관리자 승인, 로그인 유지(자동 토큰 갱신), 체험 계정, 내 활동(쓴 글·댓글·반응), 게시글 북마크</td></tr>
<tr><td><b>📚 학습노트</b></td><td>개인 노트 작성, 작성 중 브라우저 임시저장, 본문 검색·태그 필터, 학습 상태(진행 중·복습 중·완료)</td></tr>
<tr><td><b>🤝 공유 노트</b></td><td>회원이 고른 노트만 공개, 공개 노트 검색·댓글·내 보관함에 저장</td></tr>
<tr><td><b>🛡 관리자</b></td><td>회원 승인, 공지 관리, 파일함(짧게 쓰는 받기 주소), 활동 기록, 🩺 서버 상태, 개발 기록용 학습노트</td></tr>
</table>

<br>

## 🏗 구조

```text
 브라우저 ──▶ Vercel (React 화면)
                 │  /api/* 재작성
                 ▼
          Cloudflare 터널
                 │
   ┌─────────────▼──────────── WSL2 Ubuntu (systemd) ───────────┐
   │  nginx ──▶ Spring Boot API ──▶ PostgreSQL 18               │
   │                                  └─ 매일 03:00 pg_dump 백업 │
   └────────────────────────────────────────────────────────────┘
```

| 구분 | 기술 | 고른 이유 |
| --- | --- | --- |
| 화면 | React 19, Vite 8, React Router 7, CSS(반응형) | 화면과 API를 나눠 각각 배포하기 위해 |
| API | Java 17, Spring Boot 3.5, Spring Security, Spring Data JPA, JWT | 인증·권한을 필터와 설정으로 한곳에서 관리 |
| DB | PostgreSQL 18 (운영), H2 (로컬·테스트) | 운영은 실제 DB, 개발은 설치 없이 바로 실행 |
| 운영 | WSL2 Ubuntu, nginx, systemd, Cloudflare 터널, Vercel | 회사 서버(리눅스 + 웹서버 + 서비스 관리)와 같은 구성을 직접 경험 |

<br>

## 🔐 보안 설계

- **토큰 분리** — 접근 토큰(1시간)은 `Authorization` 헤더로, 갱신 토큰은 `HttpOnly · Secure · SameSite=Lax` 쿠키로만 주고받습니다. 응답 본문에는 갱신 토큰을 넣지 않아 자바스크립트가 읽을 수 없습니다.
- **갱신 토큰 교체** — DB에는 SHA-256 해시만 저장하고, 갱신할 때마다 새 토큰으로 바꿔 이전 토큰은 다시 쓸 수 없습니다. 갱신 토큰으로는 일반 API를 부를 수 없습니다.
- **본인 확인** — 노트·저장·북마크는 로그인한 회원의 것만 다루고, 남의 비공개 노트는 있는지조차 드러내지 않도록 404로 응답합니다.
- **로그인 시도 제한** — 같은 이메일과 접속 주소 조합으로 짧은 시간에 5번 틀리면 잠시 막습니다.
- **비밀값 분리** — JWT 서명 키와 DB 접속 정보는 서버의 환경 파일에서만 읽고, 키가 짧으면 서버가 시작을 거부합니다.

<br>

## 🔧 문제 해결 기록

| 문제 | 원인 | 해결 |
| --- | --- | --- |
| 저장소 기록에 DB 비밀번호·JWT 키가 남아 있었음 | 초기 설정 파일을 그대로 커밋 | 값을 모두 교체해 새어 나간 값을 쓸모없게 만들고, 환경 변수로 읽도록 변경 ([9부](deploy/wsl/README.md)) |
| 갱신 토큰이 쿠키와 응답 본문에 함께 나감 | 로그인 응답 객체를 그대로 JSON으로 변환 | 본문에서는 빼고(`@JsonIgnore`) 쿠키로만 전달, 실제 응답으로 확인 |
| 한 사람이 5번 틀리면 모두 로그인이 막힘 | nginx 뒤에서는 모든 접속 주소가 같게 보임 | 이메일과 주소를 짝지어 세도록 변경 |
| 디스크 사용률이 5.6%로 부풀려짐 | 리눅스가 root 몫으로 남겨 둔 공간을 사용량에 포함 | `df`와 같은 계산(사용 ÷ (사용 + 남은 양))으로 바꿔 0.6% |
| PostgreSQL이 늘 "exited"로 보임 | `postgresql.service`는 껍데기 서비스 | 실제 DB 서비스 `postgresql@18-main`을 보도록 변경 |
| 백업 폴더를 API가 읽을 수 없음 | 폴더가 postgres 전용(700) | 권한을 넓히지 않고 `systemctl show`로 마지막 실행 시각·결과를 읽음 |

<br>

## ✅ 테스트

- **백엔드 (JUnit)** — 게시글·노트·저장한 노트 저장소 검색, 노트 검색 규칙, 로그인 시도 제한, 프로젝트 소개 요약 추출
- **화면 (node:test)** — 토큰 자동 갱신, 노트 임시저장, 서버 상태 불러오기
- **배포 후 확인** — 임시 계정(`@example.test`)으로 권한별 응답(비로그인 403 / 관리자 200 등)을 확인하고, 끝나면 계정과 기록을 지웁니다.

<br>

## 💻 로컬에서 실행

Java 17과 Node.js가 필요합니다. 기본 설정은 메모리 H2 DB를 쓰므로 PostgreSQL 없이 실행됩니다.

```powershell
# API (저장소 루트)
.\gradlew.bat bootRun
```

```powershell
# 화면 (다른 창)
Set-Location src/main/reactapp
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:8080'
npm run dev
```

`http://localhost:5173`에서 열립니다. `JWT_SECRET` 환경 변수를 넣지 않으면 서버를 다시 켤 때마다 로그인이 풀립니다.

```powershell
# 검사
.\gradlew.bat test bootJar
Set-Location src/main/reactapp; node --test test/*.test.js; npm run build -- --mode wsl
```

<br>

## 📂 폴더 구조

```text
src/main/java/com/sb/boardspring
 ├ config       보안 설정, JWT 필터, CORS
 ├ controller   게시판·회원·노트·관리자 API
 ├ service      업무 규칙 (로그인 제한, 토큰 교체, 서버 상태 등)
 ├ repository   Spring Data JPA 저장소
 ├ entity, dto  DB 엔터티와 응답 모양
 └ jwt          토큰 생성·검증
src/main/reactapp    React 화면 (pages, components, api, test)
deploy/wsl           WSL 설치·배포 스크립트, DB 변경 SQL, 운영 설명서
```

<br>

<details>
<summary><b>📜 초기 버전 (2026년 4월, Render + Vercel)</b></summary>

<br>

처음에는 회원가입·로그인(JWT)·게시글 CRUD·페이징만 있는 게시판을 Docker로 Render에, 화면을 Vercel에 배포했습니다. 이 배포는 지금 버전과 기능·환경이 다르며, 현재는 위의 WSL 운영 버전을 기준으로 합니다.

- 그때 배운 것: Spring Security와 JWT 인증 흐름, CORS와 preflight, Pageable 페이징, Docker 배포, 환경 변수 관리
- 그때 "다음에 할 일"로 적었던 댓글·파일 업로드·Refresh Token은 이번 버전에서 모두 구현했습니다.

</details>
