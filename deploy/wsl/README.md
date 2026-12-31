# WSL 우분투에 회사 서버처럼 boardspring 올리기

> 목표: 회사 CARYO 서버(nginx + API 서비스 + PostgreSQL + 자동 백업)와 **같은 구조**를 내 PC 안의 WSL 우분투에 만든다.
> 회사는 API가 Node.js, 여기서는 **Spring Boot(Java)**, 화면은 **React**.
> 비밀번호·JWT 키는 이 문서와 git에 적지 않는다.

---

## 1. 전체 그림 — 요청 하나가 지나가는 길

```txt
 브라우저 (Windows)
   │  http://localhost/...
   ▼
 ┌─────────────────────────── WSL 우분투 ───────────────────────────┐
 │  nginx (80번)                                                     │
 │   ├─ /, /posts/3, /assets/*.js  → /var/www/boardspring/ 파일 그대로 │  ← React 화면
 │   └─ /api/...                   → 127.0.0.1:8080 으로 넘김          │
 │                                     │                              │
 │  Spring Boot (8080, 서비스 boardspring-api)                        │  ← Java API
 │     │  JDBC (계정 boardspring_api)                                  │
 │     ▼                                                              │
 │  PostgreSQL 18 (5432, DB boardspring)                               │  ← 데이터
 │     ▲ 매일 03:00 pg_dump → /var/backups/boardspring-postgres/       │  ← 자동 백업
 └────────────────────────────────────────────────────────────────────┘
```

**핵심 아이디어**
- 브라우저는 **nginx 하나만** 본다. 화면도 API도 같은 주소(`http://localhost`)라서 CORS 설정이 필요 없다.
- Spring은 `127.0.0.1`(서버 안쪽)에서만 열려 있다. 밖에서 8080으로 직접 들어올 수 없다 → 반드시 nginx를 거친다.
- 각 프로그램은 **systemd 서비스**로 등록되어 있어서, 터미널을 꺼도 계속 돌고 죽으면 자동으로 다시 켜진다.

## 2. 회사 서버와 1:1 비교

| 역할 | 회사 CARYO 서버 | 내 WSL 서버 |
| --- | --- | --- |
| 웹 서버 | nginx | nginx 1.28 |
| 화면 파일 | `/var/www/caryo-test/` (html·js 직접 작성) | `/var/www/boardspring/` (React **빌드 결과** `dist`) |
| API 프로그램 | `~/caryo-api/*.js` (Node) | `~/boardspring-api/app.jar` (Spring) |
| API 서비스 이름 | `caryo-api-test` | `boardspring-api` |
| API 경로 | `/rest/v1/...` | `/api/...` |
| DB | PostgreSQL 17, 5433, `caryo_final_test` | PostgreSQL 18, 5432, `boardspring` |
| API 전용 DB 계정 | `caryo_api` | `boardspring_api` |
| 비밀값 | `.env` | `/etc/boardspring/boardspring.env` (권한 640) |
| 자동 백업 | 매일 03:00, 14일 보관 | 매일 03:00, 14일 보관 (systemd timer) |
| 배포 전 백업 | `~/deploy-날짜/` | `~/deploy-날짜_시간/` (스크립트가 자동으로) |
| 문법 검사 | `node --check` | Gradle 빌드가 컴파일하면서 검사 |

**가장 큰 차이: 빌드 단계**
- 회사(Node): 고친 `.js` 파일을 **그대로** 올리고 재시작.
- Spring/React: 소스를 **빌드**해서 나온 결과물(`app.jar`, `dist/`)을 올린다. 소스 파일(`.java`, `.jsx`)은 서버에 가지 않는다.

## 3. 파일 안내 (`deploy/wsl/`)

| 파일 | 하는 일 | 언제 실행 |
| --- | --- | --- |
| `01-db-setup.sh` | DB·전용 계정 만들고 비밀값 파일 생성 | 처음 한 번 |
| `02-server-setup.sh` | 폴더 만들고 서비스·타이머·nginx 설정 설치 | 처음 한 번 / 설정 파일 고쳤을 때 |
| `build.ps1` | (Windows) 화면·서버 테스트 → 모두 통과하면 jar 와 React dist 빌드 | 배포할 때마다 |
| `03-deploy.sh` | 백업 → md5 확인 → API 교체·재시작 → 화면 교체 | 배포할 때마다 |
| `boardspring-api.service` | Spring 을 서비스로 등록하는 설정 | 02 가 설치 |
| `boardspring-nginx.conf` | nginx 사이트 설정 | 02 가 설치 |
| `boardspring-db-backup.sh/.service/.timer` | 매일 DB 백업 | 02 가 설치 |
| `04-tunnel-setup.sh` | cloudflared 설치 + 터널 서비스 등록 (→ 10장) | 처음 한 번 |
| `boardspring-tunnel.service` | 빠른 터널을 서비스로 실행하는 설정 | 04 가 설치 |
| `tunnel-url.sh` | 지금 터널 주소 보기 (`boardspring-tunnel-url`) | 04 가 설치 |
| `vercel-deploy.ps1` | (Windows) 화면을 Vercel 연습 프로젝트에 배포 (→ 11장) | 터널 주소가 바뀔 때마다 |
| `sql/2026-12-17_user_approval.sql` | users 표에 role·status·created_at 칸 추가 (→ 12장) | 한 번 (적용 완료) |
| `sql/make-admin.sql` | 이메일로 관리자 지정 (→ 12장) | 관리자를 만들 때 |
| `sql/2026-12-18_comments_activity_logs.sql` | 댓글·활동 기록 표 (→ 23·24장) | 한 번 (적용 완료) |
| `sql/2026-12-18_post_reactions.sql` | 게시글 반응 표 (→ 25장) | 한 번 (적용 완료) |

프로젝트 쪽에 추가된 것:
- `src/main/resources/application-prod.properties` — 서버용 설정. 값은 `${DB_PASSWORD}`처럼 **환경변수 이름만** 적혀 있다.
- `build.gradle` — PostgreSQL 드라이버 한 줄.
- `src/main/reactapp/.env.wsl` — React가 API를 같은 주소로 부르게 하는 빌드 설정.

## 4. 내가 직접 해 보는 순서 (처음 구축)

> 이미 한 번 다 해 두었다. 이해를 위해 **다시 따라 해 보고 싶을 때** 이 순서로.
> `wsl -u root` = 우분투 관리자(root)로 실행 → sudo 비밀번호가 필요 없다.

**① 프로그램 설치** — 리눅스판 "앱 설치"

```powershell
wsl -d Ubuntu -u root -- bash -c "apt-get update && apt-get install -y openjdk-17-jre-headless nginx postgresql"
```
- `apt` = 우분투의 프로그램 설치 도구. 설치하면 nginx·PostgreSQL 은 서비스로 자동 등록·실행된다.
- Java 는 **JRE**(실행용)만 설치. 빌드는 Windows 에서 하므로 서버엔 JDK 가 필요 없다.

**② DB 준비**

```powershell
wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/01-db-setup.sh
```
- `/mnt/c/...` = WSL 안에서 본 Windows 의 C 드라이브.
- `postgres` 는 DB 관리자 계정. 앱은 관리자 대신 **전용 계정**(`boardspring_api`)을 쓴다 → 앱이 털려도 다른 DB 는 못 건드림.
- 회사는 표를 관리자가 만들고 `GRANT` 로 권한을 주지만, 여기서는 JPA 가 표를 직접 만들기(`ddl-auto=update`) 때문에 전용 계정을 DB **주인(OWNER)** 으로 했다.

**③ 서버 설정 설치**

```powershell
wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/02-server-setup.sh
```
- `systemctl daemon-reload` = "서비스 파일 새로 읽어라"
- `systemctl enable` = "WSL 켜질 때 자동 실행"
- `nginx -t` 통과 후에만 `reload` → 설정 오타로 사이트가 죽는 걸 막음.

## 5. 배포 (코드를 고칠 때마다)

```powershell
.\deploy\wsl\build.ps1
```

```powershell
wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/03-deploy.sh
```

`03-deploy.sh` 가 하는 일 = 회사 배포 체크리스트를 자동화한 것:

1. **서버 백업** — 지금 돌고 있는 `app.jar` 와 화면 폴더를 `~/deploy-날짜_시간/` 에 복사
2. **/tmp 로 올리고 md5 비교** — PC 파일과 서버 파일 지문이 다르면 중단
3. **API 교체 + 재시작** — `systemctl restart` 후 `/api/posts` 가 200 을 줄 때까지 최대 60초 확인
4. **화면 재료(js·css)** 먼저 복사
5. **index.html 마지막** — 재료가 다 깔린 뒤 입구를 바꿈 + `chmod -R a+rX` (nginx 가 읽을 수 있게)

> React 빌드 파일 이름에 해시가 붙어서(`index-BizjEPaJ.js`) 회사처럼 `?v=날짜` 를 손으로 바꿀 필요가 없다. 내용이 바뀌면 이름이 바뀐다.

## 6. 되돌리기

```bash
# WSL 안에서 (wsl -d Ubuntu -u root)
cp ~magnoria/deploy-<날짜_시간>/app.jar /home/magnoria/boardspring-api/app.jar
systemctl restart boardspring-api
rsync -a --delete ~magnoria/deploy-<날짜_시간>/web/ /var/www/boardspring/
```

DB 를 백업 시점으로 되살리기 (데이터가 백업 시점으로 돌아감 — 신중히):

```bash
systemctl stop boardspring-api
sudo -u postgres pg_restore -d boardspring --clean /var/backups/boardspring-postgres/<파일>.dump
systemctl start boardspring-api
```

## 7. 매일 보는 확인 명령 (보기만 함)

`wsl -d Ubuntu` 로 들어가서:

| 용도 | 명령 |
| --- | --- |
| 서비스 한 번에 | `for s in nginx boardspring-api postgresql; do echo "$s: $(systemctl is-active $s)"; done` |
| API 상태 | `sudo systemctl status boardspring-api --no-pager \| head -5` |
| API 로그 | `sudo journalctl -u boardspring-api -n 50 --no-pager` |
| API 로그 실시간 | `sudo journalctl -u boardspring-api -f` |
| nginx 오류 로그 | `sudo tail -n 30 /var/log/nginx/error.log` |
| nginx 설정 검사 | `sudo nginx -t` |
| DB 상태 | `pg_lsclusters` → `18 main 5432 online` |
| DB 들어가기 | `sudo -u postgres psql -d boardspring` (`\dt` 표 목록, `\q` 나가기) |
| 백업 목록 | `sudo ls -lh /var/backups/boardspring-postgres/` |
| 다음 백업 시각 | `systemctl list-timers boardspring-db-backup.timer` |
| 지금 바로 백업 | `sudo systemctl start boardspring-db-backup` |
| 디스크 | `df -h /` |

## 8. WSL 이라서 다른 점 (진짜 서버와 차이)

- **WSL 이 꺼져 있으면 사이트도 꺼진다.** Windows 를 재부팅했거나 `wsl --shutdown` 후에는 `wsl -d Ubuntu` 한 번 실행하면 등록해 둔 서비스가 자동으로 다시 켜진다.
- WSL 은 아무 창도 없으면 잠시 뒤 스스로 꺼질 수 있다. 계속 켜 두고 싶으면 우분투 창 하나를 열어 둔다.
- 03:00 에 PC 가 꺼져 있었다면, 타이머의 `Persistent=true` 덕분에 **다음에 WSL 이 켜질 때** 놓친 백업을 실행한다.
- `localhost` 는 Windows 와 WSL 이 공유한다. 그래서 Windows 브라우저에서 `http://localhost` 로 바로 열린다.
- 회사 서버는 PC → `scp` 로 파일을 보내지만, WSL 은 `/mnt/c` 로 Windows 파일을 바로 읽는다. 그래서 배포 스크립트가 `/tmp` 로 **복사**하는 단계로 scp 를 흉내 낸다.

## 9. 용어

| 용어 | 뜻 |
| --- | --- |
| WSL | Windows 안에서 진짜 리눅스(우분투)를 돌리는 기능 |
| systemd / systemctl | 리눅스의 "서비스 관리자" / 그것을 조작하는 명령 |
| journalctl | 서비스 로그 보는 명령 |
| 리버스 프록시 | nginx 가 요청을 받아 뒤쪽 프로그램(Spring)에 대신 전달하는 것 |
| 프로필(prod) | Spring 이 상황별로 다른 설정 파일(`application-prod.properties`)을 쓰는 기능 |
| 환경변수 | 프로그램 밖에서 넣어 주는 값. 비밀번호를 코드에 안 적기 위해 사용 |
| jar | Spring 앱 전체를 묶은 실행 파일 하나 (`java -jar app.jar`) |
| dist | React 를 빌드한 결과 (html + js + css). 서버에는 이것만 올라감 |
| pg_dump / pg_restore | PostgreSQL 백업 / 되살리기 |
| timer | systemd 의 예약 작업 (cron 과 비슷) |
| 터널 (tunnel) | 내 PC 가 먼저 바깥(Cloudflare)으로 연결을 열어 두고, 바깥 요청을 그 연결로 받아오는 방식 |
| rewrite | Vercel 이 받은 요청을 다른 주소로 몰래 넘겨 주는 설정. 브라우저 주소창은 그대로 |
| production / preview | Vercel 의 정식 주소 배포 / 브랜치·시험용 배포 |

---

# 2부. 인터넷에 공개하기 — Vercel(화면) + WSL(API·DB)

> 목표: 다른 사람 휴대폰에서도 `https://boardspring-wsl.vercel.app` 으로 들어와 글을 쓰면, **내 PC 의 WSL** 에 저장되게 만들기.
> 연습용이라 **기존 운영 프로젝트 `boardspring`(GitHub master 자동 배포)은 건드리지 않고**, 새 프로젝트 `boardspring-wsl` 을 쓴다.

## 10. 왜 터널이 필요한가

`http://localhost` 는 **내 PC 안에서만** 통하는 주소다. Vercel 에 올린 화면은 **사용자 브라우저**에서 돌기 때문에, 그 브라우저가 내 PC 의 WSL 을 찾아올 길이 없다. 게다가 Vercel 은 https 라서 API 도 https 여야 한다(아니면 브라우저가 막음).

```txt
 [보통 서버]   사용자 ──────────────────────────▶ 서버(공인 IP, 80/443 열림)

 [터널]        사용자 ──▶ Cloudflare ◀══════════ cloudflared (내 PC 의 WSL)
                         (https 주소 발급)   ↑ 내 PC 가 "먼저" 밖으로 연결을 열어 둠
                                             → 공유기 포트포워딩·공인 IP·인증서 필요 없음
```

| 방식 | 장점 | 단점 |
| --- | --- | --- |
| **빠른 터널** (지금 쓰는 것) `https://<단어4개>.trycloudflare.com` | 계정 없이 바로 | **켤 때마다 주소가 바뀜** → Vercel 다시 배포 |
| 이름 있는 터널 | 주소 고정, 운영용 | Cloudflare 계정 + 내 도메인 필요 |

### 10-1. 설치 (처음 한 번)

```powershell
wsl.exe -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/04-tunnel-setup.sh
```

스크립트가 하는 일:
1. Cloudflare **공식 apt 저장소**를 등록하고 `apt-get install cloudflared` (서명 키로 진짜 Cloudflare 파일인지 확인)
2. `boardspring-tunnel` 서비스 등록 → `cloudflared tunnel --url http://127.0.0.1:80` 을 항상 실행
   - `DynamicUser=yes` = 실행할 때마다 권한 없는 임시 계정을 만들어 씀 (터널은 root 가 필요 없음)
3. 로그에서 `https://....trycloudflare.com` 주소를 찾아 출력

### 10-2. 확인

```powershell
wsl.exe -d Ubuntu -u root -- boardspring-tunnel-url
```

나온 주소를 브라우저에 열어 게시판이 보이면 성공. `<주소>/api/posts` 를 열면 글 목록 JSON 이 보인다.
**흐름: 브라우저 → Cloudflare → cloudflared → nginx → Spring → PostgreSQL**

### 10-3. 터널 관리 명령 (WSL 안에서)

| 용도 | 명령 |
| --- | --- |
| 상태 | `sudo systemctl status boardspring-tunnel --no-pager \| head -5` |
| 지금 주소 | `boardspring-tunnel-url` |
| 로그 | `sudo journalctl -u boardspring-tunnel -n 30 --no-pager` |
| 공개 중지 | `sudo systemctl stop boardspring-tunnel` (사이트는 내 PC 에서만 보이게 됨) |
| 다시 공개 | `sudo systemctl start boardspring-tunnel` → **주소가 바뀜** → 11-3 다시 |
| 부팅 때 자동 공개 끄기 | `sudo systemctl disable boardspring-tunnel` |

## 11. Vercel 에 화면 올리기

### 11-1. 구조 — rewrite 로 API 를 터널로 넘긴다

```txt
 https://boardspring-wsl.vercel.app/posts/3   → Vercel 이 index.html (React)
 https://boardspring-wsl.vercel.app/api/posts → Vercel 이 터널 주소/api/posts 로 넘김 → WSL
```

- React 는 WSL 용과 **똑같은 빌드**(`--mode wsl`, API 주소 빈 값)를 쓴다. 화면 코드는 항상 "같은 주소의 `/api`" 만 부른다.
- 그 `/api` 를 어디로 보낼지는 **앞단이 결정**한다: WSL 에선 nginx 가, Vercel 에선 `vercel.json` 의 rewrite 가.
  → 브라우저 입장에선 모두 같은 주소라 **CORS 가 생기지 않는다**.

`vercel-deploy.ps1` 이 만드는 `vercel.json` 예:

```json
{
  "rewrites": [
    { "source": "/api/:path*", "destination": "https://<터널주소>/api/:path*" },
    { "source": "/(.*)",       "destination": "/index.html" }
  ]
}
```

- 위에서부터 차례로 맞춰 본다. 두 번째 줄은 nginx 의 `try_files ... /index.html` 과 같은 역할 (React 라우터 주소 새로고침용).
- 실제 파일(`/assets/*.js` 등)은 rewrite 보다 먼저 그대로 나간다.

### 11-2. 처음 한 번: Vercel CLI 로그인

**내 PowerShell 창**에서 직접 실행 (브라우저가 열리면 내 Vercel 계정으로 로그인):

```powershell
npx vercel@latest login
```

- `npx` = 설치 없이 npm 패키지를 받아서 바로 실행. `vercel@latest` = Vercel 공식 CLI 최신판.
- 로그인 정보는 `%APPDATA%\com.vercel.cli` 에 저장된다.

### 11-3. 배포 (터널 주소가 바뀔 때마다)

```powershell
.\deploy\wsl\build.ps1
```

```powershell
.\deploy\wsl\vercel-deploy.ps1
```

스크립트가 하는 일:
1. WSL 에서 지금 터널 주소를 읽는다
2. **저장소 밖** `%USERPROFILE%\vercel-deploy\boardspring-wsl\` 에 React `dist` 만 복사 (저장소 안이면 중단 — 11-8 사고)
3. 그 주소로 `vercel.json` 을 만든다
4. `vercel deploy --cwd <배포폴더> --prod --yes` — 어느 프로젝트로 갈지는 배포 폴더의 `.vercel\project.json` 에 기록돼 있다
5. **자체 점검** — 화면 `/` 는 200, `build.gradle` 같은 저장소 파일은 404 여야 통과

빌드 없이 터널 주소만 바뀐 경우엔 `vercel-deploy.ps1` 만 다시 실행하면 된다.

### 11-4. 확인

1. `https://boardspring-wsl.vercel.app` 접속 → 게시판이 보이는지
2. 회원가입·로그인·글쓰기
3. WSL 에서 들어왔는지 확인:
   ```bash
   sudo -u postgres psql -d boardspring -c "select id, title from posts order by id desc limit 5"
   ```
4. 휴대폰(와이파이 끄고 LTE)으로도 열어 보기 → 진짜 인터넷에서 되는지

### 11-5. 안 될 때

| 증상 | 원인·확인 |
| --- | --- |
| Vercel 오류 화면 `DNS_HOSTNAME_NOT_FOUND` | `vercel.json` 에 적힌 **옛 터널 주소가 사라짐**. Vercel 이 그 이름을 인터넷에서 못 찾는 것. 거의 항상 WSL 이 꺼졌다 켜져서 주소가 바뀐 경우 → 11-6 으로 WSL 을 안 꺼지게 한 뒤 11-3 다시 (실제로 겪음: 배포한 주소 `chapters-...`, 지금 주소 `gig-...`) |
| 화면은 뜨는데 글 목록이 안 나옴 | 터널 주소가 바뀜 → `boardspring-tunnel-url` 확인 후 11-3 다시 |
| 위와 같은데 주소는 그대로 | PC/WSL 꺼짐, 또는 API 꺼짐 → `systemctl is-active boardspring-api boardspring-tunnel nginx` |
| 502 / 530 오류 | cloudflared 는 살아 있는데 nginx·Spring 이 응답 안 함 → nginx·API 로그 |
| 잘 되다가 갑자기 전부 안 됨 | **WSL 이 저절로 꺼짐**(11-6). 다시 켜지면 터널 주소도 바뀜 |
| `/posts/3` 새로고침 시 404 | `vercel.json` 의 두 번째 rewrite 빠짐 |
| Vercel 로그인 창이 뜸 | preview 주소로 들어감(팀 보호 설정). `boardspring-wsl.vercel.app` 정식 주소로 접속 |

### 11-6. WSL 이 저절로 꺼지는 문제 (실제로 겪음)

WSL 은 **열린 우분투 창이 없으면 잠시 뒤 스스로 꺼진다.** 꺼지면 nginx·Spring·DB·터널이 다 멈추고, 다음에 켜질 때 터널 주소가 **새로 바뀐다.**
(구축 중에도 `uptime` 이 `up 0 min` 으로 나오며 주소가 `conversations-...` → `suggesting-...` 으로 바뀌었다.)

> 확인법: `wsl.exe -d Ubuntu -- uptime` 이 `up 0 min` 이면 방금 새로 켜진 것 = 주소가 바뀌었을 가능성이 높다.
> 주의: `wsl.exe ... 명령` 을 한 번 실행하고 끝나는 것도 "창이 닫힌 것"과 같다. 명령이 끝나면 다시 꺼질 수 있다.

해결 방법 두 가지 (**빠른 터널을 쓰는 한 2번을 추천**):

1. **간단:** 공개하는 동안 우분투 창(`wsl.exe -d Ubuntu`)을 하나 열어 두고 닫지 않는다.
2. **설정 (추천):** `C:\Users\dlfkd\.wslconfig` 파일에 아래를 넣고 `wsl --shutdown` 후 다시 켠다. 창이 없어도 WSL 이 꺼지지 않는다. (대신 PC 메모리를 계속 차지하니, 연습이 끝나면 지우거나 `wsl --shutdown`)
   ```ini
   [general]
   instanceIdleTimeout=-1

   [wsl2]
   vmIdleTimeout=-1
   ```

**적용 기록 (2026-12-17):** 2번 설정을 넣고 `wsl --shutdown` → 다시 켬. 전에는 명령이 끝나고 1분 안에 꺼졌지만, 설정 후에는 창 없이 90초가 지나도 `Running` 이었고 터널 주소도 그대로였다. **주소가 이제 고정된 건 아니다.** PC 재부팅이나 `wsl --shutdown` 뒤에는 여전히 바뀌니, 그때는 11-3 을 다시 한다.

설정을 원래대로 돌리려면 `.wslconfig` 에서 `instanceIdleTimeout`, `vmIdleTimeout` 두 줄을 지우고 `wsl --shutdown`.

### 11-8. 사고 기록 — 저장소 전체가 Vercel 에 공개됨 (2026-12-17)

**증상:** `https://boardspring-wsl.vercel.app` 이 `404 NOT_FOUND`. 그런데 `/api/posts` 는 200.

**원인 찾기:** Vercel 에 올라간 파일 목록을 보니 화면 파일만이 아니라 **저장소 전체**(소스, jar, `.idea`, 설정 파일)가 올라가 있었다.
그리고 `/src/main/resources/application-local.properties` 같은 주소가 **누구나 열 수 있는 200** 이었다.

```txt
 배포 폴더: boardspring\build\boardspring-wsl   ← git 저장소 "안"
 Vercel CLI: "git 저장소 안이네?" → 저장소 맨 위에 .vercel\repo.json 생성
             { "name": "boardspring-wsl", "directory": "." }   ← 저장소 전체 = 이 프로젝트
 → 다음 배포부터 저장소 전체를 업로드, 맨 위(index.html 없음)를 사이트로 내보냄 → 404
 → 대신 모든 파일이 그 경로 그대로 공개
```

**조치 순서 (실무에서도 이 순서):**
1. **노출부터 막기** — Vercel 프로젝트 `boardspring-wsl` 일시정지(Pause) → 모든 주소 503 확인. 지우기보다 먼저, 되돌릴 수 있는 방법으로 빠르게.
2. **무엇이 새었는지 확인** — 값은 화면에 찍지 않고 "어떤 종류의 비밀이 어느 파일에" 만 확인.
3. **원인 제거** — 저장소 맨 위 `.vercel\` 삭제, 배포 폴더를 저장소 밖(`%USERPROFILE%\vercel-deploy\boardspring-wsl`)으로.
4. **재발 방지** — `vercel-deploy.ps1` 에 (a) 저장소 안이면 중단, (b) 올릴 파일 목록 출력, (c) 배포 후 `build.gradle` 등이 열리면 실패 처리.
5. **새어 나간 비밀 교체** — 아래 표.
6. **문제 배포 삭제** — 새어 나간 파일이 든 옛 배포 기록 지우기.

**새어 나간 것과 할 일:**

| 파일 | 들어 있던 것 | 할 일 |
| --- | --- | --- |
| `application-local.properties` | 로컬 MySQL 비밀번호, JWT 키 | MySQL 비밀번호 변경 (같은 비밀번호를 다른 곳에도 쓰면 거기도) |
| `application.properties` | DB 비밀번호, JWT 키 | 이미 GitHub 에도 올라가 있던 파일. 실제로 쓰는 값이면 변경하고, 값은 환경변수로 옮기기 |
| `.idea/shelf/.../shelved.patch` | DB 비밀번호 1개 (IntelliJ "Shelve" 기록) | 어느 DB 것인지 확인 후 변경 (Render·Supabase 라면 꼭) |
| jar, 소스 코드 | 코드 전체 | 비밀이 코드에 없으면 큰 문제 없음 |
| **WSL 서버 비밀** `/etc/boardspring/boardspring.env` | — | 저장소 밖이라 **안 새었음** |

**점검 스크립트가 틀린 경보를 낸 일 (같은 날):** 다시 배포한 뒤 자체 점검이 "`/build.gradle` 이 공개되어 있습니다" 라고 경고했다.
실제로 열어 보니 내용은 React 화면(`index.html`)이었다. `vercel.json` 의 `/(.*) → /index.html` 규칙은 **없는 주소에도 200 + index.html** 을 돌려주므로, 상태 코드만 보면 모든 주소가 "열림"으로 보인다.
→ 점검은 **내용**으로 해야 한다 (React 화면이면 정상, 다른 내용이면 노출). 스크립트를 그렇게 고쳤다.
경보가 울리면 당황하지 말고 **직접 열어서 내용을 확인** → 진짜인지 판단하는 것도 실무 순서다.

**배운 점:**
- 배포 도구는 "내가 준 폴더" 가 아니라 **자기 기준(git 저장소 맨 위)** 으로 범위를 정할 수 있다. 무엇이 올라가는지 **목록으로 확인**하고, 올린 뒤 **밖에서 직접 열어 보는** 단계가 필요하다.
- 비밀번호를 파일에 적어 두면 언젠가 어딘가로 따라간다. 회사 서버처럼 `.env`·환경변수로, 저장소 밖에 둔다.

### 11-7. 공개할 때 주의

- 주소를 아는 사람은 **누구나 회원가입·글쓰기**가 된다. 연습이 끝나면 `sudo systemctl stop boardspring-tunnel`.
- 밖으로 열리는 건 nginx(80) 하나뿐. PostgreSQL(5432)·Spring(8080)은 `127.0.0.1` 에만 열려 있어 직접 접근 불가.
- PC·WSL 이 꺼지면 화면은 Vercel 에서 계속 뜨지만 **로그인·글 목록은 멈춘다**. 항상 켜진 운영이 필요하면 Render + Supabase 구성으로.

---

# 3부. 회원가입 관리자 승인

> 목표: 공개된 사이트에 **아무나 가입해서 글을 쓰지 못하게** 한다. 가입하면 "승인 대기"가 되고, 관리자가 승인해야 로그인된다. 회사 내부 시스템에서 흔히 쓰는 방식이다.

## 12. 흐름

```txt
 [가입]    회원가입 → users 에 status = PENDING 으로 저장 → "관리자 승인 후 로그인할 수 있습니다"
 [로그인]  비밀번호 확인 → status 확인
             PENDING  → 403 "관리자 승인 대기 중입니다"
             REJECTED → 403 "가입이 거절된 계정입니다"
             APPROVED → 토큰 발급 (토큰 안에 role 도 넣음)
 [관리자]  상단 "회원 관리" → 승인 대기 목록 → 승인 / 거절
```

### 12-1. 무엇이 바뀌었나

**DB** — `users` 표에 칸 3개

| 칸 | 값 | 뜻 |
| --- | --- | --- |
| `role` | `USER` / `ADMIN` | 관리자인지 |
| `status` | `PENDING` / `APPROVED` / `REJECTED` | 승인 상태 |
| `created_at` | 시각 | 가입 신청 시각 |

**서버 (Spring)**

| 파일 | 바뀐 점 |
| --- | --- |
| `entity/UserRole`, `entity/UserStatus` | 새 enum — 정해진 값만 쓰게 |
| `entity/User` | 위 3칸 + `approve()`, `reject()`. 새 회원 기본값 `PENDING` |
| `service/UserService` | 가입 응답에 안내 문구. 로그인 때 **비밀번호 확인 후** 상태 확인 |
| `jwt/JwtUtil` | 토큰에 `role` 넣기 |
| `config/JwtFilter` | 토큰의 role → `ROLE_ADMIN` 권한으로 바꿔서 Spring Security 에 알려 줌 |
| `config/SecurityConfig` | `/api/admin/**` 는 `hasRole("ADMIN")` 만 통과 |
| `controller/AdminController`, `service/AdminService` | 목록·승인·거절 API. 자기 자신은 못 바꿈 |
| `exception/*` | 오류를 `{ "message": "..." }` + 알맞은 상태 코드(400/403)로 돌려줌 |

**화면 (React)**

| 파일 | 바뀐 점 |
| --- | --- |
| `api/auth.js` | 오류 JSON 에서 `message` 만 꺼내고, 상태 코드를 `error.status` 로 전달 |
| `pages/SignupPage` | 승인 안내 문구 |
| `pages/LoginPage` | 403 이면 서버 문구(승인 대기·거절) 그대로 표시. `role` 저장 |
| `components/Layout` | 관리자에게만 "회원 관리" 메뉴 |
| `pages/AdminUsersPage` | 새 화면 `/admin/users` — 승인 대기/전체, 승인·거절 버튼 |

### 12-2. 꼭 이해할 보안 포인트

1. **화면에서 메뉴를 숨기는 건 보안이 아니다.** 누구나 개발자 도구로 `/admin/users` 에 들어갈 수 있다. 진짜 보호는 서버의 `hasRole("ADMIN")` 이다. (시험: 일반 회원 토큰으로 `/api/admin/users` → 403)
2. **비밀번호를 먼저 확인하고, 그다음 상태를 본다.** 순서가 반대면 비밀번호를 몰라도 "이 이메일은 승인 대기 중"이라는 정보가 새어 나간다.
3. **첫 관리자는 화면에서 못 만든다.** "관리자를 만드는 권한"은 관리자에게만 있어야 하므로, 맨 처음 한 명은 서버에 들어갈 수 있는 사람이 DB 에서 직접 지정한다(12-4).
4. **토큰의 한계:** 역할을 토큰에 넣었기 때문에, 관리자를 일반 회원으로 내려도 **이미 받은 토큰은 만료(1시간)까지 관리자 권한을 가진다.** 실무에선 만료를 짧게 하거나 요청마다 DB 를 다시 확인한다.

### 12-3. 배포 순서 (이미 적용 완료 — 다시 해 볼 때 참고)

회사 가이드와 같은 **SQL → API → 화면** 순서.

**① SQL** — 새 API 가 새 칸을 읽으므로 DB 먼저

```powershell
wsl.exe -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/2026-12-17_user_approval.sql"
```

- 기존 회원은 `APPROVED` 로 채운다(이미 쓰던 사람이 갑자기 못 들어오면 안 되니까). 그 뒤 기본값만 `PENDING` 으로 바꾼다.
- `IF NOT EXISTS` 라서 두 번 실행해도 안전하다.
- `-f 파일` 대신 `< 파일` 을 쓰는 이유: 회사 가이드 4-6과 같음 (postgres 계정이 파일을 못 읽는 문제 피하기).

**② API + ③ 화면**

```powershell
.\deploy\wsl\build.ps1
```

```powershell
wsl.exe -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/03-deploy.sh
```

**④ Vercel 화면도 새로** (새 화면 파일을 Vercel 에도 올려야 함)

```powershell
.\deploy\wsl\vercel-deploy.ps1
```

### 12-4. 첫 관리자 만들기 — 직접 해 볼 것

시험 계정은 모두 지웠다. 지금 DB 는 비어 있다.

1. `http://localhost/signup` 에서 **내 계정**으로 가입 → "승인 대기" 안내가 뜬다
2. 로그인해 보면 "관리자 승인 대기 중입니다" (정상)
3. 내 이메일을 관리자로 지정 (이메일 부분만 바꾸기, 작은따옴표 유지):
   ```powershell
   wsl.exe -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 -v email=\""'내이메일@example.com'\"" < /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/make-admin.sql"
   ```
   결과 표에 `ADMIN | APPROVED` 가 나오면 성공. `(0 rows)` 면 이메일 오타.
4. 로그인 → 상단에 **회원 관리** 메뉴가 보인다
5. 다른 브라우저(시크릿 창)에서 다른 이메일로 가입 → 관리자 화면 "승인 대기"에 나타남 → 승인 → 그 계정으로 로그인 되는지 확인

### 12-5. 직접 API 로 시험해 보기 (선택)

| 요청 | 기대 결과 |
| --- | --- |
| 가입 `POST /api/users/signup` | 201, `"status":"PENDING"` |
| 승인 전 로그인 | 403 `관리자 승인 대기 중입니다` |
| 비밀번호 틀림 | 400 `이메일 또는 비밀번호가 올바르지 않습니다` |
| 토큰 없이 `GET /api/admin/users` | 403 |
| 일반 회원 토큰으로 같은 요청 | 403 |
| 관리자 토큰으로 `GET /api/admin/users?status=PENDING` | 200, 대기 목록 |
| `POST /api/admin/users/{id}/approve` | 200, `"status":"APPROVED"` |
| 관리자가 자기 자신을 거절 | 400 `자기 자신의 상태는 바꿀 수 없습니다` |
| 거절된 계정 로그인 | 403 `가입이 거절된 계정입니다` |

(2026-12-17 구축 때 위 표를 모두 시험해서 통과했다.)

### 12-6. 로컬 개발(MySQL·H2)에서는

- **H2**(기본 프로필): 실행할 때마다 표를 새로 만드므로 따로 할 일 없음. 단, 관리자는 매번 없으니 시험하려면 H2 콘솔이나 `data.sql` 로 지정.
- **MySQL**(`local` 프로필): JPA 가 칸을 추가하지만 **기존 회원은 status 가 비어(NULL) 로그인이 막힌다.** 한 번 실행:
  ```sql
  UPDATE users SET role = 'USER' WHERE role IS NULL;
  UPDATE users SET status = 'APPROVED' WHERE status IS NULL;
  ```

---

# 4부. 코드를 고치면 언제 반영되나 — 수동 배포와 자동 배포

## 13. 지금 구조: 전부 "수동 배포"

**코드를 고치고 저장해도 서버와 Vercel 은 저절로 바뀌지 않는다.** 결과물을 만들어(빌드) 올려야(배포) 바뀐다. 회사 서버도 scp 로 직접 올리므로 같은 방식이다.

| 어디 | 무엇이 올라가나 | 반영 방법 |
| --- | --- | --- |
| WSL 서버 (`http://localhost`) | `app.jar` + React `dist` | `build.ps1` → `03-deploy.sh` |
| Vercel 연습 프로젝트 `boardspring-wsl` | React `dist` + `vercel.json` | `vercel-deploy.ps1` |
| Vercel 운영 프로젝트 `boardspring` | (GitHub 소스를 Vercel 이 직접 빌드) | **`master` 에 push 하면 자동** |

### 13-1. 코드를 고친 뒤 순서

```powershell
.\deploy\wsl\build.ps1
```

```powershell
wsl.exe -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/03-deploy.sh
```

```powershell
.\deploy\wsl\vercel-deploy.ps1
```

| 무엇을 고쳤나 | 필요한 단계 |
| --- | --- |
| Java (Spring) 만 | 1 → 2. Vercel 은 화면이 그대로라 안 해도 됨 (API 는 터널로 WSL 을 부르므로 바로 새 API 를 씀) |
| React (jsx·css) 만 | 1 → 2 → 3. 둘 다 화면 파일을 따로 갖고 있으므로 **두 군데 모두** 올려야 함 |
| DB 칸 추가 | **SQL 먼저** (12-3 ①) → 1 → 2 → 3 |
| 아무것도 안 고쳤는데 터널 주소만 바뀜 | 3 만 |

### 13-2. 왜 `boardspring` 은 자동이고 `boardspring-wsl` 은 수동인가

| | `boardspring` (운영) | `boardspring-wsl` (연습) |
| --- | --- | --- |
| 연결 | GitHub `magnoria/boardspring` 과 연결 | 연결 없음 — 내 PC 폴더를 CLI 로 업로드 |
| 배포 시점 | `master` push → 운영 배포 / 다른 브랜치 push → 미리보기(preview) 배포 | `vercel-deploy.ps1` 실행할 때만 |
| API 주소 | Vercel 환경변수 `VITE_API_BASE_URL` | `vercel.json` rewrite (터널 주소) |

- Vercel 은 GitHub 에 **웹훅**(push 가 일어나면 알려 주는 연결)을 걸어 두고, 알림이 오면 소스를 받아 직접 빌드한다. 이것이 "자동 배포".
- `boardspring-wsl` 은 Vercel 입장에서 그냥 업로드된 파일 묶음이라, 코드가 바뀌었는지 알 방법이 없다.
- **주의:** 운영 프로젝트는 `master` 에 push 하는 순간 실제 사이트가 바뀐다. 연습 중인 코드를 `master` 에 올리면 그대로 운영에 나간다 → 연습은 다른 브랜치에서.

## 14. 자동으로 바꾸려면 (다음 단계 공부)

### 14-1. 화면 자동 배포 — 걸림돌은 "바뀌는 터널 주소"

`boardspring-wsl` 도 GitHub 과 연결하면 push 때 자동 배포된다. 하지만 지금은 **빠른 터널 주소가 WSL 을 켤 때마다 바뀌어서**, `vercel.json` 의 주소를 매번 고쳐 커밋해야 한다 → 자동 배포의 의미가 없다.

순서:
1. **이름 있는 터널**로 바꿔 주소 고정 (Cloudflare 계정 + 도메인 필요). 예: `api.내도메인.com`
2. 고정 주소를 넣은 `vercel.json` 을 저장소에 커밋
3. Vercel 프로젝트를 GitHub 저장소·브랜치와 연결 → 이후 **push 만 하면 화면 자동 배포**

### 14-2. 서버(Spring) 자동 배포 — CI/CD

화면을 자동으로 해도 **WSL 의 `app.jar` 는 여전히 수동**이다. 서버까지 자동으로 하려면 CI/CD 가 필요하다.

```txt
 push → GitHub Actions(빌드·테스트) → 결과물(jar)을 서버로 전송 → 서버에서 03-deploy 와 같은 단계 실행
```

- CI (Continuous Integration): push 할 때마다 자동으로 빌드·테스트
- CD (Continuous Deployment): 통과하면 자동으로 서버에 배포
- WSL 은 내 PC 안이라 GitHub 이 직접 들어올 수 없다 → 내 PC 에 **self-hosted runner** 를 두거나, 터널을 통해 배포 신호를 받는 방식이 필요

### 14-3. 지금은 왜 수동이 좋은가

- 무엇이 **어디에** 올라가는지(jar 는 WSL, dist 는 WSL 과 Vercel 두 곳) 눈으로 확인하며 익힐 수 있다.
- 배포 스크립트의 단계(백업 → md5 → 재시작 → 확인 → 화면 → index.html)가 나중에 CI/CD 에 그대로 옮겨진다. 자동화는 **수동 순서를 정확히 아는 것**에서 시작한다.

---

# 5부. 화면 크기에 자동으로 맞추기 (반응형)

## 15. 반응형이 하는 일

같은 HTML 을 쓰고, **CSS 가 화면 너비를 보고** 배치를 바꾼다. 서버·API 는 그대로다.

```txt
 화면 너비        메뉴바                     게시글·회원 표
 ~768px          위쪽 막대 + ☰ 로 펼침        카드 목록 (한 줄 = 한 장)
 769~1024px      왼쪽, 폭 200px              표
 1025px~         왼쪽, 폭 240px              표
 1440px~         왼쪽, 폭 260px              표
 2000px~         왼쪽, 폭 300px + 글자 18px   표  (고해상도 노트북·QHD 모니터)
```

전체 폭은 `width: calc(100% - clamp(24px, 5vw, 128px))` — 양옆 여백만 조금 남기고 화면 폭을 다 쓴다 (어느 크기에서도 약 95%).

**시행착오 기록:**
1. 처음엔 `1280px` 고정 → 1920px 모니터에서 양쪽이 300px 씩 빔.
2. `min(92vw, 1760px)` 로 상한을 둠 → 그래도 **고해상도 노트북(브라우저 기준 2560px)** 에서는 1760px 에서 멈춰 화면의 69% 만 씀.
   (`Ctrl+F5` 로도 안 바뀌어서 캐시 문제가 아니라 상한 문제였음 — 화면 비율 69% = 1760 ÷ 2560 으로 확인)
3. 상한을 없애고, 2000px 이상에서는 글자·메뉴바를 같이 키워 휑하지 않게 함.

**내 화면이 브라우저 기준 몇 px 인지 확인:** 크롬 `F12` → Console 에 `innerWidth` 입력.

### 15-1. 어떻게 동작하나

1. **viewport 태그** — `index.html` 의 `<meta name="viewport" content="width=device-width">`.
   이게 없으면 휴대폰이 PC 화면(980px)으로 그려 놓고 축소해서 글씨가 깨알처럼 보인다.
2. **미디어 쿼리** — `@media (max-width: 768px) { ... }` = "너비가 768px 이하일 때만 이 규칙 적용".
3. **표 → 카드** — 휴대폰에서는 `table, tr, td` 를 전부 `display: block` 으로 바꿔 줄마다 카드가 되게 한다.
   머리줄(`thead`)은 숨기고, 대신 칸마다 붙인 이름표를 앞에 보여 준다.
   ```jsx
   <td data-label="신청일">2026-12-17 21:13</td>
   ```
   ```css
   .card-table td[data-label]::before { content: attr(data-label); }  /* → "신청일   2026-12-17 21:13" */
   ```
4. **넘침 방지** — 긴 제목·이메일은 `overflow-wrap: anywhere` 로 줄바꿈, 이미지는 `max-width: 100%`.

### 15-2. 고친 파일

| 파일 | 바뀐 것 |
| --- | --- |
| `src/main/reactapp/src/styles.css` | 맨 아래 "반응형" 구역: 태블릿 폭, 휴대폰 카드, 버튼 크기 통일 |
| `pages/PostListPage.jsx` | 표에 `post-table`, 칸에 `cell-no` / `cell-writer` (카드에서 번호·작성자를 아래 한 줄로) |
| `pages/AdminUsersPage.jsx` | 표에 `card-table`, 칸마다 `data-label` (카드에서 "라벨 : 값") |

### 15-3. 직접 확인하는 법

- 크롬에서 `F12` → 왼쪽 위 휴대폰 모양 아이콘(`Ctrl+Shift+M`) → 위쪽에서 기기(iPhone 등) 선택.
- 창 너비를 손으로 줄였다 늘려 보면 768px·1024px 에서 배치가 바뀌는 게 보인다.
- 확인한 크기: 375(휴대폰), 768(태블릿), 1024, 1440. 휴대폰 너비에서 모든 페이지에 **가로 스크롤 없음**.

### 15-4. 반영 순서 (화면만 바뀌었으므로)

```powershell
.\deploy\wsl\build.ps1                                                     # jar + dist
wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/03-deploy.sh   # WSL (jar 는 같으면 그대로)
.\deploy\wsl\vercel-deploy.ps1                                             # Vercel
```

### 15-5. 배포했는데 화면이 그대로일 때 (브라우저 캐시)

**증상:** 서버에는 새 CSS 가 있는데(`curl http://localhost/` 로 보면 새 파일 이름) 내 크롬에서는 예전 모습.

**원인:** 브라우저가 예전 `index.html` 을 저장해 두고 재사용 → 그 안에 적힌 예전 css 파일을 계속 씀.
nginx 가 `index.html` 에 캐시 규칙을 안 주면 브라우저가 "한동안 써도 되겠지" 하고 알아서 재사용한다.

**해결 (서버):** `boardspring-nginx.conf` 의 `location /` 에 `add_header Cache-Control "no-cache";`
→ index.html 은 매번 "바뀌었나?" 확인. js·css 는 이름에 해시가 붙어 있으니 30일 캐시해도 안전(이름이 바뀌면 새 파일).
적용: `sudo cp deploy/wsl/boardspring-nginx.conf /etc/nginx/sites-available/boardspring && sudo nginx -t && sudo systemctl reload nginx`

**해결 (지금 내 브라우저):** 이미 저장된 예전 파일은 한 번 `Ctrl + F5`(강력 새로고침)로 버린다.

**실무 규칙:** `index.html` = 캐시 안 함 / 해시 붙은 `assets` = 오래 캐시. Vercel 은 기본으로 이렇게 해 준다.

## 16. 캐릭터 배너

모든 화면의 본문 맨 위에 인사말과 여우 캐릭터 배너가 나온다.

### 16-1. 파일

| 파일 | 하는 일 |
| --- | --- |
| `src/main/reactapp/public/mascot/*.webp` | 캐릭터 스티커 5장 (배경 투명, 각 12~16KB) |
| `src/components/Banner.jsx` | 시간대별 인사말 + 로그인한 이름 + 캐릭터 |
| `src/components/Layout.jsx` | `<main>` 안 맨 위에 `<Banner />` |
| `src/styles.css` 맨 아래 "배너" 구역 | 배경 그라데이션, 등장 애니메이션, 화면 크기별 캐릭터 수 |

### 16-2. 알아 둘 것

- **`public/` 폴더** 에 넣은 파일은 빌드할 때 이름 그대로 `dist/` 에 복사되고, `/mascot/wave.webp` 주소로 열린다.
  (`src/assets/` 에 넣고 `import` 하면 이름에 해시가 붙는다 — 둘 다 쓰이는 방식)
- **그림 준비:** 스티커 한 장(1024×1024)에서 캐릭터마다 잘라 내고, 테두리에서 배경색을 채우기(flood fill)로 지워 투명하게 만든 뒤 webp 로 줄였다 (PNG 100KB → webp 15KB).
- **화면 크기별:** PC 5마리 → 태블릿(≤1024px) 4마리 → 휴대폰(≤768px) 3마리, 글 아래 가운데. `img:nth-child(n + 4) { display: none }` = 4번째부터 숨김.
- **애니메이션:** 들어올 때 하나씩 통통 튀어 오름(`--i` 로 순서마다 90ms 늦게), 마우스를 올리면 살짝 점프.
  `animation-fill-mode: both` 로 두면 끝난 뒤에도 애니메이션 값이 남아 hover 움직임을 막아서 `backwards` 로 썼다.
  윈도우 "애니메이션 효과 끄기" 를 켠 사람에겐 `prefers-reduced-motion` 으로 끈다.
- **바꾸고 싶으면:** 그림은 `public/mascot/` 파일 교체, 문구는 `Banner.jsx` 의 `greeting()` 과 `banner-sub`.

---

# 6부. 공지사항을 관리자가 직접 바꾸기

## 17. 무엇이 바뀌었나

**전:** 공지 글이 `NoticePage.jsx` 코드에 박혀 있음 → 한 글자 고치려 해도 코드 수정 + 빌드 + 배포.
**후:** 공지를 DB(`notices` 테이블)에 저장 → **관리자가 화면에서** 작성·수정·삭제. 배포 필요 없음.

```txt
 누가          공지 보기          공지 작성·수정·삭제
 로그인 안 함   O                  X (버튼 안 보임, API 403)
 일반 회원      O                  X (버튼 안 보임, API 403)
 관리자         O                  O
```

### 17-1. 권한을 어떻게 나눴나 (핵심)

주소를 둘로 나눴다.

| 주소 | 하는 일 | 보안 규칙 (SecurityConfig) |
| --- | --- | --- |
| `GET /api/notices`, `GET /api/notices/{id}` | 목록·보기 | `permitAll` — 누구나 |
| `POST /api/admin/notices` | 작성 | `/api/admin/**` → `hasRole("ADMIN")` |
| `PUT /api/admin/notices/{id}` | 수정 | 〃 |
| `DELETE /api/admin/notices/{id}` | 삭제 | 〃 |

쓰기 주소를 `/api/admin/` 아래에 두었기 때문에, 3부에서 만든 **관리자 규칙 한 줄이 그대로 공지도 지켜 준다**. 새 보안 코드를 거의 안 썼다.

화면의 버튼 숨기기(`isAdmin()`)는 **보기 좋게 하는 것일 뿐**이다. 진짜 막는 건 서버다 — 일반 회원이 주소를 직접 쳐서 요청해도 403.

### 17-2. 파일

| 파일 | 하는 일 |
| --- | --- |
| `entity/Notice.java` | 공지 (제목, 내용, 마지막 작성 관리자, 작성일, 수정일) |
| `repository/NoticeRepository.java` | 최신순 목록 |
| `dto/NoticeRequest.java`, `NoticeResponse.java` | 요청 / 응답 모양 (record) |
| `service/NoticeService.java` | 제목·내용 빈칸 검사(400), 작성·수정·삭제 |
| `controller/NoticeController.java` | 위 표의 주소 5개 |
| `config/SecurityConfig.java` | `GET /api/notices/**` 누구나 허용 한 줄 |
| `pages/NoticePage.jsx` | `/notice` 공지 목록 (+관리자 "공지 작성" 버튼) |
| `pages/NoticeDetailPage.jsx` | `/notices/:id` 공지 보기 (+관리자 수정·삭제) |
| `pages/NoticeFormPage.jsx` | `/notices/new`, `/notices/:id/edit` 작성·수정 겸용 |
| `pages/PostListPage.jsx` | 고정돼 있던 공지 한 줄 → DB 공지를 맨 위에 고정 |
| `components/LinkifiedText.jsx` | 본문의 `https://...` 를 링크로 (HTML 을 그대로 넣지 않아 안전) |
| `deploy/wsl/sql/2026-12-17_notices.sql` | 테이블 생성 + 기존 공지 글 옮기기 |

### 17-3. 배포 순서 (회사 순서: SQL → API → 화면)

```powershell
wsl -d Ubuntu -u postgres -- psql -d boardspring -f /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/2026-12-17_notices.sql
.\deploy\wsl\build.ps1
wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/03-deploy.sh
.\deploy\wsl\vercel-deploy.ps1
```

SQL 을 먼저 넣는 이유: 새 API 가 켜지자마자 `notices` 테이블을 찾기 때문. (JPA `ddl-auto=update` 가 만들어 주기도 하지만, 회사처럼 **SQL 파일로 기록을 남기고** 기존 공지 옮기기까지 한 번에 하려고.)
이 SQL 은 여러 번 실행해도 안전하다 (`IF NOT EXISTS`, 비어 있을 때만 첫 공지 넣기).

### 17-4. 확인한 것 (11개 모두 통과)

| # | 요청 | 결과 |
| --- | --- | --- |
| 1 | 공지 목록, 로그인 없이 | 200 |
| 2 | 공지 작성, 로그인 없이 | 403 |
| 3 / 5 / 6 | 일반 회원이 작성 / 수정 / 삭제 | 403 |
| 4 | 관리자 작성 | 201 |
| 7 | 관리자 수정 | 200, 수정일 바뀜 |
| 8 | 제목 빈칸 | 400 "제목을 입력하세요." |
| 9 | 관리자 삭제 | 204 |
| 10 | 삭제된 공지 보기 | 400 "해당 공지가 존재하지 않습니다." |
| 11 | 게시글 목록 (기존 기능) | 200 |

### 17-5. 쓰는 법

관리자로 로그인 → 왼쪽 **📌 공지사항** → **✏️ 공지 작성**. 기존 공지는 제목 클릭 → **수정**.
공지는 게시글 목록 맨 위에 주황 배경으로 고정된다.

---

# 7부. 글쓰기 화면 다듬기

## 18. 공통 글쓰기 폼 (PostEditor)

글 작성 · 글 수정 · 공지 작성/수정 세 화면이 모양이 제각각이던 것을 **컴포넌트 하나**(`components/PostEditor.jsx`)로 합쳤다.
한 곳만 고치면 세 화면이 같이 바뀐다 — React 에서 컴포넌트를 나누는 가장 큰 이유.

### 18-1. 기능

| 기능 | 설명 |
| --- | --- |
| 큰 제목 칸 | 테두리 없이 크게, 아래 선만. 오른쪽에 `12 / 200` 글자 수 (180자 넘으면 주황) |
| 작성 / 미리보기 탭 | 미리보기는 실제 글 보기와 같은 모양 (줄바꿈, 링크) |
| 자동 높이 | 내용을 쓰는 만큼 칸이 늘어남 (스크롤바 없음) |
| `Ctrl + Enter` | 바로 등록. 휴대폰에서는 안내 문구 숨김 |
| 빈칸 방지 | 제목·내용이 비어 있으면 등록 버튼이 흐리게 꺼짐 |
| 중복 등록 방지 | 저장 중에는 버튼이 "등록 중..." 으로 바뀌고 다시 안 눌림 |
| 나가기 확인 | 쓰던 내용이 있는데 취소 → "작성 중인 내용이 사라집니다" / 새로고침·창 닫기 → 브라우저 확인 창 |
| 오류 표시 | 실패하면 alert 대신 폼 안에 빨간 상자로 (서버 메시지 그대로) |
| 로그인 안 함 | 글 작성 화면에 폼 대신 "로그인하러 가기" 버튼 |

등록하면 목록이 아니라 **방금 쓴 글**로 이동한다. 글 보기 화면에서도 본문의 `https://` 주소가 링크가 되도록 맞췄다 (미리보기와 같게).

### 18-2. 쓰는 법 (props)

```jsx
<PostEditor
  kicker="📋 자유게시판"      // 제목 위 작은 글씨
  heading="새 글 쓰기"
  initial={post}             // 수정일 때 원래 글 { title, content }
  submitLabel="등록"
  onSubmit={async (form) => { await apiFetch(...) }}   // 실패하면 throw → 폼에 오류 표시
  onCancel={() => navigate(-1)}
/>
```

수정 화면은 원래 글을 **다 불러온 뒤에** `PostEditor` 를 그린다. 그래야 처음 값으로 바로 채울 수 있다 (불러오기 전엔 "불러오는 중...").

### 18-3. 고친 파일

`components/PostEditor.jsx`(새로), `pages/PostCreatePage.jsx`, `pages/PostEditPage.jsx`, `pages/NoticeFormPage.jsx`, `pages/PostDetailPage.jsx`(링크), `styles.css` 맨 아래 "글쓰기 폼" 구역.
화면만 바뀌었으므로 반영은 `build.ps1` → `03-deploy.sh` → `vercel-deploy.ps1`.

---

# 8부. 포트폴리오 사이트로 만들기

## 19. 프로젝트 소개 페이지 + 체험 계정

면접관 같은 방문자가 **(1) 무엇을 만들었는지 읽고 (2) 바로 써 볼 수 있게** 두 가지를 더했다.

### 19-1. 방문자 동선

```txt
 처음 들어옴 (/)
   └ 배너: [🧭 프로젝트 소개] [🚀 체험 계정으로 둘러보기]   ← 로그인 전에만 보임
 /about 프로젝트 소개
   ├ 한 줄 소개 + [체험 계정으로 둘러보기] [게시판 보기] [GitHub]
   ├ 기술 스택 / 구조(요청이 지나가는 길) / 구현한 기능
   ├ 회사 서버 방식의 배포 순서
   └ 문제 해결 기록 (눌러서 펼침)
 /login
   └ 아래에 "체험 계정으로 둘러보기" 상자
```

소개 내용은 `pages/AboutPage.jsx` 위쪽 배열(`STACK`, `FLOW`, `FEATURES`, `OPS`, `TROUBLES`)만 고치면 바뀐다.

### 19-2. 체험 계정은 어떻게 동작하나

| 항목 | 내용 |
| --- | --- |
| 만들어지는 때 | API 가 켜질 때 `DemoAccountInitializer` 가 없으면 만듦 (이름 "체험 계정", 일반 회원, 승인됨) |
| 비밀번호 | 무작위 → **아무도 모름**. 그래서 일반 로그인으로는 못 들어감 |
| 로그인 | `POST /api/users/demo-login` → 체험 계정 토큰 발급 (버튼 하나) |
| 할 수 있는 것 | 글 쓰기, 자기 글 수정·삭제, 공지 읽기 |
| 못 하는 것 | 회원 관리, 공지 작성·수정·삭제 (모두 403) |
| 끄는 법 | ① 관리자 화면에서 체험 계정을 **거절** → 체험 로그인 403 (다시 승인하면 켜짐) ② 환경 변수 `DEMO_ENABLED=false` |

### 19-3. 장난 글 대비 — 관리자는 남의 글도 삭제

누구나 체험 계정으로 글을 쓸 수 있으므로, **관리자는 다른 사람 글을 삭제**할 수 있게 했다 (수정은 여전히 본인만).
서버(`PostService.deletePost`)가 토큰의 role 이 ADMIN 이면 주인 확인을 건너뛰고, 화면(글 보기)도 관리자에게 삭제 버튼을 보여 준다.

### 19-4. 확인한 것

| # | 요청 | 결과 |
| --- | --- | --- |
| 1 | 체험 로그인 | 200, role USER |
| 2 | 체험 계정 글쓰기 | 201 |
| 3 / 4 | 체험 계정 → 회원 관리 / 공지 작성 | 403 / 403 |
| 5 | 일반 회원이 남의 글 삭제 | 400 "본인 글만…" |
| 6 | 관리자가 남의 글 **수정** | 400 (수정은 본인만) |
| 7 | 관리자가 남의 글 삭제 | 200 |
| 8 | 체험 계정 거절 후 체험 로그인 | 403 "지금은 체험 계정을 사용할 수 없습니다." |
| 9 | 다시 승인 후 체험 로그인 | 200 |

화면: 소개 페이지 PC(1440)·휴대폰(375) 가로 스크롤 없음, 휴대폰에서 구조도는 세로 화살표, 로그인 화면 체험 버튼 → "체험 계정 님" 으로 들어가고 회원 관리 메뉴 없음.

### 19-5. 고친 파일

- 서버: `config/DemoAccountInitializer.java`(새로), `UserService.demoLogin()`, `UserController` `/demo-login`, `SecurityConfig`(demo-login 허용), `JwtUtil.getRole()`, `PostService.deletePost`(관리자 삭제)
- 화면: `pages/AboutPage.jsx`(새로), `components/DemoLoginButton.jsx`(새로), `LoginPage.jsx`, `Banner.jsx`(방문자 링크), `Layout.jsx`(🧭 프로젝트 소개 메뉴, 소개 페이지에선 배너 생략), `PostDetailPage.jsx`(관리자 삭제 버튼), `App.jsx`(/about), `styles.css` "프로젝트 소개" 구역
- DB 변경 없음 (체험 계정은 서버가 켜질 때 users 에 한 줄 추가)

반영: `build.ps1` → `03-deploy.sh` → `vercel-deploy.ps1` (API 도 바뀌었으므로 jar 까지 꼭 새로 빌드).

### 19-6. 포트폴리오로 쓰기 전에 생각할 것

- **서버가 노트북**: 노트북이 꺼지거나 재부팅되면 API 가 멈추고, 임시 터널 주소도 바뀐다. 지원서에 링크를 낼 기간에는 전원 연결 + 덮개 설정 + 재부팅 후 `vercel-deploy.ps1` 을 기억할 것. 오래 띄우려면 고정 터널(14장)이나 클라우드 서버를 검토.
- **커밋**: GitHub 링크를 걸므로, 비밀번호가 들어 있던 `application.properties` 값부터 정리하고 커밋하는 게 좋다 (11-8).

---

# 9부. 새어 나간 비밀 교체 (11-8 후속)

## 20. 무엇이 어디에 있었나

값은 보지 않고 **해시로만 비교**해서 확인했다.

| 비밀 | GitHub 기록 | 쓰는 곳 | 조치 |
| --- | --- | --- | --- |
| 로컬 MySQL 비밀번호 (root) | 있음 (예전 커밋 3개) + shelved.patch | 내 PC MySQL | **직접 변경** (20-2) |
| 로컬 JWT 키 | 있음 (예전 커밋 2개) | 로컬 실행 | 새 무작위 키로 교체 (완료) |
| `application.properties` JWT 키 | 있음 (지금 값) | 프로필 없이 실행 (Dockerfile 서버 포함) | 파일에서 삭제 → 환경 변수 `JWT_SECRET` (완료) |
| `application.properties` DB 비밀번호 | 비어 있음 (H2 메모리) | — | 할 것 없음 |
| WSL 서버 DB 비밀번호·JWT 키 | 없음 (`/etc/boardspring`) | WSL 서버 | 안 새었음 |

### 20-1. 바뀐 코드

- `application.properties`: `jwt.secret=${JWT_SECRET:}` — 값은 저장소에 없다.
- `JwtUtil.init()`:
  - `JWT_SECRET` 이 **없으면** 켜질 때마다 **무작위 키**를 만든다 (로그에 경고). 안전하지만 재시작하면 로그인이 풀린다.
  - 32바이트보다 **짧으면** 서버가 시작을 거부한다 (약한 키 방지).
- 확인: 환경 변수 없이 로컬 실행 → 경고 로그 + 체험 로그인 토큰으로 글쓰기 201. WSL 은 경고 없이 기존 `JWT_SECRET` 사용.

**Dockerfile 로 띄우는 서버가 있다면** 그 서버의 환경 변수에 `JWT_SECRET`(영문 32자 이상 무작위)을 꼭 넣는다. 안 넣으면 재시작할 때마다 모든 사용자가 로그아웃된다.
무작위 키 만들기: `openssl rand -base64 48`

### 20-2. 로컬 MySQL 비밀번호 바꾸기 (직접)

1. MySQL 접속 (지금 비밀번호 입력):
   ```powershell
   & "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p
   ```
2. 새 비밀번호로 변경 (따옴표 안을 새 비밀번호로):
   ```sql
   ALTER USER 'root'@'localhost' IDENTIFIED BY '새 비밀번호';
   ```
3. `src/main/resources/application-local.properties` 의 `spring.datasource.password=` 를 새 비밀번호로 고친다 (이 파일은 .gitignore 라 커밋되지 않음).
4. 같은 비밀번호를 다른 사이트·서비스에도 쓰고 있었다면 그곳도 바꾼다.

### 20-3. git 기록은?

예전 커밋 안의 값은 그대로 남는다. 기록에서 지우려면 `git filter-repo` 로 **기록을 다시 쓰고 강제 push** 해야 해서 위험하고 번거롭다.
실무에서도 먼저 하는 일은 **값을 바꿔서 새어 나간 값을 쓸모없게 만드는 것**이다. 위 교체가 끝나면 기록 속 값은 더 이상 아무것도 열지 못한다.

---

# 10부. 관리자 전용 파일함

## 21. 관리자만 올리고 받는 파일 보관함

메뉴: 관리자로 로그인 → 왼쪽 **관리자 › 🗂️ 파일함** (`/admin/files`).
일반 회원·체험 계정·방문자에게는 메뉴가 안 보이고, 주소를 직접 쳐도 "관리자만 볼 수 있는 페이지", API 는 403.

### 21-1. 구조

```txt
 브라우저 ──(토큰)──▶ nginx /api/admin/files (51MB 까지 허용)
                      └▶ Spring  /api/admin/** = ADMIN 만 (SecurityConfig)
                           ├ 파일 정보 → PostgreSQL admin_files 표
                           └ 파일 내용 → /var/lib/boardspring/files/<UUID>   (magnoria 만, 700)
```

| 결정 | 이유 |
| --- | --- |
| 디스크에는 **무작위 이름(UUID)** | 사용자가 정한 이름(`../../etc/x`)을 경로에 쓰면 서버 아무 곳에나 파일을 쓸 수 있음 |
| 저장 폴더는 nginx 웹 폴더 **밖** | nginx 가 직접 내보내면 관리자 확인 없이 받을 수 있음 → 반드시 API 를 거치게 |
| 받기는 항상 `attachment` + `octet-stream` | 올린 html·svg 가 브라우저에서 "열려" 스크립트가 실행되는 것(XSS) 방지 |
| 화면의 받기 버튼은 `fetch` + 토큰 → blob | `<a href>` 로는 토큰(Authorization)을 붙일 수 없음 |
| 업로드는 `XMLHttpRequest` | fetch 는 올리는 진행률(%)을 알려 주지 않음 |
| 한 파일 50MB | Spring `max-file-size=50MB`, nginx 는 이 경로만 `51m` (나머지 API 는 10m 유지) |
| DB 저장이 실패하면 디스크 파일도 지움 | 주인 없는 파일이 쌓이지 않게 |

### 21-2. API

| 요청 | 설명 | 결과 |
| --- | --- | --- |
| `GET /api/admin/files` | 목록 (최근 것부터) | 200 |
| `POST /api/admin/files` | multipart: `file`, `memo`(선택) | 201 |
| `GET /api/admin/files/{id}/download` | 내려받기 (한글 이름 유지) | 200 |
| `DELETE /api/admin/files/{id}` | DB 와 디스크 둘 다 삭제 | 204 |

### 21-3. 서버에 반영한 순서 (회사 순서)

1. **SQL**: `sql/2026-12-17_admin_files.sql` (admin_files 표)
   ```powershell
   wsl -d Ubuntu -u postgres -- psql -d boardspring -f /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/2026-12-17_admin_files.sql
   ```
2. **서버 준비** (한 번만): `05-files-setup.sh` — 저장 폴더 만들기, nginx 설정(업로드 51m) 재설치, 백업 스크립트 재설치
   ```powershell
   wsl -d Ubuntu -u root -- bash /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/05-files-setup.sh
   ```
3. `build.ps1` → `03-deploy.sh` → `vercel-deploy.ps1`

### 21-4. 백업

매일 03:00 백업이 이제 **DB + 파일 폴더**를 함께 저장한다 (`/var/backups/boardspring-postgres/files_<날짜>.tar.gz`, 14일 보관).
DB 에는 파일 "정보"만 있으므로, 둘 중 하나만 있으면 복구가 안 된다.
파일이 많아지면 백업도 커지므로 `du -sh /var/backups/boardspring-postgres` 로 가끔 확인.

### 21-5. 확인한 것 (임시 계정 `@example.test`, 끝나고 삭제)

| # | 요청 | 결과 |
| --- | --- | --- |
| 1~3 | 로그인 안 함 / 일반 회원 / 체험 계정 → 목록 | 403 / 403 / 403 |
| 4 | 일반 회원 → 올리기 | 403 |
| 5 | 관리자 → 올리기 (한글 이름 + 메모) | 201 |
| 6 / 7 | 일반 회원 → 받기 / 체험 계정 → 삭제 | 403 / 403 |
| 8 | 관리자 → 받기 | 200, 내용 같음, attachment + octet-stream |
| 9 | 디스크 저장 이름 | UUID, 주인 magnoria |
| 10 | 파일 이름 `../../etc/evil.txt` | `evil.txt` 로 저장, /etc 에 아무것도 안 생김 |
| 11 | 빈 파일 | 400 "올릴 파일을 선택하세요." |
| 12 | 50.5MB 파일 | 413 "파일이 너무 큽니다…" |
| 13 | 관리자 → 삭제 | 204, 디스크 파일도 사라짐 |
| 14 | 웹 주소로 저장 폴더 접근 | index.html 만 나옴 (파일 내용 안 보임) |

화면: 관리자 — 끌어다 놓기·메모·진행률·받기·삭제, 휴대폰(375) 가로 스크롤 없음.
체험 계정 — 메뉴 없음, 주소로 들어가면 안내 문구, 브라우저에서 role 을 ADMIN 으로 **위조해도 API 403** (토큰 안의 role 은 서버 키로 서명돼 있어 바꿀 수 없음).

### 21-6. 고친 파일

- 서버: `entity/AdminFile`, `repository/AdminFileRepository`, `dto/AdminFileResponse`, `service/AdminFileService`, `controller/AdminFileController` (모두 새로), `GlobalExceptionHandler`(413), `application*.properties`(50MB, `files.dir`)
- 화면: `pages/AdminFilesPage.jsx`(새로), `App.jsx`(/admin/files), `Layout.jsx`(🗂️ 파일함 메뉴), `styles.css` "관리자 파일함" 구역
- 서버 설정: `05-files-setup.sh`(새로), `boardspring-nginx.conf`, `boardspring-db-backup.sh`, `sql/2026-12-17_admin_files.sql`
- 로컬 실행 때 파일은 프로젝트의 `uploads/` 에 저장 (`.gitignore`)

### 21-7. Vercel 을 거친 크기별 시험 (2026-12-17)

`https://boardspring-wsl.vercel.app` → Vercel → Cloudflare 터널 → WSL 경로로 임시 관리자 계정을 써서 시험했다.

| 크기 | 올리기 | 받기 (내용 같음) |
| --- | --- | --- |
| 1 / 4 / 4.4 / 5 / 10MB | 201 (1초 안쪽) | 200 |
| 30MB | 201 (2초) | 200 — 한 번은 **869초** 걸림 (터널이 일시적으로 느려졌던 것으로 보임) |
| 49MB | 201 (4.6초) | 200 (2.9초) |

→ Vercel 경로에서도 지금 상한(50MB)까지는 문제없다. 그보다 크게 하려면 **Cloudflare 무료 터널의 요청당 약 100MB 제한** 때문에 한 번에는 못 보내고, 나눠 올리기(분할 업로드)가 필요하다.

### 21-8. 1GB 까지 — 나눠 올리기 + 짧게 쓰는 받기 주소

21-7 의 결론(터널은 요청당 약 100MB)에 따라, 큰 파일은 **20MB 조각**으로 나눠 보낸다. 한 파일 최대 **1GB** (`files.max-size`).

```txt
 화면                                   서버 (ChunkUploadService)
 ① POST /api/admin/files/uploads        이름·크기 확인, 디스크 여유 확인(올린 뒤 1GB 남게)
    {name,size,memo} ─────────────▶     .uploading/<uploadId> 빈 임시 파일 → {uploadId, chunkSize, totalChunks}
 ② PUT  .../uploads/{id}/chunks/{n}     n × 20MB 위치에 그대로 씀 (예상 크기와 다르면 400)
    조각 바이트 ×N (실패하면 3번까지 재시도, 같은 조각을 다시 보내도 안전)
 ③ POST .../uploads/{id}/complete       조각이 다 왔는지·크기 확인 → 정식 폴더로 이름만 바꿔 옮김 → DB 기록
 취소: DELETE .../uploads/{id}          임시 파일 삭제
```

- 올리던 정보는 **메모리에만** 둔다 → API 를 재시작하면 올리던 것은 처음부터 (재시작 때 `.uploading` 청소). 6시간 넘게 멈춘 업로드는 1시간마다 청소.
- 화면: 전체 진행률, 속도·남은 시간, **취소** 버튼, 올리는 중 창을 닫으면 경고.
- 다른 관리자가 시작한 업로드에는 조각을 보낼 수 없음 (uploadId + 관리자 id 둘 다 맞아야 함).

**받기**: `fetch` 로 1GB 를 받으면 브라우저 메모리에 통째로 올라간다. 그래서
1. 화면이 `POST /api/admin/files/{id}/download-link` (관리자만) → 서버가 **5분 동안만 쓸 수 있는 무작위 주소**(256비트)를 만들어 줌
2. 브라우저가 `GET /api/files/download/<무작위값>` 으로 **직접** 내려받음 (진행률·이어받기는 브라우저가 처리, Range 206 지원)
3. 주소 자체가 열쇠이므로 nginx 에서 이 경로는 `access_log off`, 응답에 `Referrer-Policy: no-referrer`

nginx: `/api/files/download/` 는 `proxy_buffering off` — 1GB 를 nginx 임시 파일에 쌓지 않고 바로 흘려보냄.

#### 시험 (임시 계정, 끝나고 삭제)

| # | 내용 | 결과 |
| --- | --- | --- |
| 1~2 | 일반 회원 / 체험 계정 → 업로드 시작 | 403 / 403 |
| 3 | 1GB + 1바이트로 시작 | 400 "파일이 너무 큽니다. 1024MB 이하만…" |
| 4 | 일반 회원 → 조각 보내기 | 403 |
| 5 | 다른 관리자의 uploadId 로 조각 | 400 "업로드 정보가 없습니다…" |
| 6 / 7 | 크기가 모자란 조각 / 다 오기 전에 완료 | 400 / 400 |
| 8 | **1GB 나눠 올리기** (52조각, 같은 조각 재전송 포함), localhost | 201, 4초 |
| 9 / 10 | 일반 회원 → 받기 주소 / 지어낸 받기 주소 | 403 / 400 |
| 11 | 1GB 받기 → SHA-256 같음 | 200, 5초 |
| 12 | 이어받기 `Range: bytes=0-99` | 206 |
| 13 | 올리다 취소 | 임시 조각 파일 삭제됨 |
| 화면 | 45MB(3조각) 올리기 → 받은 내용 해시 같음 | 통과 |
| Vercel | **300MB** 를 Vercel → 터널 경유로 나눠 올리기(15조각) / 받기 → 해시 같음 | 올리기 20초(14.7MB/s), 받기 15초 |

→ 인터넷 경유 1GB 는 이 PC 기준 올리기 1분 남짓 예상. 실제로는 **올리는 사람의 인터넷 업로드 속도**가 좌우한다.
Vercel 을 지나는 데이터는 무료 요금제 월 전송량(약 100GB)에 포함되므로, 큰 파일을 자주 주고받을 때는 노트북에서 `http://localhost/admin/files` 를 쓰는 게 좋다.

---

# 11부. 다른 기기에서 작업하기 (Remote Control)

## 22. 원격으로 고치고 배포까지

Claude 데스크톱 앱에서 이 작업 세션에 **Remote Control** 을 켜 두었다 (2026-12-17).
다른 노트북·휴대폰에서 같은 계정으로 **claude.ai/code** (또는 Claude 앱) → 이 세션을 열고 말로 시키면,
실제 작업(코드 수정·빌드·WSL 배포·Vercel 배포)은 **이 노트북**에서 일어난다.

조건: 이 노트북이 켜져 있고(전원 연결, 덮개 닫아도 됨 — 전원 설정 완료), Claude 앱이 실행 중이어야 한다.

### 22-1. 한 번에 배포: `deploy-all.ps1`

```powershell
.\deploy\wsl\deploy-all.ps1              # 빌드 → WSL(03-deploy.sh) → Vercel(vercel-deploy.ps1)
.\deploy\wsl\deploy-all.ps1 -SkipVercel  # WSL 까지만
```

- DB 를 바꾸는 배포는 **먼저 SQL**(`sql/*.sql`)을 실행한 뒤 이 스크립트 (회사 순서: SQL → API → 화면).
- 이제 Claude 가 이 PC 에서 `vercel-deploy.ps1` 을 직접 실행할 수 있다 (2026-12-17 시험 배포 성공).
  Vercel CLI 는 이 PC 에 로그인된 계정(`npx vercel login`)을 그대로 쓴다. 로그인이 풀리면 노트북 앞에서 한 번 다시 로그인.
- 배포 대상은 언제나 연습용 `boardspring-wsl` (배포 폴더의 `.vercel/project.json`). 운영 `boardspring` 은 GitHub master 자동 배포라 건드리지 않는다.

### 22-2. 원격에서 하면 안 되는 것 / 할 수 없는 것

- 노트북 재부팅 후 WSL 은 자동으로 켜지지 않는다 → `vercel-deploy.ps1`(또는 deploy-all)을 한 번 실행하면 WSL·터널이 켜지고 새 터널 주소로 Vercel 이 갱신된다.
- 노트북이 잠들었거나 Claude 앱이 꺼져 있으면 원격 연결 자체가 안 된다.
- 화면을 직접 보며 조작하려면 Remote Control 이 아니라 원격 데스크톱(Chrome 원격 데스크톱 등)이 필요하다.
- 끄기: 세션에서 "리모트 컨트롤 꺼줘", 또는 앱의 이 세션 Remote Control 스위치.

---

# 12부. 댓글과 활동 기록

## 23. 댓글

| 누가 | 읽기 | 쓰기 | 수정 | 삭제 |
| --- | --- | --- | --- | --- |
| 로그인 안 함 | O | X (403) | X | X |
| 회원·체험 계정 | O | O | 본인 것만 | 본인 것만 |
| 관리자 | O | O | 본인 것만 | **모두** (장난 댓글 정리) |

- 한 댓글은 1000자까지, 빈 댓글은 400. 글 보기 화면 아래에 목록과 입력 칸이 있다 (`Ctrl + Enter` 로 바로 등록).
- 게시글 목록의 제목 옆에 `[3]` 처럼 댓글 수가 보인다.
- **글을 지우면 댓글도 같이 지워진다.** DB 에 `ON DELETE CASCADE` 를 걸었고, 로컬 H2 처럼 그게 없는 DB 를 위해 코드(`PostService.deletePost`)에서도 댓글을 먼저 지운다.
- 관리자 여부는 화면이 보낸 값이 아니라 **토큰 안의 권한(ROLE_ADMIN)** 으로 판단한다.

| 요청 | 설명 |
| --- | --- |
| `GET /api/posts/{postId}/comments` | 목록 (누구나) |
| `POST /api/posts/{postId}/comments` | 쓰기 `{ "content": "..." }` → 201 |
| `PUT /api/comments/{id}` | 수정 (본인) |
| `DELETE /api/comments/{id}` | 삭제 (본인·관리자) → 204 |

## 24. 활동 기록 (회원 활동 / 관리자 활동)

메뉴: 관리자 › **📜 활동 기록** (`/admin/activity`). API `GET /api/admin/activity` 는 `/api/admin/**` 라서 관리자만 (그 밖엔 403).

### 24-1. 무엇을 남기나

| 분류 | 기록되는 일 |
| --- | --- |
| 👤 회원 활동 (USER) | 가입 신청, 로그인, **로그인 실패**(없는 이메일·비밀번호 틀림·승인 대기·거절), 체험 로그인, 글 작성·수정·삭제, 댓글 작성·수정·삭제 |
| 🛡️ 관리자 활동 (ADMIN) | 회원 승인·거절, 공지 작성·수정·삭제, **남의** 글·댓글 삭제, 파일 올리기·받기·삭제 |

한 줄에: 시각, 누가(이름·id), 무엇을, 대상(글·댓글·회원·공지·파일 번호), 내용(제목·댓글 앞부분 등), IP.
화면에서 종류·이름으로 찾을 수 있고 30건씩 나눠 보인다.

### 24-2. 설계에서 정한 것

| 결정 | 이유 |
| --- | --- |
| 표 하나(`activity_logs`)에 `category` 로 나눔 | 보는 화면·보관 규칙이 같으므로 |
| 이름을 기록에 **복사** (users 와 FK 없음) | 나중에 이름이 바뀌거나 회원이 지워져도 기록은 그때 그대로 |
| 기록은 **별도 트랜잭션**(`REQUIRES_NEW`)으로 저장 | 로그인 실패처럼 본 작업이 오류로 끝나도 기록은 남고, 기록 저장이 실패해도 글쓰기 같은 본 작업은 망가지지 않게 |
| 비밀번호는 절대 기록 안 함 | 시험에서 기록 전체에 비밀번호 문자열이 없는지 확인 |
| 180일 지나면 자동 삭제 (매일 03:30) | 기록이 끝없이 쌓이지 않게. 기간은 `activity.retention-days` |
| IP 는 "참고용" | `X-Forwarded-For` 의 첫 값. 요청하는 쪽이 꾸며 넣을 수 있는 머리글이라 증거로 쓰면 안 됨 |
| 기록 보기 자체는 기록 안 함 | 관리자가 볼 때마다 기록이 늘어나는 잡음 방지 |

### 24-3. 서버에 반영한 순서 (SQL → API → 화면)

```powershell
wsl.exe -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/2026-12-18_comments_activity_logs.sql"
.\deploy\wsl\deploy-all.ps1
```

### 24-4. 확인한 것 (임시 계정 `@example.test`, 끝나고 모두 삭제)

| # | 내용 | 결과 |
| --- | --- | --- |
| 1~3 | 로그인 없이 댓글 목록 / 쓰기 | 200 / 403 |
| 4~6 | 회원1·회원2·체험 계정 댓글 쓰기 | 201 |
| 7~8 | 남의 댓글 수정 / 삭제 | 400 / 400 |
| 9~10 | 본인 수정 / 관리자가 남의 댓글 수정 | 200 / 400 |
| 11~13 | 빈 댓글 / 1001자 / 없는 글 | 400 |
| 14 | 목록의 댓글 수 | 3 |
| 15~16 | 관리자가 남의 댓글 삭제 / 체험 계정 본인 삭제 | 204 / 204 |
| 17~18 | 댓글 달린 글 삭제 → 댓글도 0개 | 통과 |
| 19 | 비로그인·회원·체험 계정 → 활동 기록 | 403 |
| 20 | 없는 분류 `category=XX` | 400 |
| 21~22 | 관리자 승인, 공지 작성·삭제 | 기록됨 |
| 23 | 회원 활동 9종류 모두 기록 | 통과 |
| 24 | 기록 어디에도 비밀번호 없음 | 통과 |
| 25~26 | 관리자가 남의 댓글 삭제 → **관리자 활동** 으로만 기록 | 통과 |
| 27~29 | 종류 필터 / 이름 필터 / 이름에 `%` 넣어도 전체가 안 나옴 | 통과 |

화면: 댓글 쓰기·수정·삭제 버튼(본인·관리자에게만), 활동 기록 1024px·휴대폰 375px 가로 스크롤 없음. Vercel 주소에서도 새 화면 + 비로그인 403 확인.

**표가 넘친 일:** 활동 기록 표가 오른쪽으로 넘쳤다. 원인은 기존 `.card-table td:not(.title-cell) { white-space: nowrap }` 이 새 규칙 `.activity-table td` 보다 **선택자 점수가 높아서** 이긴 것. `.card-table.activity-table td` 로 점수를 올려 해결. CSS 가 안 먹으면 개발자 도구에서 그 요소의 "적용된 규칙"을 보고 무엇이 이기는지 확인한다.

### 24-5. 고친 파일

- SQL: `sql/2026-12-18_comments_activity_logs.sql`
- 서버(새로): `entity/Comment`, `entity/ActivityLog`, `repository/CommentRepository`, `repository/ActivityLogRepository`, `dto/CommentRequest`, `dto/CommentResponse`, `dto/ActivityLogResponse`, `service/CommentService`, `service/ActivityLogService`, `controller/CommentController`, `controller/AdminActivityController`
- 서버(기록 추가): `PostService`(댓글 같이 삭제, 목록 댓글 수), `UserService`, `AdminService`, `NoticeService`·`NoticeController`, `AdminFileController`, `AdminFileService.nameOf`, `dto/PostResponse`(commentCount)
- 화면: `components/CommentSection.jsx`(새로), `pages/AdminActivityPage.jsx`(새로), `PostDetailPage.jsx`, `PostListPage.jsx`, `App.jsx`, `Layout.jsx`, `styles.css` "댓글"·"활동 기록" 구역

---

# 13부. 반응 버튼과 인기글

## 25. 반응 버튼 (👍 ❤️ 😂 😮 😢)

글 보기 화면 본문 아래에 반응 버튼 다섯 개가 있다.

| 누가 | 보기 | 누르기 |
| --- | --- | --- |
| 로그인 안 함 | O (개수만) | X (403, 화면에는 "로그인하면 반응을 남길 수 있습니다") |
| 회원·체험 계정·관리자 | O (내 반응은 초록 테두리) | O |

- **한 사람은 글 하나에 반응 하나.** 다른 반응을 누르면 바뀌고, 내 반응을 다시 누르면 취소된다.
- 게시글 목록 제목 옆에 `❤️3` 처럼 반응 수가 보인다. 한 쪽 10개 글의 반응 수는 **쿼리 한 번**(`group by post_id`)으로 센다.
- 글을 지우면 반응도 같이 지워진다 (DB `ON DELETE CASCADE` + 코드에서도 먼저 삭제, 댓글과 같은 방식).
- 반응은 활동 기록에 남기지 않는다. 누를 때마다 쌓이면 기록이 잡음으로 가득 차기 때문.

| 요청 | 설명 |
| --- | --- |
| `GET /api/posts/{postId}/reactions` | 종류별 개수 + 내 반응(`mine`, 토큰이 있을 때만) |
| `PUT /api/posts/{postId}/reactions` | 남기기·바꾸기 `{ "type": "LIKE" }` (LIKE·LOVE·LAUGH·WOW·SAD) |
| `DELETE /api/posts/{postId}/reactions` | 취소 (없어도 오류 없음) |
| `GET /api/posts/popular?days=7&limit=5` | 인기글 (누구나). days 1~30, limit 1~10 로 잘라 씀 |

### 25-1. "하나만" 을 지키는 방법 (설명할 거리)

| 겹 | 무엇 | 막는 것 |
| --- | --- | --- |
| 1 | 코드: 먼저 내 반응을 찾아보고, 있으면 종류만 바꿈 | 평소의 두 번째 줄 |
| 2 | DB: `UNIQUE (post_id, user_id)` | 코드가 놓친 경우 전부 (아래 동시 클릭) |
| 3 | DB: `CHECK (type IN (...))` | 화면·API 를 거치지 않고 DB 에 직접 넣는 잘못된 값 |

**동시 클릭 문제:** 같은 사람이 버튼을 아주 빠르게 두 번 누르면 두 요청이 거의 동시에 "아직 반응 없음" 을 보고 둘 다 새 줄을 넣으려 한다. 코드만으로는 막을 수 없고, 늦은 쪽은 DB 의 UNIQUE 에 막혀 오류가 난다. 그래서 `ReactionService.react` 는 그 오류(`DataIntegrityViolationException`)를 받으면 **한 번 더** 시도한다. 그때는 줄이 이미 있으므로 "바꾸기" 가 되어 정상으로 끝난다.
시험에서 같은 사람이 동시에 20번 눌러도 20번 모두 200 이었고 DB 에는 그 사람 줄이 1개만 남았다.

## 26. 인기글

게시판 맨 위 "🔥 인기글" 상자: **최근 7일 동안 반응을 많이 받은 글 5개**. 반응이 하나도 없으면 상자를 숨긴다.

- 순서: 7일 안의 반응 수가 많은 순, 같으면 최근에 반응을 받은 글 먼저 (`order by count desc, max(id) desc`).
- 7일 계산은 반응을 누른 시각(`created_at`) 기준. 반응을 다른 종류로 바꾸면 시각도 새로 바뀐다.
- `posts` 표에는 작성 시각 칸이 없어서 "최근 글" 이 아니라 "최근 반응" 으로 정했다.
- 시각으로 거르고 글별로 세므로 인덱스 `(created_at, post_id)` 를 걸었다.

### 26-1. 서버에 반영한 순서

```powershell
wsl.exe -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/2026-12-18_post_reactions.sql"
.\deploy\wsl\deploy-all.ps1
```

### 26-2. 확인한 것 (임시 계정 `@example.test`, 끝나고 모두 삭제)

| # | 내용 | 결과 |
| --- | --- | --- |
| 1~2 | 로그인 없이 보기 / 누르기 | 200 (모두 0) / 403 |
| 3~5 | 👍 누른 뒤 ❤️ 누르기 → 합계 그대로 1, DB 줄 1개 | 통과 |
| 6~7 | 다른 회원 반응 추가, 토큰 있으면 `mine` 표시·없으면 null | 통과 |
| 8~10 | 없는 종류 / 종류 없음 / 없는 글 | 400 |
| 11~13 | 취소, 두 번 취소, 로그인 없이 취소 | 200 / 200 / 403 |
| 14~15 | 같은 사람이 동시에 20번 누르기 | 모두 200, DB 줄 1개 |
| 16~17 | DB 에 직접 두 번째 줄 / 없는 종류 넣기 | UNIQUE·CHECK 가 막음 |
| 18~21 | 인기글 순서, limit, 이상한 값, 8일 지난 반응은 빠짐 | 통과 |
| 22 | 목록의 반응 수 | 통과 |
| 23~25 | 반응 달린 글 삭제(관리자·본인) → 반응 0개 | 통과 |

화면: 내 반응 강조·바꾸기·취소, 로그인 안 했을 때 안내, 휴대폰 375px 가로 스크롤 없음(버튼은 이모지와 숫자만), 긴 제목은 인기글에서 "…" 로 자름. Vercel 주소에서도 인기글 200, 비로그인 반응 403 확인.

### 26-3. 고친 파일

- SQL: `sql/2026-12-18_post_reactions.sql`
- 서버(새로): `entity/ReactionType`, `entity/PostReaction`, `repository/PostReactionRepository`, `dto/ReactionRequest`, `dto/ReactionSummary`, `dto/PopularPostResponse`, `service/ReactionService`, `controller/ReactionController`
- 서버(고침): `PostService`(목록 반응 수, 글 삭제 때 반응도 삭제), `dto/PostResponse`(reactionCount)
- 화면: `components/ReactionBar.jsx`(새로), `components/PopularPosts.jsx`(새로), `PostDetailPage.jsx`, `PostListPage.jsx`, `styles.css` "반응 버튼·인기글" 구역

## 27. 브라우저 탭 이름과 아이콘

- 탭 이름: `reactapp`(Vite 기본값) → **`magnoria`** (`src/main/reactapp/index.html` 의 `<title>`, `lang="ko"` 도 같이)
- 탭 아이콘: Vite·React 번개 그림(`public/favicon.svg`, 지움) → 배너의 손 흔드는 여우(`public/mascot/wave.webp`) 머리 부분을 잘라 만든 **`public/favicon.png`** (64×64, 2KB). 휴대폰 홈 화면 아이콘(`apple-touch-icon`)도 같은 그림.
- 새 아이콘이 바로 안 보이면 브라우저가 예전 아이콘을 기억하고 있는 것이다. 새 탭으로 열거나 `Ctrl + F5`.

### 27-1. 이때 생긴 일: Vercel 로그인이 풀림

`vercel-deploy.ps1` 이 `No existing credentials found` 로 멈췄다. 이 PC 의 Vercel 로그인 파일(`%APPDATA%\com.vercel.cli\Data\auth.json`)이 없어져 있었다 (15분 전 배포는 됐음).

- 이번에는 Claude 가 Vercel 연결 도구로 대신 배포했다. 바뀌지 않은 파일(js·css·여우 그림)은 Vercel 에 이미 있으므로 지문(SHA1)으로 가리키고, 새 `favicon.png` 만 올렸다. 올릴 때 지문이 맞는지 Vercel 이 확인한다.
- 확인: Vercel 주소의 `<title>` 이 magnoria, `favicon.png` 지문이 PC 파일과 같음, `/api/posts` 200.
- **다시 스크립트로 배포하려면 한 번 로그인이 필요하다:**

```powershell
npx vercel@latest login
```

---

# 14부. 서버 상태 페이지

## 28. 관리자 화면에서 WSL 서버를 한눈에

관리자 메뉴 **🩺 서버 상태** (`/admin/status`). 30초마다 저절로 새로 고치고, `🔄 지금 확인` 으로 바로 다시 볼 수 있다. 맨 위 띠가 전체 판정(🟢 정상 / 🟡 주의 / 🔴 문제)이다.

| 칸 | 보여 주는 것 | 🟡 주의 / 🔴 문제 기준 |
| --- | --- | --- |
| 🚀 API | 응답 시간(브라우저→서버→브라우저), 켜진 시각·켜진 지, 메모리, Java·설정(prod) | 응답이 없으면 🔴 (마지막 값은 흐리게 남김) |
| 🐘 DB | `SELECT 1` 걸린 시간, PostgreSQL 버전, DB 크기 | 1초 넘으면 🟡, 연결 실패 🔴 |
| 💽 디스크 | 파일함 폴더(`/var/lib/boardspring/files`)가 있는 디스크의 남은 양·사용률 | 남은 양 10% 미만 🟡, 3% 미만 🔴 |
| 💾 DB 백업 | 마지막 백업 시각·결과, 다음 백업 시각 | 26시간 넘게 안 함·timer 꺼짐 🟡, 실패 🔴 |
| ⚙️ 서비스 | Spring API, PostgreSQL(`postgresql@18-main`), nginx, Cloudflare 터널 | `active` 가 아니면 🔴 |

| 요청 | 설명 |
| --- | --- |
| `GET /api/admin/status` | 위 값 전부 (관리자만, 다른 사람은 403). 캐시하지 않음(`no-store`), 활동 기록에도 남기지 않음 |

### 28-1. 어떻게 읽나 (설명할 거리)

- **서비스·백업은 `systemctl show` 로 읽는다.** 읽기 전용 명령이라 root 가 아닌 `magnoria`(API 실행 계정)로도 된다. 유닛 이름은 설정(`status.units`)에 적힌 고정 값만 넘기고, 사용자 입력은 명령에 들어가지 않는다.
- **백업 폴더는 직접 보지 않는다.** `/var/backups/boardspring-postgres` 는 `postgres` 만 열 수 있다(700). API 에 권한을 더 주는 대신, systemd 에게 "백업 서비스가 언제 끝났고 성공했는지(`ExecMainExitTimestamp`, `Result`)", "timer 가 다음에 언제 깨우는지(`NextElapseUSecRealtime`)" 를 묻는다. 서버 설정은 하나도 바꾸지 않았다.
- `postgresql.service` 는 껍데기라 늘 `exited` 로 보인다. 실제 DB 는 `postgresql@18-main.service` 라서 그것을 본다.
- 디스크 사용률은 `df` 의 Use% 와 같은 계산: `사용 / (사용 + 남은 양)`. 리눅스는 root 몫으로 약 5% 를 남겨 두므로 "전체 − 남은 양" 으로 계산하면 5% 넘게 부풀려진다 (처음 만들 때 5.6% 로 나왔다가 고침 → 0.6%).
- 윈도우에서 로컬로 돌리면 `systemctl` 이 없어서 서비스·백업 칸은 ⚪ 확인 불가로 나온다 (전체 판정에서는 뺌).

### 28-2. 확인한 것 (임시 관리자·회원 `@example.test`, 끝나고 삭제)

| # | 내용 | 결과 |
| --- | --- | --- |
| 1\~2 | 로그인 없이 / 일반 회원 | 403 / 403 |
| 3 | 관리자, `Cache-Control: no-store` | 200 |
| 4\~7 | 전체 OK, API(prod·메모리), DB(PostgreSQL 18.7·크기), 디스크 | 통과 |
| 8 | 백업 시각이 `systemctl` 값과 같음 (12-18 03:00:46 성공, 다음 12-19 03:00) | 통과 |
| 9\~10 | 서비스 4개 active, API 시작 시각 = 방금 배포 시각 | 통과 |
| 11 | 상태 보기는 활동 기록에 안 남음 | 통과 |

화면: 정상 화면, API 가 응답하지 않을 때(🔴·흐리게·안내 문장) → 다시 살아나면 🟢, 휴대폰 375px 가로 스크롤 없음.

### 28-3. 고친 파일

- 서버(새로): `dto/ServerStatusResponse`, `service/ServerStatusService`, `controller/AdminStatusController`
- 화면: `pages/AdminStatusPage.jsx`(새로), `App.jsx`(경로), `components/Layout.jsx`(관리자 메뉴), `styles.css` "관리자: 서버 상태" 구역
- SQL·서버 설정 변경 없음 (`deploy-all.ps1 -SkipVercel` 만)

### 29. Refresh 토큰 갱신 실패 조사 및 해결 (2026-12-19)

- 최초 브라우저 검사에서 refresh 쿠키는 생성됐지만 만료 access token 갱신이 실패했다.
- 원인 1: `RefreshTokenService.issue()` 는 `UUID.secret` 형식으로 발급하면서 `rotate()` 는 서명 JWT로 파싱했다. 발급값을 서명된 refresh JWT 전체로 저장·검증하도록 수정했다.
- 원인 2: `JwtFilter` 가 만료·잘못된 access JWT를 지우고 계속 진행해 관리자 API에 403을 반환했다. 클라이언트 갱신 로직은 401에서 실행되므로 필터가 해당 토큰 오류에 401을 반환하도록 수정했다. refresh JWT를 access 인증에 쓰지 않도록 거부한다.
- WSL 실행 이슈: `C:\Users\dlfkd\.codex\config.toml` 은 `danger-full-access` 였지만, 이 대화의 명령 실행은 관리형 `workspace-write` 샌드박스라 기본 실행에서 `Wsl/E_ACCESSDENIED` 가 발생했다. `exec_command` 를 `require_escalated` 로 실행하자 WSL 및 PostgreSQL 접근이 성공했다. 설정 파일 수정만으로 실행 중인 세션의 관리형 권한 프로필은 바뀌지 않는다. SSH `127.0.0.1:22` 는 sshd가 없어 연결 거부였으며 WSL 경로의 대체 수단이 아니었다.
- 검증: 전체 `gradlew test` 및 `bootJar` 성공. PostgreSQL `SELECT 1` 성공. WSL용 React bundle을 `--mode wsl` 로 재빌드해 `/undefined/api/...` 경로 문제도 해결했다.
- 배포: `deploy/wsl/03-deploy.sh` 성공. API `active`, `/api/posts` 200, 사이트 200. 최종 백업은 `/home/magnoria/deploy-20261219_095727` 이다.
- 운영 Playwright 확인: `https://boardspring-wsl.vercel.app` 에서 임시 관리자 로그인 200, Secure/HttpOnly refresh 쿠키 확인, 만료 access token 요청 401, `/api/users/refresh` 200, 관리자 노트 API 재시도 200. 갱신된 토큰이 저장되고 관리자 노트 화면에 머무는 것까지 통과했다.

### 30. 로그인 유지 중 관리자 요청 자동 갱신 보강 (2026-12-19)

- 원인 추가 조사: 여러 관리자 API가 만료 시 동시에 401을 받으면 각 요청이 refresh 쿠키를 따로 회전시킬 수 있었다. 학습 노트 첨부 업로드·다운로드는 공통 `apiFetch`를 거치지 않아 토큰 갱신을 우회했다.
- access JWT 만료 5분 전에 refresh를 예약하고, 탭이 다시 활성화될 때 만료 임박 여부를 확인해 갱신한다. 앱 시작 때 저장된 토큰으로 예약을 복원한다.
- 같은 탭에서는 진행 중인 refresh Promise 하나를 공유한다. Web Locks API가 있는 브라우저에서는 탭 간에도 갱신을 직렬화하고, 먼저 갱신된 토큰을 재사용한다. 요청이 401이면 새 토큰으로 한 번 재시도한다.
- `apiFetchResponse`를 추가해 FormData 첨부 업로드와 파일 다운로드도 refresh 및 재시도 흐름을 이용하도록 했다. 403은 관리자 권한 없음으로, 401은 세션 갱신 실패로 구분한다. 레이아웃에 세션 만료 안내 이벤트도 연결했다.
- 검증: Node 테스트 9개 통과(만료 토큰 재시도, 동시 요청 한 번만 refresh, 5분 전 예약, multipart 헤더, 기존 상태 화면 테스트), 변경 파일 ESLint 통과, `npm run build -- --mode wsl` 성공. 전체 ESLint는 기존 미수정 파일 3곳의 오류와 1건 경고가 남아 통과하지 않았다.
- WSL 사이트 배포 및 브라우저 확인 완료. 60초 뒤 만료될 토큰을 넣고 탭 활성화 이벤트를 발생시켜 자동 refresh 200과 관리자 노트 API 200을 확인했다. 최종 WSL 백업은 `/home/magnoria/deploy-20261219_101338`.
- Vercel CLI 기기 로그인을 완료하고 `whoami` 및 project inspect에서 `boardspring-wsl`과 소유 팀을 확인한 뒤 `deploy/wsl/vercel-deploy.ps1`을 실행했다. Production READY, `https://boardspring-wsl.vercel.app` alias 및 안전 스크립트 자체 점검을 통과했다. 배포 상세: https://vercel.com/magnoria-7708s-projects/boardspring-wsl/7dTZbNNeCs2bMDr13cD9MYzNiVdt


- Vercel 운영 Playwright 재검증: 만료 임박 토큰을 넣고 화면 활성화 시 refresh API 200, 관리자 학습 노트 API 200, Secure/HttpOnly 쿠키를 확인했다.

### 31. 학습 노트 화면 가독성 개선 (2026-12-19)

- 학습 노트 목록과 본문 영역의 위계를 높이기 위해 화면 상단에 설명 문구·새 노트 버튼을 배치하고, 왼쪽에 노트 개수·검색·주제 필터·선택 상태가 구분되는 목록 패널을 만들었다.
- 본문은 주제·최근 수정 시각·태그·제목·내용 순서로 정리하고 코드 블록과 첨부 파일을 별도 패널로 구분했다. 편집 화면은 입력 안내와 미리 보기를 분리했다. 노트가 선택되지 않은 상태에는 시작 안내와 새 노트 버튼을 표시한다.
- 좁은 화면에서는 노트 목록을 위에 두고 본문을 아래에 배치한다. 390px 이하에서는 목록을 한 열로 바꾸고 키보드 포커스 표시와 reduced-motion 설정도 반영했다.
- 고친 파일: `src/main/reactapp/src/pages/StudyNotesPage.jsx`, `StudyNotesPage.css`.
- 확인: 변경 JSX ESLint 오류 없음, Node 테스트 9개 통과, `npm run build -- --mode wsl` 성공. WSL 배포 스크립트 성공, API 및 화면 HTTP 200. Vercel `boardspring-wsl` production 배포 READY, 페이지·새 CSS·새 JS HTTP 200. 배포된 JS는 `index-TaUW_IeN.js`, CSS는 `index-bYE4HIAz.css`.
- 브라우저 시각 캡처는 이 세션의 Chrome이 로컬 및 Vercel 주소에 연결하지 못해 남기지 못했다. 따라서 화면 구조와 스타일은 배포 파일로 확인했으며 실제 캡처 비교는 하지 않았다.
- WSL 백업: `/home/magnoria/deploy-20261219_111240`. Vercel 배포: https://vercel.com/magnoria-7708s-projects/boardspring-wsl/36UWwHdDTfA9VPx9TkVgFoT5JT8t

### 32. 학습 노트 개발 기록을 프로젝트 소개에 자동 표시 (2026-12-19)

- 함께 만든 기능을 관리자 **학습 노트**(`/admin/study-notes`)에 주제 `개발 기록`으로 남긴다. 구현 내용, 검증, 배포 결과를 기록하고, 이후 수정 사항은 해당 기록에 추가한다. 이 작업 흐름은 `AGENTS.md`에도 적었다.
- 프로젝트 소개에 공개할 기록에는 태그 `프로젝트소개`와 `## 프로젝트 소개 요약` 문단을 함께 넣는다. 노트를 저장하거나 수정하면 공개 API `GET /api/project-updates`가 최신 내용을 조회하므로 별도 재배포 없이 프로젝트 소개의 **최근 개발 기록**에 반영된다. 최근 기록 최대 6개를 보여 준다.
- 공개 응답은 제목, 주제, 수정 시각, 요약 문단의 앞 240자만 포함한다. 원문 전체와 첨부 파일은 공개하지 않는다. 태그나 요약 문단이 없으면 공개 목록에 넣지 않는다. 요약에는 비밀값, 내부 계정, 개인정보를 적지 않는다.
- 구현 파일: `ProjectUpdateController.java`, `StudyNoteRepository.java`, `SecurityConfig.java`, `AboutPage.jsx`, `StudyNotesPage.jsx` 및 해당 CSS. DB 스키마 변경은 없다.
- 확인: Gradle `test bootJar` 성공, 변경 JSX ESLint 통과, WSL용 Vite 빌드 성공. 관리자 계정으로 첫 개발 기록 **학습 노트와 프로젝트 소개 자동 연결**을 생성(201)한 뒤 공개 API(200)에 표시되고 비공개 본문 문구는 응답에 없는 것을 확인했다.
- WSL 배포 성공: API와 사이트 200, 백업 `/home/magnoria/deploy-20261219_112152`. Vercel `boardspring-wsl` production 배포 성공: https://vercel.com/magnoria-7708s-projects/boardspring-wsl/8wvkAyzeQJgRvH4PjGtcX3uCtBZf

### 33. 반복 로그인 실패 제한 (2026-12-19)

- 같은 이메일 또는 같은 클라이언트 주소에서 15초 안에 비밀번호를 5회 틀리면 15초 동안 로그인을 막고 HTTP 429를 반환한다. 성공한 로그인은 이메일과 주소의 실패 횟수를 초기화한다. 이메일 존재 여부가 드러나지 않도록 없는 이메일 시도도 같은 제한에 포함한다.
- 제한 기록은 서버 메모리에 보관되므로 API 재시작 시 초기화된다. 여러 서버 인스턴스에 배포한다면 공유 저장소 기반 제한으로 바꿔야 한다.
- 구현: `LoginAttemptLimiter.java`, `UserService.java`, `UserController.java`. 단위 테스트 `LoginAttemptLimiterTests.java`에서 임계값, 계정·주소 제한, 성공 후 초기화를 확인했다.
- 검증: 전체 Gradle `test bootJar` 통과. 배포 스크립트 빌드·WSL API 및 사이트 200·Vercel production READY 및 사이트 200·저장소 파일 비노출 검사를 통과했다. Vercel API의 실패 로그인 실제 요청은 배포 보호로 인해 이 세션에서 응답 코드를 판정하지 못했다.
- WSL 백업: `/home/magnoria/deploy-20261219_131818`. Vercel 배포: https://vercel.com/magnoria-7708s-projects/boardspring-wsl/9uUQ9Eod8KC8U5vrjdR6coVrG7pN

### 34. 로그인 성공 여우 알림 배너 (2026-12-19)

- 기본 브라우저 alert 대신 여우 캐릭터가 보이는 환영 배너를 추가했다. 배너에 `로그인 성공!`과 로그인한 사람의 이름을 표시하고 5초 뒤 사라진다.
- 일반 로그인과 체험 로그인 양쪽에서 같은 알림을 표시한다. 화면 읽기 도구에 상태 변경을 알리고, 작은 화면에서는 폭에 맞추며, 동작 줄이기 설정을 존중한다.
- 구현 파일: `LoginPage.jsx`, `DemoLoginButton.jsx`, `Layout.jsx`, `styles.css`. 캐릭터 이미지는 기존 `/mascot/wave.webp`를 사용한다.
- 검증: WSL용 Vite 빌드 성공. 실제 로그인 브라우저 시각 검증은 수행하지 않았다.

### 35. 로그인 여우 알림 표시 오류 수정과 기록 동기화 (2026-12-19)

- 처음 배포한 여우 알림이 나타나지 않아 `Layout.jsx`에서 로그인 성공 표시값을 React 화면 초기화 시 한 번 읽도록 변경했다. 표시 효과 안에서 값을 읽고 지우면 StrictMode 실행 과정에서 알림이 사라질 수 있었다.
- WSL용 Vite 빌드 성공. WSL API와 사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. 실제 로그인 화면 시각 검증은 수행하지 않았다.
- WSL 백업: `/home/magnoria/deploy-20261219_133035`. 수정 배포: https://vercel.com/magnoria-7708s-projects/boardspring-wsl/9aaneKBPF6qqAqHHvDw2i8MjkXh8
- 누락됐던 로그인 제한과 여우 알림 작업을 노션 운영 기록과 배포 사이트 관리자 학습 노트 양쪽에 추가했다. 향후 완료한 개발 작업도 같은 방식으로 두 곳에 기록한다.

### 36. 일반회원 내 활동과 북마크 (2026-12-19)

- 회원 메뉴에 `내 활동`과 `북마크`를 추가했다. 내 활동에서 본인이 쓴 글, 댓글, 반응을 모아 보고 각 글로 이동할 수 있다. 글 상세에서 북마크를 저장·해제하고 북마크 목록에서 다시 열 수 있다.
- 서버는 로그인 토큰의 사용자 ID로만 `GET /api/me/activity`, `GET /api/me/bookmarks`, `GET/PUT/DELETE /api/me/bookmarks/{postId}`를 처리한다. 북마크는 `(post_id, user_id)` 고유 제약으로 중복을 막는다. 글 삭제 때 관련 북마크를 정리한다.
- DB SQL `deploy/wsl/sql/2026-12-19_post_bookmarks.sql`을 먼저 적용했다. 구현은 `PostBookmark`, `PostBookmarkRepository`, `MyActivityController`, 기존 글·댓글·반응 저장소, `PostService`, React 회원 화면과 글 상세·메뉴에 있다.
- Gradle 전체 테스트·`bootJar`와 WSL용 React 빌드 통과. WSL API·사이트 200, Vercel production READY·사이트 200·저장소 파일 비노출 확인. 임시 관리자 계정으로 운영 `내 활동`과 `북마크 목록` API 각각 200을 확인했다. 운영 글 목록이 비어 있어 북마크 저장·해제는 실제 글로 시험하지 못했다.
- WSL 백업 `/home/magnoria/deploy-20261219_133934`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/2RXcaxot5fhrvZLgD5aLBdyudpvo

### 37. 일반회원 개인 학습노트 (2026-12-19)

- 회원 메뉴에 `나의 학습노트`를 추가했다. 제목·주제·태그·본문을 작성하고 검색, 읽기, 수정, 삭제할 수 있다. 관리자 개발 기록과 별도 `member_notes`, `member_note_tags` 테이블을 사용한다.
- API `GET/POST /api/me/notes`, `GET/PUT/DELETE /api/me/notes/{id}`는 로그인한 사용자 ID로만 조회·수정·삭제한다. 다른 사용자의 노트는 404를 반환한다. 공개 프로젝트 소개 API와 연결하지 않는다.
- SQL `deploy/wsl/sql/2026-12-19_member_notes.sql` 먼저 적용. 구현 파일은 `MemberNote`, `MemberNoteRepository`, `MemberNoteController`, `MemberNotesPage.jsx` 및 메뉴·스타일. 소유자별 조회 테스트를 추가했다.
- Gradle 전체 테스트와 `bootJar`, WSL용 Vite 빌드 통과. WSL API·사이트 200, Vercel `boardspring-wsl` READY·사이트 200·저장소 파일 비노출 확인.
- 운영 API에서 임시 관리자 계정의 노트 작성 201·본인 읽기 200, 다른 체험 계정의 읽기·수정·삭제 404, 목록 비노출을 확인했다. 시험 노트는 삭제했다.
- WSL 백업 `/home/magnoria/deploy-20261219_134533`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/5NxY5KkeoRTTRDXvgZ6U8C69ocWV

### 38. 회원 학습노트 선택적 공유 게시판 (2026-12-19)

- 회원 노트는 기본 비공개다. 작성자가 노트에서 `공유 게시판에 올리기`를 선택할 때 제목·본문·태그·작성자 이름이 공개된다는 안내와 확인을 보여 준다. 공유 해제 시 목록과 글 주소에서 즉시 사라진다.
- `member_notes.shared`를 `FALSE` 기본값으로 추가한다. SQL `deploy/wsl/sql/2026-12-19_member_note_sharing.sql`을 먼저 적용해 기존 노트도 비공개로 유지했다.
- 작성자만 `PUT /api/me/notes/{id}/sharing`으로 공개 상태를 바꿀 수 있다. `GET /api/shared-notes`와 `GET /api/shared-notes/{id}`는 공유된 노트만 제공하고 공유되지 않은 ID는 404를 반환한다.
- 구현 파일: `MemberNote`, `MemberNoteRepository`, `MemberNoteController`, `SharedNoteController`, `MemberNotesPage.jsx`, `SharedNotesPage.jsx`, `App.jsx`, `Layout.jsx`, `SecurityConfig`.
- Gradle 전체 테스트·`bootJar`, WSL용 Vite 빌드 통과. 운영 API에서 비공개 읽기 404, 다른 계정 공유 요청 404, 작성자 공유 200·공개 읽기 200·목록 표시, 공유 해제 후 읽기 404를 확인하고 시험 노트를 삭제했다.
- WSL API·사이트 200, Vercel `boardspring-wsl` READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_140610`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/7bndLtPhDVdLgxxvgfeRRC8Yg4YN

### 39. 회원 노트 새 노트 취소 버튼 스타일 수정 (2026-12-19)

- 새 노트 작성 화면의 취소 버튼에 보조 버튼 클래스가 빠져 기본 브라우저 버튼으로 보였다. `MemberNotesPage.jsx`에 기존 `action-button secondary-button`을 적용하고 `styles.css`에 저장·취소 버튼 간격을 추가했다.
- WSL용 React 빌드 통과. WSL API·사이트 200, Vercel `boardspring-wsl` READY·사이트 200·저장소 파일 비노출 확인. 브라우저 시각 캡처는 수행하지 않았다.
- WSL 백업 `/home/magnoria/deploy-20261219_141250`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/8W9xk9utcJ9S4Kp7wzN3dAdCjfoK

### 40. 사이드 메뉴 분류 정리 (2026-12-19)

- `Layout.jsx` 메뉴를 요청한 순서로 정리했다. **게시판** 아래에 공지사항·게시글 목록·글 작성, **지식** 아래에 공유 학습노트·나의 학습노트·북마크, **입실 확인** 아래에 내 활동을 배치했다. 로그인 전에는 로그인 전용 메뉴와 입실 확인 분류를 숨긴다.
- WSL용 React 빌드 통과. WSL API·사이트 200, Vercel `boardspring-wsl` READY·사이트 200·저장소 파일 비노출 확인. 브라우저 시각 캡처는 수행하지 않았다.
- WSL 백업 `/home/magnoria/deploy-20261219_141751`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/Cpc3k91UsuDX3vbsGhqU3MgLAfJ4

### 41. 내 활동 화면 가독성 개선 (2026-12-19)

- `MyActivityPage.jsx`와 새 `MyActivityPage.css`에서 상단 활동 합계, 글·댓글·반응별 카드, 항목 링크와 빈 목록 안내를 정리했다. 반응 종류는 한국어 이름과 그림문자로 표시한다.
- 큰 화면은 세 열, 좁은 화면은 한 열로 표시한다. 링크 키보드 포커스를 보이도록 했다.
- WSL용 React 빌드 통과. WSL API·사이트 200, Vercel `boardspring-wsl` READY·사이트 200·저장소 파일 비노출 확인. 브라우저 시각 캡처는 수행하지 않았다.
- WSL 백업 `/home/magnoria/deploy-20261219_142105`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/CjS5HRdJpXsoYw7fTG2sRrizjYw2

### 42. 회원 학습노트 작성 중 자동 임시저장 (2026-12-19)

- 새 노트 또는 기존 노트를 편집하는 동안 입력 내용을 브라우저 `localStorage`에 자동 저장한다. 페이지를 새로고침한 뒤 `임시 노트 이어쓰기` 또는 `수정 이어쓰기`를 누르면 작성 중이던 내용을 복원한다.
- 임시저장 내용은 로그인 사용자와 노트별로 구분한다. 서버에 저장을 완료하거나 취소 버튼을 누르면 해당 임시저장을 지운다. 브라우저 저장 공간을 사용할 수 없는 경우에도 편집 자체는 계속할 수 있다.
- 변경 파일: `src/main/reactapp/src/pages/MemberNotesPage.jsx`, `src/main/reactapp/src/pages/memberNoteDraft.js`, `src/main/reactapp/src/styles.css`, `src/main/reactapp/test/memberNoteDraft.test.js`.
- 검사: 변경 JSX ESLint, 임시저장 단위 테스트, `npm run build -- --mode wsl` 통과. 실제 브라우저에서 새 노트 본문 입력 → 새로고침 → 이어쓰기 복원 → 취소 후 임시저장 삭제를 확인했다. 시험 노트는 서버에 만들지 않았다.
- WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_231457`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/CrLZNXxevuZdGskG5E4z5yoWPN6X
- 임시저장은 현재 브라우저와 기기에만 남는다. 다른 기기와 동기화되거나 서버에 백업되지는 않는다.

### 43. 회원·공유 학습노트 본문 검색과 태그 필터 (2026-12-19)

- `나의 학습노트`와 `공유 학습노트`에서 검색어를 입력하면 제목·주제·본문·태그를 찾는다. 공유 노트는 작성자 이름도 검색한다. 태그 필터에서는 등록된 태그를 골라 정확히 일치하는 노트만 볼 수 있으며, 검색어와 태그를 함께 적용할 수 있다.
- 목록 API에 선택적 `q`, `tag` 매개변수를 추가했다. 기존 매개변수 없는 요청은 그대로 동작한다. 회원 API는 로그인 사용자 노트만, 공유 API는 공유된 노트만 조회한 뒤 조건을 적용한다. 검색은 대소문자를 구분하지 않으며 태그 필터는 정확히 일치한다. DB 스키마 변경은 없다.
- 변경 파일: `MemberNoteController.java`, `SharedNoteController.java`, `NoteSearch.java`, `MemberNotesPage.jsx`, `SharedNotesPage.jsx`, `SharedNotesPage.css`, `NoteSearchTests.java`.
- Gradle 전체 테스트와 `bootJar`, 변경 JSX ESLint, WSL용 Vite 빌드 통과. 임시 노트를 만들고 회원 본문 검색, 태그 필터, 조합 조건, 공유 노트 본문·태그 검색을 API로 확인했다. 실제 브라우저에서도 두 목록의 본문 검색·태그 필터를 확인한 뒤 시험 노트를 삭제했다.
- WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_232406`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/2wcLh65LkJN6ZvwkKUyRwE9DU1dp

### 44. 공유 학습노트 댓글 (2026-12-19)

- 공유된 노트 상세에서 누구나 댓글을 읽을 수 있다. 로그인한 회원은 1,000자까지 댓글을 쓰고 본인 댓글을 삭제할 수 있으며 관리자는 다른 회원 댓글도 삭제할 수 있다. 비공개 노트나 공유를 해제한 노트의 댓글 API는 404를 반환한다.
- SQL `deploy/wsl/sql/2026-12-19_member_note_comments.sql`로 `member_note_comments` 테이블과 노트별 조회 인덱스를 만들었다. 노트 또는 작성자 계정 삭제 시 관련 댓글도 함께 삭제한다. 작성·삭제 권한은 서버가 토큰의 사용자 ID와 관리자 역할로 판단한다.
- 변경 파일: `MemberNoteComment.java`, `MemberNoteCommentRepository.java`, `SharedNoteCommentController.java`, `SharedNotesPage.jsx`, `SharedNotesPage.css` 및 위 SQL.
- SQL 적용 후 Gradle 전체 테스트·`bootJar`, 변경 JSX ESLint, WSL용 Vite 빌드 통과. 임시 노트로 비공개 접근 404, 비회원 읽기 200·쓰기 차단, 빈 내용·길이 초과 400, 작성 201·삭제 204, 공유 해제 후 404를 확인했다. 실제 브라우저에서 댓글 작성·삭제를 확인하고 시험 노트를 지웠다.
- WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_233949`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/8A5a2W61oWXGwH2d3sa6Qv3JE9KJ

### 45. 공유 학습노트 저장하기 (2026-12-19)

- 로그인한 회원은 공유 노트 상세에서 `노트 저장하기`를 누르고, `저장 해제`로 취소할 수 있다. 공유 노트 목록의 `저장한 노트만 보기`로 본인 저장 목록을 다시 본다. 그 목록에도 본문 검색과 태그 필터가 적용된다.
- SQL `deploy/wsl/sql/2026-12-19_saved_shared_notes.sql`로 회원·노트별 고유 저장 관계를 만들었다. 저장 목록은 로그인 사용자와 현재 공유 상태인 노트만 보여 준다. 공유가 해제되면 목록에서 숨고 다시 공유하면 기존 저장 관계가 표시된다. 노트나 회원 계정 삭제 시 관계도 정리된다.
- API는 `GET /api/me/saved-notes`(선택적 `q`, `tag`), `GET/PUT/DELETE /api/me/saved-notes/{noteId}`이다. 저장은 현재 공유 중인 노트에만 허용하고, 중복 저장 요청은 기존 관계를 유지한다. 변경 파일: `SavedSharedNote.java`, `SavedSharedNoteRepository.java`, `SavedSharedNoteController.java`, `SharedNotesPage.jsx`, `SharedNotesPage.css`, `SavedSharedNoteRepositoryTests.java` 및 SQL.
- SQL 적용 후 Gradle 전체 테스트·`bootJar`, 변경 JSX ESLint, WSL용 Vite 빌드 통과. 임시 노트로 비공개 저장 404, 비회원 저장 차단, 중복 저장 방지, 검색·태그 조건, 공유 해제 시 목록 숨김과 재공유 후 복원 확인. 실제 브라우저에서 저장 → 저장 목록 보기 → 저장 해제를 확인하고 시험 노트를 삭제했다.
- WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_234519`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/3Miu1nKR8mLpFQMKrtC44jHRdx2a

### 46. 회원 학습노트 학습 상태 표시 (2026-12-19)

- 회원 노트의 상태를 `학습 중`, `복습 중`, `완료`로 표시한다. 새 노트는 `학습 중`이 기본값이다. 작성 화면에서 상태를 정하거나 본인 노트 상세의 선택기로 바로 변경할 수 있다. 개인 목록·본문, 공유 목록·본문, 저장한 공유 노트 목록에 상태 배지를 보여 준다.
- SQL `deploy/wsl/sql/2026-12-19_member_note_learning_status.sql`로 `member_notes.learning_status` 열을 추가하고 기존 노트에 `IN_PROGRESS` 기본값을 부여했다. 서버는 `PUT /api/me/notes/{id}/status`에서 노트 소유자만 상태를 바꾼다. 기존 클라이언트의 상태 없는 작성·수정 요청도 처리한다. 잘못된 상태 값과 빈 상태 변경은 400으로 거부한다.
- 변경 파일: `LearningStatus.java`, `MemberNote.java`, `MemberNoteController.java`, `SharedNoteController.java`, `learningStatus.js`, `MemberNotesPage.jsx`, `SharedNotesPage.jsx`, `SharedNotesPage.css`, `styles.css`, `MemberNoteRepositoryTests.java` 및 SQL.
- SQL 적용 후 Gradle 전체 테스트·`bootJar`, 변경 JSX ESLint, WSL용 Vite 빌드 통과. 임시 노트로 기본값, 상태 변경·재조회, 상태 필드가 없는 기존 수정 요청, 잘못된 상태 거부, 공유·저장 목록 표시를 API에서 확인했다. 실제 브라우저에서 `완료`로 변경하고 새로고침 후 유지와 공유 화면 배지를 확인한 뒤 시험 노트를 삭제했다.
- WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인. WSL 백업 `/home/magnoria/deploy-20261219_235829`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/DvwT7rgbTme9mzuhQNQi6AHgQnat

### 47. 로그인 실패 제한이 다른 계정에 전파되는 문제 수정 (2026-12-20)

- 이전 구현은 이메일과 접속 주소를 각각 15초간 차단했다. nginx 뒤에서 여러 요청의 접속 주소가 동일하게 보이면 한 계정의 5회 실패가 다른 계정의 로그인까지 429로 막았다.
- `LoginAttemptLimiter.java`의 제한 키를 정규화한 이메일과 접속 주소의 **조합**으로 바꿨다. 같은 조합은 15초 안에 5회 실패하면 15초간 차단하고, 다른 이메일은 동일한 접속 주소를 사용해도 영향을 받지 않는다. 성공한 로그인은 그 조합의 실패 횟수만 지운다. `LoginAttemptLimiterTests.java`에서 계정·주소 간 격리와 성공 후 초기화를 확인한다.
- Gradle 전체 테스트와 `bootJar`가 통과했다. WSL에 백엔드 JAR을 재배포한 뒤 API·사이트 200을 확인했다. Vercel 연습 사이트를 통한 실제 로그인 API에서 시험 이메일 A는 5회 실패 후 429, 같은 경로의 시험 이메일 B는 400(일반 인증 실패)으로 확인했다. 시험 실패 활동 기록 6건은 삭제했다.
- WSL 백업 `/home/magnoria/deploy-20261220_172808`. 화면 코드는 바뀌지 않았고 Vercel의 기존 API 연결이 새 WSL 백엔드로 요청을 전달하므로 Vercel 재배포는 필요하지 않았다. 접속 주소는 현재 `getRemoteAddr()`를 사용하며 프록시 뒤에서는 동일하게 보일 수 있으나, 이메일별 차단 범위는 분리된다.

### 48. 접속 IP 전달·터널 경로 점검과 운영 결정 (2026-12-20)

- 요청 경로는 브라우저 → Vercel의 `/api/*` 재작성 → Cloudflare 빠른 터널 → 같은 WSL의 nginx → Spring Boot다. `getRemoteAddr()`는 바로 앞의 nginx 주소를 돌려주며, 같은 포트를 쓴다는 사실 때문에 IP가 같아지는 것은 아니다. nginx는 `X-Forwarded-For`를 Spring으로 전달하지만 로그인 제한 코드는 이 헤더를 사용하지 않는다.
- 시험 요청으로 같은 PC의 공인 주소가 Vercel 경유 활동 기록의 첫 전달 주소와 일치하는 것을 값 노출 없이 확인했다. Vercel 경로에 넣은 가짜 `X-Forwarded-For`는 기록에 남지 않았으나, 공개 터널 주소로 직접 보낸 가짜 주소는 활동 기록에 남았다. 시험 요청으로 생긴 활동 기록은 모두 삭제했다. 따라서 첫 `X-Forwarded-For` 값을 로그인 제한에 그대로 쓰면 직접 터널 경로에서 위조가 가능하다. 활동 기록의 IP도 이 경로에서는 신뢰할 수 있는 접속 증거가 아니다.
- 현재 빠른 터널은 재시작 때 주소가 바뀌어 Vercel 재작성 목적지를 갱신해야 하며, 주소를 아는 사람은 직접 접근할 수 있다. Cloudflare 관리형 터널은 무료 플랜에서도 사용 가능하지만 고정 공개 주소에는 사용할 도메인이 필요하다. 사용자는 현행 무료·임시 주소 운영을 유지하기로 했다.
- 결정: nginx의 IP 신뢰 설정이나 서버 구성을 이번에는 바꾸지 않는다. 로그인 제한은 이미 수정된 이메일+`getRemoteAddr()` 조합을 유지해 다른 계정으로 차단이 전파되지 않게 한다. 실제 사용자 IP 기준 제한이 필요해지면 직접 터널 경로의 접근 보호와 전달 헤더 검증을 먼저 설계한다. 이번 점검은 코드·DB·배포 변경 없이 수행했다.
- 참고: [Cloudflare 빠른 터널](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/), [Cloudflare 전달 헤더 신뢰](https://developers.cloudflare.com/fundamentals/reference/http-headers/), [Vercel 재작성](https://vercel.com/docs/routing/rewrites).

### 49. 게시글 목록 작성자 이름·본문 검색 (2026-12-20)

- 게시글 목록에 검색 대상(작성자 이름/글 내용), 검색어, 검색·전체 보기 버튼을 추가했다. 검색 중에는 검색 결과만 보이며, 검색을 시작하거나 해제하면 첫 페이지로 돌아간다. 결과가 없을 때는 별도 안내를 보여 준다.
- `GET /api/posts`에 선택적 `searchType=author|content`, `keyword`를 추가했다. 검색어가 없으면 기존 전체 목록을 유지한다. DB에서 대소문자 구분 없이 검색하고 기존 페이지 크기·정렬을 적용하므로 다른 페이지의 글도 찾을 수 있다. DB 구조 변경은 없다.
- 변경 파일: `PostController.java`, `PostService.java`, `PostRepository.java`, `PostListPage.jsx`, `styles.css`, `PostRepositorySearchTests.java`.
- Gradle 전체 테스트·`bootJar`, 변경 JSX ESLint, WSL용 Vite 빌드 통과. WSL API에서 작성자 이름과 본문 검색으로 기존 게시글이 조회되는 것을 확인했다. 배포 사이트의 실제 브라우저에서 작성자 검색·본문 검색·결과 없음·전체 보기 복원을 확인했다. WSL API·사이트 200, Vercel `boardspring-wsl` production READY·사이트 200·저장소 파일 비노출 확인.
- WSL 백업 `/home/magnoria/deploy-20261220_190009`. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/Hz5gcJEsnYeNXkdmmFKGLCBzxtT2

### 50. 로그인 만료 안내와 로그인 화면 이동 (2026-12-21)

- 증상: 공지 화면에서 `{"status":401,"error":"Unauthorized","path":"/api/notices"}` 같은 서버 응답 JSON이 그대로 보였다. 공지 읽기는 누구나 가능한 API다. 하지만 브라우저에 만료된 access token이 남아 있었고, refresh 쿠키로 다시 받는 것도 실패했다. 그 상태에서 화면이 만료된 토큰을 계속 `Authorization`에 실어 보냈다. `JwtFilter`는 잘못된 토큰이면 공개 API여도 401을 돌려준다.
- 수정: `auth.js`에 `clearSession()`과 만료 처리 함수를 추가했다. 토큰 갱신이 실패하면 순서대로 다음을 한다.
  1. 브라우저의 로그인 정보(token, userId, userName, email, role)를 지운다.
  2. 안내 표시를 sessionStorage에 남긴다.
  3. `boardspring:session-expired` 이벤트를 보낸다.
- 이벤트를 받은 `Layout`은 로그인 화면(`/login`)으로 이동한다. `LoginPage`는 "로그인이 만료되었습니다. 다시 로그인해 주세요."를 한 번만 보여 준다. 새로고침하면 안내는 사라진다. 이때 401 오류 메시지도 서버 JSON 대신 같은 문구로 바꿨다. 로그아웃 버튼도 같은 `clearSession()`을 쓴다.
- 서버 코드·DB·서버 설정은 바꾸지 않았다.
- 변경 파일: `src/main/reactapp/src/api/auth.js`, `components/Layout.jsx`, `pages/LoginPage.jsx`, `test/auth.test.js`(갱신 실패 시 세션 정리·문구 시험 추가).
- 확인: 프론트 시험 11개 통과, 변경 파일 ESLint 통과, Vite 빌드 통과. 배포 사이트에 가짜 만료 토큰을 넣고 `/notice`로 이동해 다음을 확인했다.
  - 로그인 화면으로 이동하고 안내 문구가 보인다.
  - token·userName이 지워진다.
  - 새로고침하면 문구가 사라진다.
  - 그 뒤 `/notice`에서 공지가 정상으로 보인다.
- 배포: WSL 백업 `/home/magnoria/deploy-20261221_161747`. WSL·Vercel 모두 js `index-hLsEDJir.js`, Vercel 화면 200·저장소 파일 비노출 확인.

### 51. 나의 학습노트 상세 버튼 테마 정리 (2026-12-21)

- 노트 상세의 `수정`, `공유 해제`, `공유 글 보기`, `삭제`가 공통 버튼 또는 정의되지 않은 버튼 클래스에 의존해 화면에서 구분이 약했다. 상세 동작에만 적용되는 클래스를 추가해 수정은 민트색, 공유 해제는 노란색, 공유 글 보기는 파란색, 삭제는 붉은색 계열로 정리했다. 비공개 노트의 `공유 게시판에 올리기`는 기존 저장 버튼과 어울리는 민트색 강조 버튼으로 표시한다.
- 모든 버튼과 링크에 같은 최소 높이(44px), 간격, 마우스·키보드 포커스 스타일을 적용했다. 좁은 화면에서는 두 줄로 자연스럽게 배치한다. 기능과 서버 API는 바꾸지 않았다. 변경 파일: `MemberNotesPage.jsx`, `styles.css`.
- 변경 JSX ESLint, WSL용 Vite 빌드, `git diff --check` 통과. 실제 브라우저의 임시 미리보기 데이터로 컴퓨터·휴대폰 화면에서 네 동작의 색상·최소 높이·가로 스크롤 없음을 확인했다. 시험용 미리보기는 서버 데이터를 만들지 않았다.
- WSL 사이트 배포 완료: API·사이트 200, 백업 `/home/magnoria/deploy-20261221_223351`. Vercel CLI 기기 재승인 후 `boardspring-wsl` production READY·화면 200·저장소 파일 비노출을 확인했다. Vercel 배포 https://vercel.com/magnoria-7708s-projects/boardspring-wsl/4L5erXQUGouJJdZnxDJEsAYQSUNz

### 52. 댓글 알림 백엔드와 회원별 알림 API (2026-12-22)

- 게시글 댓글과 공유 학습노트 댓글을 저장할 때, 작성자가 다르면 원글·원노트 작성자에게 알림을 남긴다. 자기 글·노트에 쓴 댓글은 알리지 않는다. 댓글과 알림은 같은 DB 트랜잭션에 저장돼 실패 시 함께 취소된다. 알림에는 댓글 내용 대신 종류·대상 ID·댓글 작성자 이름을 보관한다.
- `notifications` 테이블은 받는 회원 ID, 종류(`POST_COMMENT`/`SHARED_NOTE_COMMENT`), 원인 댓글 ID, 대상 글·노트 ID, 작성자 이름, 생성 시각, 읽은 시각을 저장한다. `(type, source_id)` 고유 제약으로 동일 댓글의 중복 알림을 막고, 받는 회원별 목록·읽지 않은 개수 인덱스를 둔다. SQL은 `deploy/wsl/sql/2026-12-21_notifications.sql`이다. 회원 계정이 삭제되면 그 회원이 받은 알림은 함께 삭제된다.
- 로그인 회원은 `GET /api/me/notifications?page=0&size=20`으로 최신 알림 목록(최대 50개/페이지), `GET /api/me/notifications/unread-count`로 읽지 않은 개수를 가져온다. `PATCH /api/me/notifications/{id}/read`와 `PATCH /api/me/notifications/read-all`로 읽음 처리한다. 서버가 토큰의 회원 ID로만 조회·수정하므로 다른 회원 알림 ID는 404다. 응답은 캐시하지 않는다. 화면의 종 아이콘·실시간 갱신은 이후 단계다.
- 변경 파일: `Notification.java`, `NotificationType.java`, `NotificationRepository.java`, `NotificationService.java`, `NotificationController.java`, `CommentService.java`, `SharedNoteCommentController.java`, `NotificationFlowTests.java` 및 SQL.
- 알림 흐름 통합 테스트에서 게시글·공유 노트 댓글 생성, 자기 댓글 제외, 타인 알림 읽기 404, 개별·일괄 읽음과 개수 변화를 확인했다. Gradle 전체 테스트·`bootJar` 통과. 회원 삭제 시 알림 정리와 작성자 이름 누락 처리를 보강한 뒤 대상 테스트·`bootJar`를 다시 통과했다. SQL 적용 후 WSL 최종 배포에서 API·사이트 200, 백업 `/home/magnoria/deploy-20261222_192225`. Vercel 경유 API에서 비로그인 목록 403, 임시 관리자 계정 목록·읽지 않은 개수 200을 확인했다. 실제 글·노트·댓글 데이터는 만들거나 수정하지 않았다. 화면 코드는 바뀌지 않아 Vercel 재배포는 하지 않았다.

### 53. 로그아웃할 때 서버의 갱신 토큰도 폐기 (2026-12-23)

- **문제:** 로그아웃 버튼이 브라우저의 로그인 정보만 지우고 `/api/users/logout`을 부르지 않았다. 그래서 30일짜리 갱신 쿠키와 DB 해시가 남아, 같은 브라우저에서 다시 접속 토큰을 받을 수 있었다.
- **서버:** 로그아웃은 갱신 쿠키만으로 처리한다(접속 토큰이 만료돼도 가능). 저장된 해시가 그 쿠키의 것일 때만 `update` 한 문장으로 지우므로, 체험 계정에서 옛 쿠키의 로그아웃이 다른 사람의 로그인을 끊지 않는다. 쿠키가 없는 요청(다른 사이트의 폼 등)은 무시하고, 폐기가 실패하면 쿠키를 남겨 다시 시도할 수 있게 한다. 토큰 갱신은 회원 행을 잠그고 읽으며, DB 장애를 401로 바꾸지 않는다.
- **화면:** 누르면 바로 로그인 정보를 지우고 로그인 화면으로 간다. 서버 처리는 갱신과 같은 잠금으로 순서를 맞춰, 갱신 도중 로그아웃해도 다시 로그인되지 않는다. 서버 처리가 실패하면 로그인 화면에 안내와 "로그아웃 다시 시도" 버튼이 나온다. 다른 탭도 로그인 화면으로 이동한다.
- **50장 보완:** 갱신이 401로 거절될 때만 만료로 처리한다. 네트워크 끊김이나 서버 오류면 로그인을 유지하고 30초 뒤 다시 갱신한다.
- **남은 한계:** 이미 발급된 접속 토큰은 서버에 저장하지 않으므로 최대 1시간 동안 유효하다. 갱신 토큰은 회원마다 하나만 저장한다.
- **확인:** 서버 시험 15개, 화면 시험 19개, 변경 파일 ESLint 통과. 임시 계정으로 로그인 → 로그아웃 204 → 쿠키 삭제·DB 해시 삭제 → 옛 쿠키 갱신 401을 확인하고 계정을 지웠다. WSL 사이트에서 실패 안내와 다시 시도 버튼도 확인했다. WSL 백업 `/home/magnoria/deploy-20261223_200734`.
- **배포 상태:** WSL과 Vercel 모두 최종본이다(같은 js `index-DKwhYxQs.js`). 배포 뒤 확인에서, 서버가 즉시 실패하면 로그인 화면이 안내를 놓치는 결함을 찾아 `useSyncExternalStore`로 고치고 다시 배포했다.
- 변경 파일: `UserController.java`, `RefreshTokenService.java`, `UserRepository.java`, `SecurityConfig.java`, `LogoutFlowTests.java`, `auth.js`, `Layout.jsx`, `LoginPage.jsx`, `DemoLoginButton.jsx`, `auth.test.js`.

### 54. 회원 일정과 지난 기록 (2026-12-23)

- **무엇을:** 회원끼리 날짜·시간·장소·사진을 정해 일정을 올리고, 날짜가 지나면 "지난 기록"이 되는 `/meetups` 화면을 만들었다. 메뉴는 로그인하면 보이는 "📅 일정과 기록"이다.
- **누가 보나:** 승인된 회원 모두. 체험 계정은 누구나 들어올 수 있으므로 목록·상세·사진·쓰기를 서버(`MeetupService.member()`)에서 403으로 막는다.
- **일정:** 만든 사람이 날짜·시간·장소를 정하고 다른 회원은 참석/불참을 누른다. 만든 사람은 항상 참석이다.
- **기록:** 한국 시간으로 정한 날의 다음 날 0시부터 기록이다. 따로 저장하거나 예약 작업을 돌리지 않고 조회할 때 날짜로 계산하므로, 서버가 꺼져 있던 날이 있어도 틀리지 않는다. 기록이 되면 일정 내용과 참석 여부는 잠긴다. 삭제는 만든 사람과 관리자가 언제든 할 수 있다.
- **사진·후기:** 사진은 만든 사람이 언제든, 참석한 회원은 모임이 시작된 뒤부터 올린다. 한 줄 후기는 참석한 회원이 하나씩 남긴다. 사진은 일정마다 30장, 한 장 8MB까지다. 브라우저가 긴 변 1920px JPEG로 줄여 올리므로 사진 속 GPS 정보도 빠진다. 서버는 파일 이름이 아니라 내용의 첫 바이트로 JPG·PNG·WebP만 받는다.
- **저장 위치:** `/var/lib/boardspring/files/meetups`. 기존 매일 파일 백업에 함께 들어간다. DB 작업이 취소되면 파일도 지우고, 삭제는 DB가 확정된 뒤 파일을 지운다. nginx·systemd 설정은 바꾸지 않았다.
- **DB:** `meetups`, `meetup_attendances`, `meetup_photos`, `meetup_reviews` (`deploy/wsl/sql/2026-12-23_meetups.sql`).
- **API:** `GET/POST /api/meetups`(`past`, `month=YYYY-MM`, `page`), `GET/PUT/DELETE /api/meetups/{id}`, `PUT .../attendance`, `POST .../photos`, `GET/DELETE .../photos/{photoId}`, `PUT .../review`, `DELETE .../reviews/{userId}`.
- **확인:** 서버 시험 25개, 화면 시험 23개, ESLint 통과. Vercel 주소에서 임시 계정 3개로 만들기·참석·사진·체험 계정 차단·기록 전환·삭제 19개 항목을 확인했다. WSL 사이트에서 데스크톱과 휴대폰 크기 화면을 확인했다. 임시 계정·일정·사진은 모두 지웠다. WSL 백업 `/home/magnoria/deploy-20261223_202453`, 배포 전 DB 백업 `boardspring_20261223_2023.dump`.
- **시간 고르기 개선 (같은 날):** 시계 입력칸 대신 `TimePicker.jsx`로 바꿨다. 자주 쓰는 시간 6개는 버튼 한 번으로, 나머지는 오전/오후·시·분(5분 단위) 목록으로 고른다. 처음 값은 오후 6시다. 화면 시험 24개 통과, Vercel 화면에서 보내는 값을 확인했다. WSL 백업 `/home/magnoria/deploy-20261223_203049`.
- **남은 점:** 새 일정 알림은 55장에서 추가했다. 누가 참석을 눌렀는지는 알리지 않는다. 브라우저가 열지 못하는 사진(크롬의 HEIC 등)은 안내만 하고 올리지 않는다.
- 새 파일: `Meetup*.java`(entity·repository·service·controller), `MeetupPhotoStorage.java`, `ClockConfig.java`, `MeetupFlowTests.java`, `MeetupsPage.jsx`, `MeetupFormPage.jsx`, `MeetupDetailPage.jsx`, `MeetupPhoto.jsx`, `api/meetups.js`, `utils/meetup.js`, `meetups.css`, `meetup.test.js`. 고친 파일: `App.jsx`, `Layout.jsx`, `AdminActivityPage.jsx`.

### 55. 알림 종, 비밀번호 변경, 글 입력 검사, 글 목록 속도 (2026-12-23)

- **알림 종:** 메뉴 위쪽 🔔에 읽지 않은 수가 보이고, 누르면 최근 알림이 열린다(`NotificationBell.jsx`). 화면을 옮길 때, 탭으로 돌아올 때, 1분마다 수를 다시 확인한다. 알림을 누르면 읽음 처리하고 그 글·노트·일정으로 간다.
- **알림 종류:** 내 글·공유 노트의 댓글, 새 일정(체험 계정을 뺀 승인 회원), 일정의 날짜·시간·장소 변경(답한 회원), 일정 취소(참석 회원), 하루 전 알림(참석 회원). 하루 전 알림은 `MeetupReminderJob`이 매시 5분에 아직 못 받은 사람에게만 남긴다. 댓글이나 글, 일정이 지워지면 갈 곳 없는 알림도 지운다.
- **DB:** `deploy/wsl/sql/2026-12-23_notification_bell.sql`. `detail` 열을 더하고, 중복 방지 기준을 `(type, source_id)`에서 `(type, source_id, recipient_id)`로 바꿨다. 로컬 DB에 예전 `notifications` 표가 있으면 옛 제약은 자동으로 사라지지 않으므로 표를 지우고 다시 켠다.
- **비밀번호 변경:** `/me/password`, `PUT /api/users/password`. 지금 비밀번호를 확인하고 새 비밀번호는 8자 이상, 72바이트 이하만 받는다. 갱신 토큰을 새로 발급하므로 다른 기기의 로그인은 최대 1시간 안에 풀린다. 5번 틀리면 15초 막는다. 체험 계정은 서버가 403으로 막고, 화면에서도 메뉴와 입력칸을 숨긴다.
- **글 입력 검사:** 서버가 빈 제목·내용, 200자를 넘는 제목, 20,000자를 넘는 내용을 400으로 막는다.
- **글 목록 속도:** 글마다 따로 하던 댓글 수와 작성자 조회를 한 번으로 묶었다. 작성자가 모두 다른 글 10개 기준으로 목록은 조회 23번 → 4번, 인기글은 22번 → 3번이다. `PostListQueryTests`가 횟수를 계속 확인한다.
- **검토에서 찾아 고친 것:** 비밀번호를 바꾸는 순간 옛 비밀번호 로그인이 겹치면 옛 값으로 되돌아가던 문제(`issueForLogin`, `@DynamicUpdate`), 비밀번호 변경과 로그아웃·토큰 갱신이 겹치는 문제, 보고 있는 화면의 알림을 눌러도 새로 읽지 않던 문제, 다른 글로 옮길 때 쓰던 댓글이 따라가던 문제.
- **확인:** 서버 시험 38개, 화면 시험 29개 통과. Vercel 주소에서 임시 계정으로 15개 항목을 확인했고, WSL 사이트에서 PC·휴대폰·중간 크기 화면을 확인했다. WSL 백업 `/home/magnoria/deploy-20261223_204308`, `deploy-20261223_204454`. SQL 전 DB 백업 `boardspring_20261223_2042.dump`.

### 56. 화면 꾸미기: 밤하늘 (2026-12-23)

- **무엇을:** 배경에 천천히 흐르는 오로라와 별, 배너에 별똥별과 둥실거리는 여우, 카드에 빛나는 테두리, 버튼과 지금 메뉴에 보라~분홍 색을 넣었다. 인기글 1~3위는 금·은·동으로 표시한다.
- **어디에:** 새 규칙은 모두 `src/main/reactapp/src/glam.css`에 있고 `main.jsx`가 맨 마지막에 읽는다. 그 import 한 줄을 지우고 다시 배포하면 예전 모습으로 돌아간다.
- **지킨 것:** 큰 움직임은 `transform`·`opacity`·`translate`만 써서 가볍게 했다(사이트 이름의 색 흐름만 예외). 기기에서 "움직임 줄이기"를 켠 사람에게는 움직임을 끈다. 글자가 별과 겹치지 않도록 글이 있는 카드는 비치지 않는 배경으로 바꿨다.
- **확인:** 화면 시험 29개 통과. PC와 휴대폰(375px) 크기에서 목록, 글 상세, 글쓰기, 일정 만들기, 학습노트, 내 활동, 소개, 로그인 화면을 확인했다.

### 57. 일정 달력, 글 임시저장, 답글, 날짜와 조회수 (2026-12-23)

- **일정 달력:** `/meetups`에 달력 탭을 더했다(`MeetupCalendar.jsx`, `GET /api/meetups/calendar?month=2026-12`). 날짜를 누르면 그날 일정이 아래에 나오고, 오늘 이후면 그 날짜로 새 일정을 만들 수 있다. 휴대폰에서는 제목 대신 점으로 표시한다.
- **글 임시저장:** 새 글과 글 수정은 쓰는 동안 브라우저(`localStorage`)에 저장한다(`postDraft.js`). 회원과 글마다 따로 두고, 등록하면 지운다. 다른 기기에서는 보이지 않는다. 공지에는 적용하지 않았다.
- **답글:** 답글에 다시 답해도 한 단계로 모으고, 이때는 "@이름"을 미리 넣는다. 답글이 달린 댓글을 지우면 "삭제된 댓글입니다."로 남고, 마지막 답글까지 지우면 함께 사라진다. 답글을 받은 사람에게 `COMMENT_REPLY` 알림이 간다. 공유 학습노트의 댓글에는 아직 답글이 없다.
- **날짜와 조회수:** 글 목록과 글 상세에 보인다. 오늘 쓴 글은 시간으로 표시한다. 조회수는 `POST /api/posts/{id}/views`가 올리며, 화면이 브라우저마다 글 하나에 하루 한 번만 부른다. 로그인하지 않은 사람도 센다. 예전 글의 날짜는 활동 기록에서 채웠고 조회수는 0부터 시작한다.
- **DB:** `deploy/wsl/sql/2026-12-23_replies_views.sql`. 배포한 뒤 한 번 더 실행해, 배포하는 동안 옛 서버로 쓴 글의 날짜까지 채운다.
- **검토에서 찾아 고친 것:** 삭제와 수정이 겹치면 지운 댓글이 되살아나던 문제, 달력에서 넘긴 달이 일정 목록까지 좁히던 문제, 북마크 오류가 나면 쓰던 댓글이 사라지던 문제, 다른 탭에서 임시저장을 지웠는데 나갈 때 묻지 않던 문제, 답글 오류가 화면 밖에 나오던 문제, "@이름" 앞에 커서가 놓이던 문제.
- **확인:** 서버 시험 46개, 화면 시험 34개 통과. Vercel 주소에서 임시 계정으로 17개 항목을 확인했고, WSL 사이트에서 PC와 휴대폰(375px) 크기 화면을 확인했다. 55장의 하루 전 알림도 21:05에 실제로 만들어지는 것을 확인했다. WSL 백업 `/home/magnoria/deploy-20261223_210750`, `deploy-20261223_210943`. SQL 전 DB 백업 `boardspring_20261223_2105.dump`.
- 새 파일: `MeetupCalendar.jsx`, `utils/post.js`, `utils/postDraft.js`, `post.test.js`, `ReplyAndViewTests.java`. 고친 파일: `Comment*.java`, `Post*.java`, `NotificationService.java`, `MeetupService.java`, `CommentSection.jsx`, `PostEditor.jsx`, `PostListPage.jsx`, `PostDetailPage.jsx`, `MeetupsPage.jsx`, `MeetupFormPage.jsx`.

### 58. 사진 글자 추출 (2026-12-23)

- **무엇을:** 사진 속 글자를 읽어 한 줄씩 목록으로 만드는 `/ocr` 화면을 더했다. 메뉴는 "도구 → 🔎 사진 글자 추출"이고 로그인하지 않아도 쓸 수 있다. 사진은 고르기, 끌어다 놓기, `Ctrl+V`로 넣는다.
- **목록:** 줄을 고치고, 지우고, 더하고, 전체를 복사할 수 있다. 로그인한 회원은 나의 학습노트에 비공개로 저장할 수 있다. 자신 없게 읽은 줄은 "확실하지 않은 줄"에 따로 모은다. 고치던 목록은 그 탭에만 보관하므로 로그인하고 돌아와도 남고, 다른 회원에게는 보이지 않는다.
- **사진은 서버로 보내지 않는다:** `tesseract.js`가 브라우저 안에서 읽는다. 서버로 가는 것은 저장을 눌렀을 때의 글자뿐이다. 서버 코드, DB, nginx 설정은 바꾸지 않았다.
- **필요한 파일:** 처음 한 번 약 9MB를 받는다. 외부 CDN 대신 우리 사이트의 `/assets/ocr-7.0.0/`에서 내보낸다(`vite.config.js`). 이름에 해시가 없고 nginx가 30일 캐시하므로, **라이브러리나 학습 데이터를 올리면 `ocrFiles.js`의 폴더 이름도 바꿔야 한다.**
- **잘 읽히게 한 것:** 프로필 사진과 동그란 표시를 지운 그림, 밝기를 고르게 한 그림 등으로 6번 읽어 합친다. 기운 사진은 반듯하게 돌리고, 긴 화면 캡처는 글자가 없는 곳에서 나누어 읽는다.
- **검토와 시험에서 찾아 고친 것:** 파일을 받지 못하면 안내 없이 끝없이 기다리던 문제, 같은 줄의 옆 칸 글자가 사라지던 문제, 긴 캡처의 글자가 너무 작아져 못 읽던 문제, 로그인하러 가면 목록이 사라지던 문제, 줄을 고치며 엑셀 내용을 붙여 넣으면 새 사진으로 읽던 문제.
- **확인:** 화면 시험 47개 통과. 카카오톡 참여자 목록, 어두운 화면, 말풍선, 영수증, 기운 문서, 큰 사진, 긴 캡처를 WSL 사이트에서 읽었고, Vercel에서도 참여자 목록과 긴 캡처를 읽었다. 임시 계정으로 노트 저장을 확인한 뒤 지웠다. WSL 백업은 `/home/magnoria/deploy-20261223_*` 가운데 22:58 이후 것이다.
- **한계:** 이름과 숫자는 틀릴 수 있다(시험에서 "3층"을 "3증"으로, "4,500"을 "4500"으로 읽었다). 참여자 40명을 길게 캡처한 시험 그림에서는 37명이 정확했고, 2명은 틀렸고, 1명은 띄어쓰기가 달랐으며, 필요 없는 줄이 하나 들어갔다. 손글씨는 시험하지 않았다. 글이 빽빽한 긴 캡처는 PC에서도 30초 넘게 걸린다. 크롬은 HEIC 사진을 열지 못한다. iOS는 16.4 이상이 필요하다.
- 새 파일: `OcrPage.jsx`, `utils/ocrText.js`, `utils/ocrReader.js`, `utils/ocrFiles.js`, `ocr.css`, `ocrText.test.js`. 고친 파일: `App.jsx`, `Layout.jsx`, `vite.config.js`, `package.json`, `package-lock.json`.

### 61. 터널 주소가 바뀌면 자동으로 다시 배포 (2026-12-24)

- **왜:** 빠른 터널은 다시 켜질 때마다 주소가 바뀌고, Vercel은 배포할 때 적은 옛 주소로 계속 보내 사이트가 끊겼다.
- **무엇을:** Windows 작업 스케줄러의 `boardspring-tunnel-watch`가 로그인할 때와 5분마다 `tunnel-watch.ps1`을 실행한다. WSL의 지금 주소가 마지막으로 배포에 성공한 주소와 다르면, 배포 폴더의 `vercel.json`에서 주소만 바꿔 다시 배포한다. 새로 빌드하지 않으므로 만들다 만 화면은 올라가지 않는다.
- **실패하면:** 배포에 성공했을 때만 주소를 기억하므로 다음 번에 다시 한다. 배포 실패가 이어지면 5·10·20·40·60분으로 간격을 늘린다. 주소를 읽지 못한 것은 5분마다 다시 읽는다.
- **직접 배포와 겹치지 않게:** `vercel-deploy.ps1`과 뮤텍스를 함께 쓴다. `vercel-deploy.ps1`은 `vercel.json`을 맨 먼저 지우고 맨 나중에 쓴다. 이 파일이 없으면 감시 작업은 배포하지 않는다. Cloudflare 자체 주소(`api.trycloudflare.com`)는 두 스크립트 모두 거절한다.
- **등록·해제:** `tunnel-watch-install.ps1`, `tunnel-watch-install.ps1 -Remove`. 스크립트를 `%USERPROFILE%\vercel-deploy\boardspring-tunnel`로 복사해 실행하므로, `tunnel-watch.ps1`을 고치면 다시 등록한다. 기록은 같은 폴더의 `watch.log`에 있다.
- **확인:** 가짜 터널과 가짜 배포로 18가지 상황을 시험했다. 진짜 터널을 다시 켰을 때 사이트가 끊겼다가 164초 뒤 저절로 200으로 돌아왔다.
- **복구 직후의 간헐적 오류 (같은 날 고침):** 새 주소로 배포한 뒤에도 몇 분 동안 일부 요청이 `502 DNS_HOSTNAME_NOT_FOUND`로 실패했다. 배포 약 4분 뒤 20번 중 3번, 그 뒤 60번 중 1번, 100번 중 1번으로 줄다가 300번 중 0번이 됐다. Vercel 쪽 DNS 일부가 새 주소를 아직 모른 것으로 보인다. 처음의 "164초 복구"는 첫 200까지의 시간이고, 완전히 안정되기까지는 몇 분이 더 걸렸다.
  - 화면(`api/auth.js`의 `sendRequest`)은 응답 머리말 `x-vercel-error`가 이 오류일 때만 0.3·0.8·1.5초 뒤 다시 보낸다. 요청이 서버에 닿기 전의 오류라 글쓰기도 두 번 저장되지 않는다. 다른 502·504는 다시 보내지 않는다. 끝내 안 되면 영어 오류 대신 "서버에 연결하지 못했습니다"를 보여 준다.
  - `tunnel-watch.ps1`은 200이 20번 이어져야 완료로 기록한다.
- **한계:** PC가 꺼졌거나 절전 중이거나 Windows에 로그인하지 않았으면 동작하지 않는다. 주소는 그대로인데 터널만 멈춘 경우는 알아채지 못한다. Vercel 로그인이 풀리면 직접 다시 로그인해야 한다. WSL을 일부러 꺼도 5분 안에 다시 켜진다. PC를 껐다 켜는 시험은 하지 않았다.
- 서버의 systemd·nginx·DB 설정은 바꾸지 않았다. 새 파일: `tunnel-watch.ps1`, `tunnel-watch-install.ps1`. 고친 파일: `vercel-deploy.ps1`.

### 62. 왼쪽 메뉴만 따로 스크롤 (2026-12-25)

- **왜:** 메뉴가 화면보다 길면 아래쪽 메뉴(관리자, 로그아웃 등)가 잘렸고, 본문을 끝까지 내려야 보였다.
- **무엇을:** 메뉴 상자의 높이를 화면 높이에 맞추고 안쪽(`.sidebar-body`)만 스크롤되게 했다. 제목과 알림 종은 항상 위에 남는다. 휴대폰에서 ☰로 펼친 메뉴도 같다. 메뉴를 눌러 화면을 옮겨도 스크롤 위치가 유지된다.
- **함께 고친 것:** 본문 끝에서 메뉴 위쪽이 화면 밖으로 밀리지 않도록 아래 여백 일부를 `.layout`에서 `.content`로 옮겼다. 본문 아래 여백의 합은 그대로다.
- **확인:** 높이 640px에서 PC(1280px)와 휴대폰(375px) 폭으로 관리자 메뉴 전체를 띄워 마지막 메뉴까지 내려가는 것, 메뉴를 굴릴 때 본문이 움직이지 않는 것, 알림 목록이 잘리지 않는 것을 확인했다. 화면 시험 49개 통과.
- 고친 파일: `src/main/reactapp/src/styles.css`. 서버 설정과 DB는 바꾸지 않았다. WSL 백업은 `/home/magnoria/deploy-20261225_163026`이다.

### 63. 글 제목으로 검색 (2026-12-25)

- **왜:** 게시글은 작성자 이름과 글 내용으로만 찾을 수 있었고, `searchType=title`로 요청하면 400이 나왔다.
- **무엇을:** 검색 대상에 "글 제목"(`searchType=title`)을 더했다. 대소문자는 구분하지 않는다. 처음 선택값은 그대로 작성자 이름이다. 잘못된 검색 대상의 안내 문구에도 제목을 넣었다.
- **확인:** 제목 검색 시험 2개를 더했다(대소문자, 다음 페이지, 없는 제목). 서버 시험 60개, 화면 시험 49개, 화면 빌드 통과. 임시 시험으로 `/api/posts?searchType=title`이 200, 잘못된 검색 대상이 400인 것도 확인했다. 배포 뒤 WSL과 Vercel 사이트의 브라우저 화면에서 제목 검색과 결과 없음을 확인했다.
- **배포:** WSL과 Vercel에 배포했다. WSL 백업은 `/home/magnoria/deploy-20261225_222041`이다. DB 구조는 바뀌지 않아 SQL은 필요 없다.
- 고친 파일: `PostRepository.java`, `PostService.java`, `PostListPage.jsx`, `PostRepositorySearchTests.java`.

### 64. 가입과 로그인 보강 (2026-12-28)

- **왜:** 게시판 전체를 점검하니 빈 이름, 1글자 비밀번호, 이메일이 아닌 글자로도 가입 신청이 됐다. 새 신청이 와도 관리자가 몰랐고, 서버가 꺼져도 "비밀번호가 틀렸다"고 나왔다.
- **가입 검사:** 이름 1~30자, 이메일 형식(254자까지), 비밀번호 8자 이상(72바이트까지, 비밀번호 변경과 같은 규칙)을 서버가 확인한다. 화면에는 입력칸 이름, 비밀번호 확인 칸, 중복 전송 방지를 넣었다.
- **이메일:** 앞뒤 빈칸을 없애고 소문자로 바꿔 저장하고 찾는다. 휴대폰에서 `Kim@`으로 가입해도 `kim@`으로 로그인된다. 기존 회원의 이메일은 모두 소문자인 것을 확인했다.
- **가입 신청 알림:** 승인된 관리자 모두의 알림 종에 `SIGNUP_REQUEST`가 뜨고, 누르면 회원 관리로 간다. 승인하거나 거절하면 알림을 지운다. 알림 저장이 실패해도 가입은 그대로 된다.
- **오류 안내:** 로그인 화면이 비밀번호 틀림, 승인 대기, 잠시 막힘, 서버 연결 실패를 구분한다. 서버가 이유를 보내지 않으면 화면이 상태 코드에 맞는 한글 안내를 보여 주고, JSON 원문이나 `Failed to fetch`는 나오지 않는다. 태그 개수 같은 입력 검사에도 한글 이유를 넣었다.
- **로그인 실패 기록:** 시간이 지난 기록을 30초마다 지우고, 254자가 넘는 이메일은 기록하지 않는다. 메모리에 계속 쌓이던 문제를 막는다.
- **확인:** 서버 시험 66개, 화면 시험 50개, 화면 빌드 통과. 임시 DB로 띄운 브라우저 화면에서 가입, 비밀번호 불일치, 승인 대기, 5회 실패 뒤 막힘, 서버 꺼짐, 관리자 알림과 승인·거절, 로그인 없이 `/meetups` 열기를 확인했다. 큰 요청으로 메모리를 채우는 시험은 하지 않았다.
- **배포:** 2026-12-29에 WSL과 Vercel에 배포했다. 사이트에서 임시 계정으로 가입, 승인 대기 안내, 대문자 이메일 로그인을 확인하고 계정을 지웠다. WSL 백업은 `/home/magnoria/deploy-20261229_000305`이다. DB 구조는 바뀌지 않아 SQL은 필요 없다.
- 고친 파일: `UserService`, `LoginAttemptLimiter`, `NotificationService`, `AdminService`, `GlobalExceptionHandler`, `UserRepository`, `NotificationType`, 노트 컨트롤러 3개, `auth.js`, `notification.js`, `LoginPage`, `SignupPage`, `AdminUsersPage`, `NotificationBell`, `StudyNotesPage`, 시험 `SignupAndLoginRulesTests`(새 파일) 등.

### 65. 포트폴리오 첫인상 고치기 (2026-12-29)

- **왜:** README와 소개 화면의 설명과 사진이 12월 20일 상태에 머물러 있었다. 체험 계정으로 일정 메뉴를 누르면 빨간 오류만 나왔다.
- **체험 계정의 일정 화면:** 서버의 403 차단은 그대로 두고, 화면은 막은 이유와 예시 그림 두 장을 보여 준다(`MeetupGate.jsx`). `/meetups` 아래 네 주소에 모두 적용된다. 그림은 `public/examples/`에 있다. `public/about/`에 두면 nginx의 `/about` 주소와 겹치므로 쓰지 않는다.
- **소개 화면:** 기능 9개와 문제 해결 6개를 지금 상태로 고쳐 쓰고, 문제 해결을 배포 순서보다 앞으로 옮겼다.
- **README:** 기능, 문제 해결, 시험 개수, 사진 6장을 새로 고쳤다. 사진은 임시 DB에 예시 자료를 넣고 찍었다. `src/main/reactapp/README.md`는 예전 프로젝트 설명이라 짧은 안내로 바꿨다.
- **사실 대조:** 적은 내용을 코드와 대조해 과장되거나 틀린 문구 11개를 고쳤다. 예를 들어 로그인 시도 제한은 nginx 뒤라 사실상 이메일별이고, SQL은 배포 스크립트에 들어 있지 않다.
- **확인:** 서버 시험 54개, 화면 시험 50개, 화면 빌드 통과. PC와 휴대폰(375px) 크기에서 체험 계정 안내와 소개 화면을 확인했다.
- **배포:** 2026-12-29에 WSL에 배포했다(백업 `/home/magnoria/deploy-20261229_003445`). Vercel에도 배포했다. 로그인이 만료되면 Claude 앱의 Bash가 아니라 터미널에서 `npx vercel@latest login`을 실행한다. 앱의 Bash에서는 로그인 파일이 저장되지 않는다. 서버 코드와 DB는 바뀌지 않았다.

### 66. 앱처럼 설치하기 (PWA, 2026-12-29)

- **왜:** 휴대폰에서 앱처럼 쓰고 싶었다. Flutter로 만들면 화면을 모두 새로 짜야 해서, 지금 React 화면을 그대로 쓰는 PWA를 먼저 골랐다.
- **무엇을:** 휴대폰 홈 화면이나 PC에 설치하면 주소창 없이 앱처럼 열린다. 이름, 아이콘, 색은 `public/manifest.json`에 있다. 메뉴는 "도구 → 📲 앱으로 설치"이고 로그인하지 않아도 보인다. 앱으로 열면 버튼을 숨긴다.
- **설치 버튼:** 크롬과 엣지는 설치 신호(`beforeinstallprompt`)를 보관했다가 버튼을 누를 때 설치 창을 띄운다. 신호가 없는 아이폰 등에는 브라우저에 맞는 방법을 글로 보여 준다. 카카오톡 같은 앱 안에서 열었으면 다른 브라우저로 열라고 안내한다.
- **서비스 워커는 넣지 않았다:** 지금 크롬은 없어도 설치된다. 화면을 저장해 두면 배포한 뒤에도 옛 화면이 나올 수 있어, 푸시 알림을 만들 때 넣기로 했다.
- **nginx를 바꾸지 않으려고** 파일 이름을 `.webmanifest`가 아니라 `manifest.json`으로 했다.
- **아이콘:** `python deploy/wsl/make-app-icons.py`(Pillow 필요)가 여우 캐릭터로 4장을 만든다. 휴대폰이 옛 아이콘을 계속 쓸 수 있으므로 **그림을 바꾸면 파일 이름의 `v1`도 올린다**(`manifest.json`, `index.html`도 함께).
- **검토에서 고친 것:** 빠르게 두 번 누르면 설치 창 뒤에 안내 글까지 열리던 문제, 안내가 열려 있으면 설치 창이 한 번에 뜨지 않던 문제, 화면 낭독기가 안내를 읽지 못할 수 있던 문제, 실제 메뉴 이름과 다르던 안내 문구.
- **확인:** 화면 시험 55개, 화면 빌드 통과. 크롬 159의 설치 조건 검사에서 오류가 없고 설치 신호가 오는 것, 앱 창에서 버튼이 숨는 것, 휴대폰 크기(375px)에서 넘치지 않는 것을 확인했다. 배포한 뒤 안드로이드 휴대폰에서 설치되는 것을 확인했다. 아이폰에서는 설치해 보지 않았다.
- **배포:** 2026-12-29에 WSL과 Vercel에 배포했다. 실제 사이트 주소에서도 설치 조건 검사에 오류가 없고 설치 신호가 왔다. WSL 백업은 `/home/magnoria/deploy-20261229_070630`이다. 서버 코드, DB, 서버 설정은 바뀌지 않아 SQL은 필요 없다.
- **한계:** PC가 꺼지면 앱도 열리지 않는다. 앱을 닫았을 때 오는 푸시 알림은 없다. 아이폰에서는 설치한 뒤 다시 로그인해야 할 수 있다.
- 새 파일: `manifest.json`, `public/icons/`, `appInstall.js`, `InstallAppButton.jsx`, `appInstall.test.js`, `make-app-icons.py`. 고친 파일: `index.html`, `main.jsx`, `Layout.jsx`, `styles.css`.

### 67. 휴대폰 푸시 알림과 관리자 알림 보내기 (2026-12-29)

- **왜:** 알림 종은 사이트를 열어야만 보였다. 앱을 닫아 두어도 알림이 휴대폰에 뜨게 했다.
- **회원 화면:** 설치한 앱을 처음 열면 알림을 받을지 묻는다. 메뉴의 "도구 → 이 기기로 알림 받기"로도 켜고 끈다. 아이폰은 iOS 16.4 이상에서 홈 화면에 추가한 앱으로 열어야 한다. 체험 계정은 쓸 수 없다.
- **관리자 화면 `/admin/notify`:** 제목(40자)과 내용(150자)을 써서 전체 회원이나 고른 회원에게 보낸다. 알림 종과, 알림을 켠 기기에 함께 뜬다. 체험 계정에는 가지 않는다. 최근 20개를 보여 주고, 활동 기록에 `NOTIFY_SEND`로 남는다. 보내기 직전에 DB에서 지금도 관리자인지 다시 확인한다.
- **보내는 방법:** 웹 표준 Web Push다. Firebase 가입이나 새 라이브러리 없이 `WebPush.java`가 JDK 기능만으로 암호화(RFC 8291)와 서명(RFC 8292)을 한다. `NotificationService`가 알림을 저장하고, 저장이 확정된 뒤에만 `PushService`의 별도 일꾼 4개가 보낸다.
- **요청:** `GET /api/me/push`(공개 키), `POST /api/me/push`(기기 등록), `GET·POST /api/admin/announcements`, `GET /api/admin/announcements/recipients`.
- **보안:** 알려진 푸시 서버 주소만 받는다. 기기 주소는 로그에 남기지 않는다. 회원당 기기는 10대까지다. 로그아웃하거나 다른 회원이 로그인하면 그 기기의 알림을 끊고 떠 있던 알림도 치운다. 비밀번호를 바꾸면 모든 기기를 끊고, 그 전에 받은 토큰의 등록은 401로 거절한다(`users.password_changed_at`).
- **서비스 워커 `public/sw.js`:** 화면 파일을 저장하지 않으므로 배포 뒤 옛 화면이 나오지 않는다.
- **배포 순서:** ① `sql/2026-12-29_push_subscriptions.sql` ② `06-push-setup.sh`(키 한 쌍을 만들어 `boardspring.env`에 넣음, 값은 출력하지 않고 이미 있으면 그대로 둠) ③ WSL 배포 ④ Vercel 배포. 키가 없으면 기능이 꺼지고 버튼도 숨는다. **키를 바꾸면 모든 회원의 기기를 다시 등록해야 한다**(앱을 열면 저절로 된다).
- **검토에서 고친 것:** 비밀번호를 바꿔도 잃어버린 휴대폰이 1시간 안에 스스로 다시 등록되던 문제, 로그아웃하다 앱이 닫히면 알림이 계속 오던 문제, 확인 알림이 모든 기기에 가던 문제, 로그인이 만료되면 알림을 끌 수 없던 문제, 만료된 채 알림을 누르면 가려던 화면을 잃던 문제, 관리자가 502 뒤에 같은 알림을 두 번 보낼 수 있던 문제 등.
- **확인:** 서버 시험 63개, 화면 시험 65개, 화면 빌드 통과. 임시 서버와 크롬에서 실제 구글 푸시 서버를 거쳐 알림이 온 것, 화면을 닫은 동안에도 온 것, 로그아웃한 기기가 다음 발송 때 표에서 지워지는 것, 비밀번호 변경 뒤 옛 토큰이 막히는 것을 확인했다. 배포한 뒤 사용자의 안드로이드 폰에서도 알림이 잘 오는 것을 확인했다. 아이폰은 확인하지 않았다.
- **배포(2026-12-29):** 위 순서대로 WSL(백업 `/home/magnoria/deploy-20261229_073912`)과 Vercel `boardspring-wsl`에 배포했다. 실제 사이트에서 임시 관리자 계정으로 알림을 켜고 보내, PC 크롬에 도착하는 것을 확인했다. 임시 계정과 기록은 지웠다.
- **한계:** PC가 꺼져 있으면 가지 않는다. 휴대폰이 꺼져 있으면 하루까지만 기다린다. 보내기에 실패하면 다시 보내지 않지만 알림 종에는 남는다.
- 새 파일: `WebPush`, `PushService`, `PushController`, `PushSubscription(Repository)`, `Announcement(Repository, Service)`, `AdminAnnouncementController`, 시험 `WebPushTests`·`PushFlowTests`·`push.test.js`, `sw.js`, `utils/push.js`, `utils/afterLogin.js`, `PushControl.jsx`, `AdminNotifyPage.jsx`, `adminNotify.css`, `06-push-setup.sh`.

### 68. 공유 노트 내리기 (2026-12-30)

- **왜:** 회원이 부적절한 노트를 공유해도 관리자가 내릴 방법이 없었다.
- **관리자:** 공유 노트를 열고 "이 노트 내리기"를 눌러 이유(100자까지)를 적는다. 이유는 작성자에게 그대로 보인다. 내린 노트는 공유 노트 목록 위 "관리자가 내린 노트"에 모이고, 거기서 "다시 허용"할 수 있다.
- **내리면:** 목록, 상세, 댓글, 다른 회원이 저장한 목록에서 바로 사라진다. 노트와 댓글은 지워지지 않는다. 작성자는 자기 노트를 계속 읽고 고칠 수 있지만 다시 공유할 수는 없다(409). 알림 종과 휴대폰 알림으로 이유를 알린다.
- **다시 허용해도 저절로 공개되지 않는다.** 그사이 작성자가 비공개로 고친 내용이 나가면 안 되기 때문이다. 작성자가 직접 다시 공유한다.
- **요청(관리자만):** `GET /api/admin/shared-notes/blocked`, `PUT /api/admin/shared-notes/{id}/block`(이유), `DELETE /api/admin/shared-notes/{id}/block`. 할 때마다 DB에서 지금도 관리자인지 확인한다. 활동 기록에 `NOTE_TAKE_DOWN`, `NOTE_ALLOW`로 남는다.
- **동시에 일어나도 풀리지 않게:** 공유 켜기와 내리기는 같은 줄을 잠그고 차례로 처리한다. 노트 수정은 바뀐 열만 저장하므로(`@DynamicUpdate`) 내린 표시를 옛 값으로 덮지 않는다.
- **검토에서 고친 것:** 내린 뒤 작성자가 바꾼 제목이 관리자에게 보이던 문제(내린 때의 제목을 따로 저장), 같은 노트의 알림을 다시 눌러도 화면이 그대로이던 문제, 쓰던 글이 안내를 가리던 문제, 목록을 못 불러왔을 때 "0개"로 보이던 문제.
- **확인:** 서버 시험 67개, 화면 시험 65개, 화면 빌드 통과. 임시 서버의 브라우저에서 내리기, 알림, 다시 허용, 다시 공유, 휴대폰 너비를 확인했다.
- **배포(2026-12-30):** ① `sql/2026-12-30_shared_note_takedown.sql` ② WSL(백업 `/home/magnoria/deploy-20261230_130719`) ③ Vercel `boardspring-wsl` 순서로 배포했다. 실제 사이트에서 임시 계정 2개로 내리기, 재공유 거절(409), 알림, 다시 허용, 다시 공유를 확인하고 계정과 기록을 지웠다.
- **한계:** 작성자가 같은 내용을 새 노트로 만들어 공유하는 것은 막지 못한다. 그때는 다시 내려야 한다.
- 새 파일: `SharedNoteModerationService`, `AdminSharedNoteController`, 시험 `SharedNoteTakedownTests`. 고친 파일: `MemberNote`, `MemberNoteRepository`, `MemberNoteController`, `NotificationType`, `NotificationService`, `SharedNotesPage.jsx`·`.css`, `MemberNotesPage.jsx`, `AdminActivityPage.jsx`, `notification.js`, `styles.css`.

### 69. 배포 전에 테스트 자동 실행 (2026-12-30)

- **왜:** `build.ps1`이 테스트를 건너뛰고(`-x test`) jar를 만들어서, 고장 난 코드도 배포될 수 있었다.
- **무엇을:** `build.ps1`이 화면 테스트(몇 초) → 서버 테스트(2~4분) → jar → React 빌드 순서로 실행한다. 하나라도 실패하면 멈춘다. `deploy-all.ps1`도 함께 멈추므로 서버와 Vercel은 이전 버전 그대로다.
- **화면 테스트만 따로:** `src/main/reactapp`에서 `npm test`. 이번에 `package.json`에 명령을 넣었다.
- **`clean test bootJar`로 합치지 않은 이유:** 시험해 보니 Gradle이 테스트가 끝나기 전에 jar를 만들어, 테스트에 실패해도 jar가 남았다. 그 상태에서 `03-deploy.sh`만 실행하면 올라갈 수 있어 `clean test`와 `bootJar`를 따로 실행한다.
- **실패하면:** 서버 테스트는 `build/reports/tests/test/index.html`, 화면 테스트는 콘솔의 expected(기대값)와 actual(실제값)을 본다.
- **확인:** 저장소 복사본과 가짜 배포 단계로 시험했다. ① 화면 테스트를 일부러 틀리게 하면 배포 전에 멈춤 ② 서버 테스트를 틀리게 하면 멈추고 jar도 남지 않음 ③ 모두 통과하면 배포 단계까지 감. 명령을 나눈 뒤의 ②, ③은 서버 테스트 하나만으로 다시 확인했다. 실제 배포로는 아직 실행하지 않았다.
- **한계:** `03-deploy.sh`나 `vercel-deploy.ps1`만 따로 실행하면 테스트하지 않고 마지막 빌드 결과를 올린다. 테스트는 메모리 DB(H2)를 쓰므로 PostgreSQL에서만 나는 문제는 잡지 못한다.
- 고친 파일: `build.ps1`, `package.json`.
