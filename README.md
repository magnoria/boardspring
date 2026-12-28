<div align="center">

# 🦊 magnoria 게시판

**Spring Boot + React 게시판을 내 PC의 WSL에서 회사 서버처럼 운영하는 1인 프로젝트**

게시판, 회원 일정, 알림, 학습노트, 관리자 도구를 만들고
nginx · systemd · PostgreSQL · 자동 백업 · 배포 스크립트로 실제 운영 흐름을 따라 했습니다.

[**🚀 게시판 체험하기**](https://boardspring-wsl.vercel.app/) · [**📖 프로젝트 소개**](https://boardspring-wsl.vercel.app/about) · [**🛠 운영 설명서**](deploy/wsl/README.md)

![Java](https://img.shields.io/badge/Java_17-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3.5-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React_19-20232A?logo=react&logoColor=61DAFB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_18-4169E1?logo=postgresql&logoColor=white)
![nginx](https://img.shields.io/badge/nginx-009639?logo=nginx&logoColor=white)
![Vercel](https://img.shields.io/badge/Vercel-000000?logo=vercel&logoColor=white)

</div>

> 💡 체험 사이트의 API와 DB는 개인 PC의 WSL에서 돌아갑니다. PC나 터널이 꺼져 있으면 화면만 열리고 데이터는 불러오지 못할 수 있습니다.
> **"체험 계정으로 둘러보기"** 버튼을 누르면 가입 없이 글쓰기와 학습노트를 써 볼 수 있습니다. 회원 일정은 화면 예시로 보여 줍니다.

<br>

## 📸 화면

| 게시판 | 프로젝트 소개 |
| :---: | :---: |
| ![게시판](docs/images/board.jpg) | ![프로젝트 소개](docs/images/about.jpg) |
| **일정 달력** | **지난 모임 기록** |
| ![일정 달력](docs/images/meetup-calendar.jpg) | ![지난 모임 기록](docs/images/meetup-record.jpg) |
| **공유 학습노트** | **휴대폰 화면** |
| ![공유 학습노트](docs/images/shared-notes.jpg) | <img src="docs/images/mobile.jpg" alt="휴대폰 화면" width="220"> |

<sub>개발 환경에서 예시 자료를 넣고 찍은 화면입니다.</sub>

<br>

## 🎯 이 프로젝트에서 보여 주고 싶은 것

| | 내용 |
| --- | --- |
| **운영까지 직접** | WSL2 Ubuntu에 nginx·systemd·PostgreSQL을 설치해 서비스로 띄우고, 매일 03:00 자동 백업(14일 보관)과 백업·md5 비교·응답 확인이 들어간 배포 스크립트를 만들었습니다. 터널 주소가 바뀌어 사이트가 끊기면 스스로 다시 배포합니다. |
| **보안을 설계로** | 접속 토큰과 갱신 토큰을 나누고, 갱신 토큰은 HttpOnly 쿠키 + DB 해시 저장 + 매번 교체로 다뤘습니다. 로그인·로그아웃·비밀번호 변경이 겹치는 상황까지 처리했습니다. |
| **시험으로 지키기** | 글 목록의 DB 조회 횟수, 권한, 동시 요청처럼 다시 망가지기 쉬운 곳을 자동 시험으로 확인합니다. |
| **기록하며 개발** | 구축·배포·문제 해결 과정을 [운영 설명서](deploy/wsl/README.md)에 남겼습니다. 공개용 요약은 소개 페이지에 자동으로 나옵니다. |

<br>

## ✨ 주요 기능

<table>
<tr><td width="140"><b>📝 게시판</b></td><td>글 작성·수정·삭제, 제목·내용·작성자 검색, 댓글과 답글, 반응 버튼(👍 ❤️ 😂 😮 😢), 인기글, 조회수, 임시저장, 공지사항</td></tr>
<tr><td><b>👤 회원</b></td><td>가입 후 관리자 승인, 로그인 유지(자동 토큰 갱신), 비밀번호 변경, 체험 계정, 내 활동, 북마크</td></tr>
<tr><td><b>📅 일정과 기록</b></td><td>날짜·장소를 정해 일정 올리기, 참석 여부, 달력. 날짜가 지나면 사진과 한 줄 후기를 남기는 기록으로 바뀜</td></tr>
<tr><td><b>🔔 알림</b></td><td>댓글·답글, 새 일정, 일정 변경·취소, 하루 전 안내, 관리자에게 가입 신청 알림</td></tr>
<tr><td><b>📚 학습노트</b></td><td>개인 노트, 본문 검색·태그, 학습 상태, 고른 노트만 공유, 공유 노트 댓글과 보관</td></tr>
<tr><td><b>🔎 사진 글자 추출</b></td><td>사진 속 글자를 한 줄씩 목록으로 만들기. 사진을 서버로 보내지 않고 브라우저에서 읽음</td></tr>
<tr><td><b>🛡 관리자</b></td><td>회원 승인, 공지 관리, 파일함, 활동 기록, 🩺 서버 상태, 개발 기록용 학습노트</td></tr>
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
| API | Java 17, Spring Boot 3.5, Spring Security, Spring Data JPA, JWT | 토큰 확인과 주소별 권한은 필터와 설정에서, 작성자 확인은 서비스에서 처리 |
| DB | PostgreSQL 18 (운영), H2 (로컬·테스트) | 운영은 실제 DB, 개발은 설치 없이 바로 실행 |
| 운영 | WSL2 Ubuntu, nginx, systemd, Cloudflare 터널, Vercel | 회사 서버(리눅스 + 웹서버 + 서비스 관리)와 같은 구성을 직접 경험 |

<br>

## 🔐 보안 설계

- **토큰 분리** — 접속 토큰(1시간)은 `Authorization` 헤더로, 갱신 토큰은 `HttpOnly · Secure · SameSite=Lax` 쿠키로만 주고받습니다. 응답 본문에는 갱신 토큰을 넣지 않아 자바스크립트가 읽을 수 없습니다.
- **갱신 토큰 교체** — DB에는 SHA-256 해시만 저장하고, 갱신할 때마다 새 토큰으로 바꿔 이전 토큰은 다시 쓸 수 없습니다. 갱신 토큰으로는 일반 API를 부를 수 없습니다.
- **본인 확인** — 노트·저장·북마크는 로그인한 회원의 것만 다루고, 남의 비공개 노트는 있는지조차 드러내지 않도록 404로 응답합니다.
- **체험 계정 제한** — 누구나 들어올 수 있으므로 회원 일정과 비밀번호 변경은 서버가 403으로 막습니다.
- **로그인 시도 제한** — 같은 이메일과 접속 주소 조합으로 15초 안에 5번 틀리면 15초 동안 막습니다. 지금은 nginx 뒤라 주소가 모두 같게 보여 사실상 이메일별 제한입니다.
- **비밀값 분리** — JWT 서명 키와 DB 접속 정보는 서버의 환경 파일에서만 읽고, 키가 짧으면 서버가 시작을 거부합니다.

<br>

## 🔧 문제 해결 기록

| 문제 | 원인 | 해결 |
| --- | --- | --- |
| 터널 주소가 바뀌면 사이트가 끊김 | 무료 터널은 다시 켜질 때마다 주소가 바뀌는데 Vercel은 옛 주소로 요청을 보냄 | 5분마다 주소를 비교해 다를 때만 자동으로 다시 배포. 시험에서 2분 44초 만에 다시 열리기 시작 ([61장](deploy/wsl/README.md)) |
| 글 10개를 보는 데 DB 조회 23번 | 글마다 작성자와 댓글 수를 따로 조회 (N+1) | 한 번에 묶어 4번으로 줄이고, 늘어나면 실패하는 시험 추가 ([55장](deploy/wsl/README.md)) |
| 바꾼 비밀번호가 옛 값으로 되돌아갈 수 있음 | 동시에 들어온 로그인이 먼저 읽어 둔 회원 정보 전체를 다시 저장 | 바뀐 열만 저장하고, 토큰을 주기 전에 행을 잠그고 비밀번호를 다시 확인 |
| 로그아웃해도 다시 로그인될 수 있음 | 화면만 정리하고 서버의 갱신 토큰은 그대로 둠 | 서버의 해시와 쿠키를 함께 폐기하고, 실패하면 다시 시도하게 안내 ([53장](deploy/wsl/README.md)) |
| 저장소 기록에 DB 비밀번호·JWT 키가 남아 있었음 | 초기 설정 파일을 그대로 커밋 | JWT 키를 새로 바꾸고, 비밀값은 저장소 밖의 환경 변수로 읽도록 변경 ([9부](deploy/wsl/README.md)) |
| 한 사람이 5번 틀리면 모두 로그인이 막힘 | nginx 뒤에서는 모든 접속 주소가 같게 보임 | 이메일과 주소를 짝지어 세도록 변경 |
| 백업 폴더를 API가 읽을 수 없음 | 폴더가 postgres 전용(700) | 권한을 넓히지 않고 `systemctl show`로 마지막 실행 시각·결과를 읽음 |

<br>

## ✅ 테스트

- **서버 (JUnit, 54개)** — 가입·로그인 규칙, 로그아웃과 토큰 폐기, 비밀번호 변경과 로그인이 겹치는 상황, 일정의 권한과 사진, 알림, 답글, 글 목록 조회 횟수
- **화면 (node:test, 50개)** — 토큰 자동 갱신, 오류 안내, 임시저장, 날짜 계산, 사진 글자 정리
- **배포 후 확인** — 임시 계정(`@example.test`)으로 실제 사이트를 확인하고, 끝난 계정과 기록은 지우는 것을 원칙으로 합니다.

<br>

## 💻 로컬에서 실행

Java 17과 Node.js 22.12 이상이 필요합니다. 기본 설정은 메모리 H2 DB를 쓰므로 PostgreSQL 없이 실행됩니다.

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

`http://localhost:5173`에서 열립니다. 메모리 DB라서 서버를 다시 켜면 회원과 글, 로그인이 모두 처음으로 돌아갑니다. 체험 계정은 자동으로 만들어집니다.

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
src/test             서버 시험
src/main/reactapp    React 화면 (pages, components, api, test)
deploy/wsl           WSL 설치·배포 스크립트, DB 변경 SQL, 운영 설명서
```

<br>

<details>
<summary><b>📜 초기 버전 (2026년 4~5월, Render + Vercel)</b></summary>

<br>

처음에는 회원가입·로그인(JWT)·게시글 CRUD·페이징만 있는 게시판을 Docker로 Render에, 화면을 Vercel에 배포했습니다. 이 배포는 지금 버전과 기능·환경이 다르며, 현재는 위의 WSL 운영 버전을 기준으로 합니다.

- 그때 배운 것: Spring Security와 JWT 인증 흐름, CORS와 preflight, Pageable 페이징, Docker 배포, 환경 변수 관리
- 그때 "다음에 할 일"로 적었던 댓글·파일 업로드·Refresh Token은 지금 버전에서 모두 구현했습니다.

</details>
