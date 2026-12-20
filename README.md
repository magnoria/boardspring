# boardspring · magnoria 게시판

Spring Boot와 React로 만든 게시판입니다. 글을 쓰고 읽는 기능에서 시작해 회원별 학습노트, 공유 노트, 관리자 운영 기능까지 확장했습니다. 이 소개는 `feature/wsl-server-portfolio` 브랜치 기준입니다.

[게시판 체험하기](https://boardspring-wsl.vercel.app/) · [프로젝트 소개](https://boardspring-wsl.vercel.app/about) · [WSL 구축·배포 기록](deploy/wsl/README.md)

> 체험 사이트의 API와 데이터베이스는 개인 PC의 WSL에서 실행됩니다. PC나 터널이 꺼져 있으면 화면은 열려도 데이터 요청이 실패할 수 있습니다. 회원가입 후에는 관리자 승인이 필요하며, 사이트의 체험 계정 버튼으로 일반 회원 화면을 둘러볼 수 있습니다.

## 주요 기능

| 영역 | 구현 내용 |
| --- | --- |
| 게시판 | 게시글 작성·수정·삭제, 페이지 이동, 작성자 이름·본문 검색, 댓글·반응·인기글, 공지사항 |
| 회원 | 가입 승인, 로그인, 내 활동, 게시글 북마크 |
| 학습노트 | 개인 노트 작성·수정·삭제, 작성 중 브라우저 임시저장, 본문 검색·태그 필터, 학습 상태 표시 |
| 공유 노트 | 회원이 선택해 공개, 공개 노트 검색·댓글·저장하기 |
| 관리자 | 회원 승인, 공지 관리, 파일함, 활동 기록, 서버 상태, 개발 기록용 학습노트 |
| 프로젝트 소개 | 관리자 개발 기록 중 공개용 요약을 자동으로 표시 |

인증에는 1시간짜리 접근 토큰과 HTTP 전용 쿠키에 담긴 갱신 토큰을 사용합니다. 화면이 열린 동안 만료 전에 갱신하고, 요청이 만료된 토큰으로 실패한 경우에도 재발급을 시도합니다. 반복 로그인 실패는 이메일과 서버가 인식한 접속 주소의 조합별로 제한합니다.

## 주요 API

| 주소 | 권한 | 설명 |
| --- | --- | --- |
| `GET /api/posts?searchType=author\|content&keyword=` | 누구나 | 글 목록·검색 (페이지 단위) |
| `POST /api/users/login` · `/refresh` · `/logout` | 누구나 / 로그인 | 로그인, 갱신 토큰 회전, 로그아웃 |
| `GET·POST·PUT·DELETE /api/me/notes` | 로그인 | 내 학습노트 (`?q=&tag=` 검색, `/status` 학습 상태, `/sharing` 공개) |
| `GET /api/shared-notes` · `/{id}/comments` | 누구나 읽기 | 공유 노트와 댓글 (쓰기·삭제는 로그인) |
| `GET·PUT·DELETE /api/me/saved-notes`, `/api/me/bookmarks` | 로그인 | 공유 노트 저장, 게시글 북마크 |
| `GET /api/me/activity` | 로그인 | 내가 쓴 글·댓글·반응 |
| `GET /api/project-updates` | 누구나 | 소개 페이지용 개발 기록 요약 |
| `/api/admin/**` (회원·공지·파일·활동 기록·서버 상태·개발 기록) | 관리자 | 운영 기능 |

## 보안 설계

- **토큰 분리:** 접근 토큰(1시간)은 `Authorization` 헤더로만 쓰고, 갱신 토큰은 `HttpOnly·Secure·SameSite=Lax` 쿠키로만 보냅니다. 응답 본문에는 갱신 토큰을 넣지 않습니다.
- **갱신 토큰 회전:** DB에는 SHA-256 해시만 저장하고, 갱신할 때마다 새 토큰으로 바꿔 이전 토큰은 다시 쓸 수 없습니다. 갱신 토큰으로는 일반 API를 호출할 수 없습니다.
- **본인 확인:** 노트·저장·북마크는 로그인한 회원의 것만 조회·수정되며, 남의 비공개 노트는 존재 여부도 드러내지 않고 404로 응답합니다. 공유 노트 댓글은 작성자 본인이나 관리자만 지울 수 있습니다.
- **비밀값 분리:** JWT 서명 키와 DB 접속 정보는 저장소가 아닌 서버 환경 파일에서 읽습니다.

## 프로젝트 구조

```text
src/main/java/com/sb/boardspring
 ├ config       보안 설정, JWT 필터, CORS
 ├ controller   게시판·회원·노트·관리자 API
 ├ service      업무 규칙 (로그인 제한, 토큰 회전, 서버 상태 등)
 ├ repository   Spring Data JPA 저장소
 ├ entity, dto  DB 엔터티와 응답 모양
 └ jwt          토큰 생성·검증
src/main/reactapp    React 화면 (pages, components, api, test)
deploy/wsl           WSL 설치·배포 스크립트, DB 변경 SQL, 운영 설명서
```

## 기술과 배포 구조

| 구분 | 기술 |
| --- | --- |
| 화면 | React 19, Vite 8, React Router 7, CSS |
| API | Java 17, Spring Boot 3.5, Spring Security, Spring Data JPA, JWT |
| 데이터베이스 | PostgreSQL 18(WSL 배포), H2(기본 로컬 실행·테스트) |
| 운영 | WSL2 Ubuntu, nginx, systemd, Cloudflare 빠른 터널, Vercel |

```text
브라우저 → Vercel(React 화면) → /api 재작성 → Cloudflare 터널
                                           ↓
                              WSL nginx → Spring Boot → PostgreSQL
```

Vercel에는 빌드된 화면 파일만 올립니다. API와 DB는 WSL에서 실행하며, nginx가 API 요청을 Spring Boot로 전달합니다. 빠른 터널 주소는 WSL을 다시 시작하면 바뀔 수 있어 Vercel의 API 연결도 다시 배포해야 할 수 있습니다. WSL 배포 스크립트는 기존 파일을 백업하고 JAR 체크섬, 서비스 재시작, HTTP 응답을 확인합니다.

## 로컬에서 실행

Java 17과 Node.js가 필요합니다. 기본 설정은 메모리 H2 데이터베이스를 사용하므로 PostgreSQL 없이 API를 실행할 수 있습니다. 로컬 데이터는 서버를 재시작하면 초기화됩니다.

```powershell
# 저장소 루트: API 실행
.\gradlew.bat bootRun
```

다른 PowerShell 창에서 화면을 실행합니다.

```powershell
Set-Location src/main/reactapp
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:8080'
npm run dev
```

화면은 `http://localhost:5173`에서 열립니다. 로컬 실행에 지속적인 JWT 서명 키가 필요하면 `JWT_SECRET` 환경 변수를 설정합니다. 설정하지 않으면 서버를 다시 시작할 때 로그인 상태가 유지되지 않습니다. 관리자 전용 기능과 체험 계정은 서버에 해당 계정·권한을 준비해야 사용할 수 있습니다.

## 검사와 배포 기록

```powershell
# 저장소 루트
.\gradlew.bat test bootJar

# 화면
Set-Location src/main/reactapp
npm run build -- --mode wsl
node --test test/*.test.js
```

백엔드 테스트는 저장소 검색(게시글·노트·저장한 노트), 노트 검색 규칙, 로그인 시도 제한, 프로젝트 소개 요약을 확인합니다. 화면 테스트는 토큰 갱신, 노트 임시저장, 서버 상태 불러오기를 확인합니다.

WSL 서버 구성, SQL 적용 순서, 배포·되돌리기 명령과 기능별 검증 결과는 [운영 설명서](deploy/wsl/README.md)에 기록했습니다. 현재 작업 브랜치는 `feature/wsl-server-portfolio`이며, `master`의 기존 Render/Vercel 배포와 별도로 운영합니다.

---

## 이전 버전 기록: Render·Vercel 구성

아래는 초기 게시판을 Render와 Vercel에 배포했을 때의 기록입니다. 위의 WSL 실습 브랜치와 기능·배포 환경이 다릅니다.

### 🖥️ boardspring 초기 버전

> JWT 기반 인증과 React + Spring Boot 구조를 적용한 게시판 프로젝트입니다.
> 회원가입, 로그인, 게시글 CRUD, 페이징 처리 및 배포까지 직접 구현했습니다.

---

# 🔗 Deploy

## 🌐 Frontend (Vercel)

👉 https://boardspring.vercel.app/

#백엔드 활동까지 1분정도 소요시간이 존재합니다 

## ⚙ Backend (Render)

👉 https://boardspring.onrender.com

---

# 📌 Project Overview

Spring Boot와 React를 분리하여 구성한 게시판 프로젝트입니다.

단순 CRUD 구현이 아니라 다음과 같은 실제 서비스 흐름을 직접 구현하는 것을 목표로 했습니다.

* JWT 기반 로그인 인증
* 사용자 권한 처리
* Pageable 기반 페이징 처리
* React API 연동
* Render / Vercel 배포
* CORS 및 Spring Security 설정

---

# 🛠 Tech Stack

## Backend

* Java 17
* Spring Boot 3
* Spring Security
* Spring Data JPA
* JWT (jjwt)
* Gradle

## Frontend

* React
* Vite
* React Router

## Database

* H2 (배포 테스트용)
* MySQL (로컬 개발용)

## Deploy

* Docker
* Render
* Vercel

---

# ✨ Main Features

## 👤 User

* 회원가입
* 로그인
* JWT 토큰 발급
* localStorage 기반 로그인 상태 유지

---

## 📝 Post

* 게시글 목록 조회
* 게시글 상세 조회
* 게시글 작성
* 게시글 수정
* 게시글 삭제

---

## 🔐 Authorization

* JWT 토큰 기반 사용자 인증
* 본인 게시글만 수정/삭제 가능

---

## 📄 Pagination

Spring Pageable을 사용하여 게시글 목록 페이징 처리 구현

```text
/api/posts?page=0&size=10
```

---

# 🔑 Authentication Flow

```text
로그인 성공
→ JWT 토큰 발급
→ localStorage 저장
→ Authorization: Bearer 토큰 전송
→ JwtFilter에서 토큰 검증
→ 인증 사용자 처리
```

---

# 🌐 Deploy & CORS

## Frontend

* Vercel 배포
* 환경변수(VITE_API_BASE_URL) 설정

## Backend

* Render 배포
* Dockerfile 기반 Java 환경 구성

## CORS

```java
.allowedOriginPatterns(
    "http://localhost:5173",
    "https://*.vercel.app"
)
```

---

# 📂 Project Structure

```text
src
 └ main
    ├ java
    │   └ com.sb.boardspring
    │       ├ controller
    │       ├ service
    │       ├ repository
    │       ├ entity
    │       ├ dto
    │       ├ config
    │       └ util
    └ reactapp
```

---

# ⚙ Local Run

## Backend

```bash
./gradlew bootRun
```

---

## Frontend

```bash
npm install
npm run dev
```

---

# 🚀 Future Improvements

* ~~댓글 기능~~ → WSL 브랜치에서 구현
* Redis 적용
* 결제 API 연동
* ~~파일 업로드 기능~~ → 관리자 파일함으로 구현
* ~~Refresh Token 적용~~ → HttpOnly 쿠키와 토큰 회전으로 구현
* AWS 배포

---

# 📖 What I Learned

* Spring Security와 JWT 인증 흐름 이해
* CORS 및 preflight 요청 처리 경험
* React와 Spring Boot API 통신 구조 이해
* Docker 기반 배포 경험
* Render / Vercel 환경 변수 및 배포 경험
* Pageable 기반 페이징 처리 경험

---

# 💡 Project Goal

이 프로젝트는 단순 CRUD 구현이 아닌
실제 서비스 구조와 인증 흐름, 배포 과정을 경험하는 것을 목표로 제작했습니다.
