# 실행과 배포

## 폴더

```
backend/    Spring Boot (Java 17)
frontend/   Next.js (TypeScript)
nginx/      배포용 nginx 설정과 검사
analysis/   추천 실험 (Python 노트북)
scripts/    향수 데이터 가져오기
docs/       문서
```

## 내 컴퓨터에서 실행

필요한 것: JDK 17 이상, Node.js 20.9 이상, Docker

**1. 로그인 키 준비**

`backend/application-secret.example.yml`을 같은 폴더에 `application-secret.yml`로 복사하고 카카오와 구글 키를 채웁니다. 이 키가 없으면 백엔드가 켜지지 않습니다. Gemini 키는 없어도 켜지고, 향 상담이 낱말 규칙으로 답합니다. 이 파일은 깃허브에 올라가지 않습니다.

| 서비스 | 돌아올 주소 (Redirect URI) | 받는 정보 |
|---|---|---|
| 카카오 디벨로퍼스 | `http://localhost:3000/login/oauth2/code/kakao` | 닉네임만 |
| Google Cloud Console | `http://localhost:3000/login/oauth2/code/google` | `profile`만 (이메일은 받지 않음) |

카카오는 카카오 로그인과 Client Secret을 켜야 합니다.

**2. DB와 백엔드**

```bash
docker compose up -d     # PostgreSQL
cd backend
./gradlew bootRun        # Windows: .\gradlew.bat bootRun
```

http://localhost:8080/api/health 에서 `{"status":"UP","database":"UP"}`이 보이면 됩니다. 처음 켤 때는 향수 480개를 넣느라 시간이 걸립니다.

**3. 프론트엔드**

```bash
cd frontend
npm install
npm run dev              # http://localhost:3000
```

브라우저가 `/api/...`로 보낸 요청은 Next.js가 백엔드로 넘깁니다. 주소가 같아서 CORS 설정이 필요 없습니다. 백엔드 주소가 다르면 `.env.example`을 `.env.local`로 복사해 `BACKEND_URL`을 고칩니다.

**관리자 만들기**: 관리자로 바꾸는 화면은 없고 DB에서 직접 바꿉니다. 다시 로그인하지 않아도 바로 적용됩니다.

```sql
update users set role = 'ADMIN' where id = 1;
```

## 테스트

```bash
cd backend && ./gradlew test                                          # Docker가 켜져 있어야 함
cd frontend && npm run lint && npm run typecheck && npm test && npm run build
node --test scripts/*.test.mjs                                        # 저장소 루트에서
sh nginx/test.sh                                                      # Docker가 켜져 있어야 함
```

- 백엔드 DB 테스트는 Testcontainers가 따로 띄운 PostgreSQL 16에서 돌아서, 로컬 DB는 건드리지 않습니다.
- PR을 열거나 main에 올리면 GitHub Actions가 위 검사를 모두 돌립니다.

## 배포

서버 한 대에 nginx, 프론트엔드, 백엔드, PostgreSQL을 띄웁니다. 밖에서는 nginx(80, 443)만 접속할 수 있습니다.

**1. 환경변수**: `.env.prod.example`을 `.env.prod`로 복사해 채웁니다. 값마다 설명이 적혀 있습니다. 카카오와 구글에는 `{SITE_URL}/login/oauth2/code/kakao`, `.../google`을 추가합니다.

**2. 인증서**: nginx를 켜기 전에 Let's Encrypt에서 받습니다.

```bash
sudo certbot certonly --standalone -d 도메인
```

nginx는 켜질 때 `SITE_URL`의 인증서가 있으면 https로, 없으면 http로 켜집니다. 로그인 쿠키는 https로만 보내므로, 인증서 없이 도메인으로 접속하면 로그인이 되지 않습니다. 자동 갱신도 80 포트를 쓰므로, 갱신하는 동안 nginx를 잠깐 멈췄다 켜도록 certbot의 pre-hook과 post-hook을 넣어 둡니다.

**3. 켜기**

```bash
sudo docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

빈 DB에 향수를 다 넣은 뒤에 nginx가 열리므로, 처음에는 명령이 오래 걸립니다.

**운영할 때 알아둘 것**

- **새 버전**: 새 코드를 받고 같은 명령을 다시 실행합니다. 로그인은 유지되지만, 백엔드가 다시 켜지는 동안 잠깐 접속되지 않습니다.
- **끄기**: `up -d --build` 대신 `down`. `-v`를 붙이면 DB까지 지워집니다.
- **메모리**: 컨테이너 한도를 합쳐 1.5GB입니다. 2GB 서버에서 빌드하려면 스왑을 2GB쯤 잡습니다.
- **다시 빌드해야 하는 값**: `SITE_URL`, `OPERATOR_NAME`, `CONTACT_EMAIL`, `POLICY_DATE`는 빌드할 때 화면에 들어갑니다.

**요청 제한**

| 대상 | IP마다 |
|---|---|
| 화면과 API | 1초 20번 |
| 향 상담, 추가 요청, 만족도 (합쳐서) | 1분 20번 |
| 본 향수 기록 | 1분 30번 |
| 로그인 시작 | 1분 20번 |
| 향 상담 하루 횟수 (백엔드가 셈) | 하루 100번 |
