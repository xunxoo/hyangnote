# 향노트 개발 문서

실행 방법, API, 데이터, 추천 실험을 자세히 적은 문서입니다. 프로젝트 소개는 [README](../README.md)에 있습니다.

## 폴더 구조

```
hyangnote/
├── backend/             Spring Boot (Java 17, Gradle, JPA, PostgreSQL)
├── frontend/            Next.js (App Router) + TypeScript + Tailwind CSS + shadcn/ui
├── nginx/               배포용 nginx 설정
├── docker-compose.yml   로컬 개발용 PostgreSQL
└── docker-compose.prod.yml   배포용 (nginx, 프론트, 백엔드, PostgreSQL)
```

## 로컬 실행

필요한 것: JDK 17 이상, Docker Desktop

```bash
# 1. PostgreSQL 띄우기 (저장소 루트에서)
docker compose up -d

# 2. 백엔드 실행
cd backend
./gradlew bootRun        # Windows: .\gradlew.bat bootRun

# 3. 연결 확인
curl http://localhost:8080/api/health
# {"status":"UP","database":"UP"}
```

DB 접속 정보는 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` 환경변수로 바꿀 수 있습니다.
값이 없으면 `docker-compose.yml`과 같은 로컬 기본값을 씁니다.

## DB 변경 방법

테이블은 Flyway가 `backend/src/main/resources/db/migration`의 SQL 파일로 만듭니다. 서버가 시작될 때 아직 적용하지 않은 파일을 버전 순서대로 적용합니다.
JPA는 엔티티와 테이블이 맞는지 검사만 하므로(`ddl-auto: validate`), 엔티티만 고치면 서버가 뜨지 않습니다.

- 새 테이블이나 컬럼은 `V2__add_member.sql`, `V3__...sql`처럼 **다음 번호의 새 SQL 파일**로 추가하고, 엔티티도 같이 고칩니다.
- 이미 적용된 파일(V1 등)은 고치지 않습니다. 고치면 Flyway가 체크섬이 다르다며 서버를 멈춥니다.
- 로컬 DB를 처음부터 다시 만들려면 `docker compose down -v` 후 `docker compose up -d` (향수 데이터는 서버가 CSV에서 다시 넣습니다).

## 간편 로그인 설정 (카카오·구글)

아이디·비밀번호 가입은 없고 카카오·구글 간편 로그인만 씁니다. 키가 없으면 백엔드가 뜨지 않습니다.

1. `backend/application-secret.example.yml`을 같은 폴더에 `application-secret.yml`로 복사하고 키 4개를 채웁니다. 이 파일은 `.gitignore`에 있어서 깃허브에 올라가지 않습니다. (배포 때는 같은 이름의 환경변수로 넣습니다)
2. 카카오 디벨로퍼스
   - 카카오 로그인 활성화, Client Secret 활성화
   - 리다이렉트 URI: `http://localhost:3000/login/oauth2/code/kakao`
   - 동의항목: **닉네임(profile_nickname)만** 켭니다
3. Google Cloud Console (OAuth 클라이언트, 웹 애플리케이션)
   - 승인된 리디렉션 URI: `http://localhost:3000/login/oauth2/code/google`
   - 범위는 `profile`만 씁니다 (이메일을 받지 않음)
4. 백엔드와 프론트엔드를 띄우고 http://localhost:3000/login 에서 로그인합니다.

동작 방식:

- 로그인 버튼은 `/oauth2/authorization/{kakao|google}`로 가고, 카카오·구글은 로그인 후 `/login/oauth2/code/{kakao|google}`로 돌려보냅니다. 둘 다 프론트(3000) 주소이고 Next.js가 백엔드로 넘깁니다(`next.config.ts`의 rewrites). 그래서 로그인 쿠키가 프론트 주소에 생깁니다.
- 로그인 상태는 세션(HttpOnly 쿠키 `JSESSIONID`)으로 14일 동안 유지합니다(`application.yml`의 `server.servlet.session`). 쿠키 기간은 로그인할 때 정해져서, 계속 써도 14일 뒤에는 다시 로그인합니다. 세션은 DB(`spring_session`, Spring Session JDBC)에 있어서 백엔드를 다시 켜도 유지되고, 로그아웃하거나 탈퇴하면 지워집니다(탈퇴는 다른 기기의 세션까지).
- 로그아웃·탈퇴처럼 상태를 바꾸는 요청은 CSRF 토큰이 필요합니다. 서버가 준 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보냅니다 (`frontend/lib/auth.ts`).
- 탈퇴할 때 카카오·구글 연결 끊기는 로그인 때 받은 토큰이 서버 메모리에 있고 만료되지 않았을 때만 됩니다. 백엔드를 다시 켰거나 토큰이 만료된 뒤에 탈퇴하면 회원 정보만 지워지고, 연결은 회원이 카카오·구글 계정 설정에서 직접 끊어야 합니다.
- 관리자 권한(ADMIN)은 주는 화면이나 API가 없어서 DB에서 직접 바꿉니다: `update users set role = 'ADMIN' where id = ...;` 요청마다 DB의 role을 보므로 바꾸면 다시 로그인하지 않아도 바로 적용됩니다.

## 프론트엔드 실행

필요한 것: Node.js 20.9 이상. 백엔드를 먼저 켜 둡니다(위 "로컬 실행").

```bash
cd frontend
npm install                      # 처음 한 번
cp .env.example .env.local       # 백엔드 주소가 localhost:8080이 아니면 BACKEND_URL을 고칩니다 (기본값이 같으면 생략 가능)
                                 # 배포할 때는 빌드와 실행 모두 SITE_URL에 사이트 주소(https://...)를 넣습니다
npm run dev                      # http://localhost:3000
```

| 화면 | 주소 |
|------|------|
| 메인 (취향 테스트·향 상담 버튼, 향수 10개: 아래 "향수 순서", 시간에 따른 향) | `/` |
| 향수 목록 (검색, 브랜드·계열·계절·성별 필터, 페이지) | `/perfumes?q=santal&family=Wood+%26+Root&season=autumn&page=2` |
| 향수 상세 (노트, 계열, 계절, 향 느낌, 찜, "가지고 있어요", 공식 사이트 보기, 비슷한 향수) | `/perfumes/{id}` |
| 취향 유형 소개 (결과의 "공유하기"로 보내는 화면. 주소에는 유형만) | `/taste/types/{유형 id}` |
| 내 향노트 (내 정보, 나의 향, 찜한 향수, 가지고 있는 향수, 회원 탈퇴) | `/me` |
| 향수 추가 요청 (로그인 없이) | `/perfumes/request` |
| 관리자: 추가 요청, 모든 향수 검색·추가·수정·삭제 | `/admin` |
| 관리자: 추천 만족도 | `/admin/feedback` |

- 브라우저에서 `/api/...`로 보낸 요청은 Next.js가 `BACKEND_URL`(기본 `http://localhost:8080`)로 넘깁니다(`next.config.ts`의 rewrites). 같은 주소라서 CORS 설정이 필요 없습니다.
- 화면은 서버 컴포넌트에서 백엔드를 직접 불러 그립니다. 검색·필터·페이지는 주소(쿼리)로 바뀌어서 새로고침하거나 링크를 공유해도 같은 화면이 나옵니다.
- 공유: 결과 화면의 "공유하기"는 휴대폰과 태블릿에서 공유 창을 열고, PC이거나 공유 창을 쓸 수 없으면 링크를 복사합니다(`frontend/lib/share.ts`). 링크를 보낼 때 나오는 그림(1200x630)은 `public/images/og`에 유형마다 한 장, 나머지 화면은 `default.jpg`입니다. 유형 이름이나 사진을 바꾸면 그림도 다시 만들어야 합니다. 그림 주소는 `SITE_URL`(빌드와 실행 때 모두 필요, 없으면 `http://localhost:3000`)로 만듭니다.
- 디자인: 흰 바탕에 검정 글씨, 직각 모서리, 본문 Pretendard와 제목 Gowun Batang (`frontend/app/globals.css`).
  향수 사진은 계열(병 모양)과 첫 재료(액체 색)로 고른 병 사진이고(`frontend/lib/perfume-image.ts`), 계절·시간대·향 느낌은 한글로 보여줍니다.
  재료 사진은 217장입니다(노트 → 사진: `frontend/lib/note-images.ts`의 처음 27개와 `note-photos.json`의 299개). 서비스 노트 331개 중 사진이 없는 것은 감, 히아신스뿐입니다. 카드에는 익숙한 재료(`common`)를 먼저 고르고, 병 액체 색은 처음 27개 재료로만 정합니다(`perfume-image.test.ts`가 480개 병이 그대로인지 확인).
  취향 유형 사진은 `public/images/types` 9장입니다.
- 확인: `npm run lint`, `npm run build`

## 배포 (서버 한 대, Docker)

`docker-compose.prod.yml`이 nginx, 프론트, 백엔드, PostgreSQL 16을 띄웁니다. 밖에서는 nginx(80)만 접속됩니다.

```bash
cp .env.prod.example .env.prod   # 값을 채웁니다. 저장소에 올리지 않습니다
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

- **처음 켤 때**: 빈 DB에 향수 480개를 넣은 뒤에 nginx가 열립니다. 그때까지 명령이 끝나지 않는 것이 정상입니다.
- **새 버전 올리기**: 새 코드를 받고 같은 명령을 다시 실행합니다. 로그인은 풀리지 않지만, 백엔드가 다시 켜지는 동안은 잠깐 접속되지 않습니다.
- **`SITE_URL`, 운영자 이름, 이메일, 시행일은 빌드할 때 화면에 들어갑니다.** 바꾸면 `--build`로 다시 켭니다.
- **메모리**: 컨테이너 한도의 합이 1.5GB라 2GB 서버에서 돕니다. 빌드는 메모리를 더 쓰므로 2GB 서버에서 빌드하려면 스왑을 2GB쯤 잡거나, 다른 컴퓨터에서 빌드한 이미지를 옮깁니다.
- **https**: 도메인과 인증서가 생기면 `nginx/default.conf`의 주석과 compose의 443 포트, 인증서 볼륨을 엽니다. 로그인 쿠키는 https로만 보내므로 그 전에 http 주소로 접속하면 로그인이 되지 않습니다(`localhost`는 예외).
- **RDS**: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 바꾸고 compose에서 `postgres` 서비스와 `depends_on`을 지웁니다.
- **요청 제한** (`nginx/default.conf`): IP마다 화면과 API는 1초 20번, 향 상담·추가 요청·만족도는 합쳐서 1분 20번, 본 기록은 1분 30번, 로그인은 1분 20번입니다. 잠깐 몰리는 것은 받아 줍니다. nginx는 하루 횟수를 셀 수 없어서, 향 상담의 IP당 하루 100번은 백엔드가 셉니다(`application-prod.yml`).
- **끄기**: 같은 명령의 `up -d --build` 대신 `down`. `-v`를 붙이면 DB까지 지워지니 붙이지 않습니다.

## 향수 데이터

데이터 출처: Scento (CC BY 4.0), https://github.com/Scento-com/perfume-dataset
Attribution: Scento — https://www.scento.com/perfume-database
변경 사항: 형식을 이 프로젝트 CSV에 맞게 바꾸고, 노트 이름을 한글로 옮겼습니다(원래 영어 이름과 노트 묶음은 `notes_dictionary.csv`). Scento의 1,479개 중 국내에서 알려진 480개만 서비스에 남겼습니다. 노트에서 찾은 향 느낌을 더한 "들어 있는 향"(`perfume_contains.csv`)과, 향수마다 성별·먼저 추천 표시(`consult_pool.csv`)를 따로 만들었습니다.

- **원본과 서비스 데이터**: 받은 원본 1,479개는 `analysis/data/perfumes_1479.csv`(노트 사전 `notes_dictionary_420.csv`)에 두고, 실험 노트북(01~05)은 이 원본을 읽습니다. 서버의 `backend/src/main/resources/data/`에는 480개(노트 331개)만 있습니다. 원본을 다시 받으려면 `node scripts/import-scento.mjs`, 서비스 파일을 다시 만들려면 `analysis`에서 `python retag/consult_pool.py <국내 목록 CSV>` 다음 `python retag/contains.py`.
- **480개 고르는 방법**: 인기 순위가 있는 613개 중 상위 500개(순위 880까지) + 순위 밖이지만 한국에서 유명해서 직접 고른 것(Dior Sauvage, Diptyque Do Son, CK One 등, `consult_pool.py`의 `KOREA`) + 국내에서 잘 알려진 향수 목록에 있는 239개를 모으고, 두 묶음의 브랜드를 뺐습니다. 중동 계열 등 상담에서 뺀 20개(Armaf·Afnan·Lattafa·Ajmal·Rasasi·Al Haramain·Swiss Arabian·Arabian Oud·Orientica·Rayhaan·Khadlaj·Nabeel·French Avenue·Kajal·Widian·Gisada·Montale·Mancera·Kenneth Cole·Trussardi)와 국내에서 잘 모르는 23개(Tiziana Terenzi·Floris London·Zoologist Perfumes·Kayali·Roberto Cavalli·James Heeley·Jovoy Paris·Roja Parfums·Orto Parisi·Ormonde Jayne·Profumum Roma·Dsquared2·Nicolaï·Tauer Perfumes·Caron·Parfums Dusita·Carner Barcelona·Boucheron·Matière Première·Houbigant·Lalique·Rochas·Billie Eilish)입니다. 이름만 다르고 같은 향수 2개(Le Labo Noir 29 = Thé Noir 29, Jean Paul Gaultier Divine = Gaultier Divine)도 뺐습니다(`DUPLICATES`, 이미 있는 DB는 V12가 합칩니다). 국내 목록 308개 중 우리 데이터에 없는 69개(Chanel, Aesop, Tamburins, Clean 등)는 추가하지 않고 `analysis/popular/missing.csv`에 적었습니다(국내 목록 원본 파일은 저장소에 넣지 않습니다).

**향수 데이터의 기준은 DB입니다.** CSV는 DB에 향수가 하나도 없을 때 한 번만 읽습니다(`PerfumeCsvLoader`). 향수가 하나라도 있으면 아무것도 추가하거나 고치거나 지우지 않으므로, CSV를 고쳐도 이미 있는 DB에는 반영되지 않습니다. 향수는 관리자 화면에서 수정합니다.
처음 채울 때 읽는 파일: `perfumes.csv`(향수와 노트), `notes_dictionary.csv`(노트 묶음 `material_family`, 예: Wood, Floral), `consult_pool.csv`(성별, 먼저 추천, 직접 고친 주된 향), `perfume_contains.csv`(들어 있는 향), `brand_urls.csv`(브랜드 공식 사이트).
처음 들어온 480개와 관리자가 추가한 향수는 구분하지 않고 똑같이 다룹니다.

- 노트가 여러 개면 `;`로 구분합니다. 예: `베르가못;레몬`
- 공식 정보가 탑/미들/베이스를 나누지 않은 노트는 `unstaged_notes`(단계 없음) 열에 넣습니다.
- 쉼표가 들어간 칸은 큰따옴표로 감쌉니다. 예: `"이름, 부제"`
- 모르는 칸은 비워 둡니다. 형식이 잘못된 줄은 경고 로그를 남기고 건너뜁니다.
- 향 정보 열(`family, secondary_family, character, seasons, times_of_day, description`)은 Scento 값 그대로입니다(영어). Scento 인기 순위(`popularity_rank`)는 480개를 고를 때만 썼고 서비스에는 없습니다(원본 CSV에만 있음). 향 느낌·계절·시간대는 여러 개면 `;`로 구분합니다.
- **들어 있는 향** (`data/perfume_contains.csv`): 기존 태그(`character`)는 향수마다 4개 안팎의 주된 향만 있어서, 노트에 바닐라·통카빈 같은 단 재료가 있어도 `sweet`가 없는 향수가 많습니다(단 재료가 있는 672개 중 299개). 그래서 노트마다 향 느낌을 정한 규칙표(`analysis/retag/note_feel_rules.csv`, 노트 묶음 기본값 + 노트 117개는 따로 정함)로 노트에서 찾은 향을 기존 태그에 더했습니다. 향수당 평균 4.0개 → 8.4개. **향 상담에서 싫은 향을 뺄 때만** 쓰고, 추천·비슷한 향수·화면의 향 느낌은 기존 태그 그대로입니다. 노트에 단 재료가 없지만 달콤하기로 유명하거나 Scento 설명에 sweet가 나오는 인기 향수 10개(Baccarat Rouge 540, Angel Nova, Angel Elixir, Tuxedo 등)는 `sweet`를 직접 더했고 `manual` 열에 표시했습니다. 다시 만들려면 `analysis`에서 `python retag/retag.py` 다음 `python retag/contains.py`. 이 열은 Scento 데이터(CC BY 4.0)를 바탕으로 이 프로젝트가 더한 값입니다.
- **성별과 먼저 추천** (`data/consult_pool.csv`, 향수 480개 전부): 국내 목록에 있는 239개는 "먼저 추천"(`priority`)으로 표시합니다(아래 "향수 순서"). Mugler Angel은 상담에서 주된 향을 sweet, earthy, warm으로 직접 고친 값(`main_feels`)으로 씁니다(원본 `perfumes.csv`는 그대로). 성별(`male`, `female`, `unisex`)은 향의 느낌이 아니라 **브랜드가 누구용으로 파는지**입니다. 이름에 성별 단어(Homme, Femme, Her, Man 등)가 있으면 그것을 쓰고, 나머지는 브랜드 라인을 보고 정한 뒤 확신이 낮은 것은 판매처·브랜드 페이지를 웹에서 검색해 확인했습니다. 근거와 확신(`high` 438개 / `low` 42개, 확신 높음 기준 남성용 120, 여성용 175, 공용 143)을 함께 적었습니다 (판단 기록 `analysis/retag/gender_judgments.csv`). 확신이 낮은 성별은 공용처럼 다뤄 추천에서 빼지 않습니다.
- **공식 사이트** (`data/brand_urls.csv`): 브랜드의 공식 첫 화면 주소입니다. 한국 공식 사이트가 있으면 그것을, 없으면 글로벌 사이트를 넣었습니다(2026-12-23 확인). Cacharel과 Tommy Hilfiger는 확실한 주소를 찾지 못해 비워 두었습니다. 이미 있는 DB에는 V10 마이그레이션이 같은 값을 넣습니다. 상세 화면은 향수 주소, 없으면 브랜드 주소를 새 창으로 열고, 둘 다 없으면 버튼을 숨깁니다. Scento 주소인 `source_url`은 쓰지 않습니다.
- 한글 이름 열(`brand_ko, name_ko`)은 Scento에 없어서 직접 넣은 값입니다 (예: Le Labo → 르라보, Santal 33 → 상탈 33). 국내에서 흔히 부르는 이름이 있으면 그것을 썼고, 없으면 발음대로 옮겼습니다. Oud는 '우드'로 통일했습니다(톰 포드만 국내 공식 표기 '오드'). `import-scento.mjs`로 다시 받으면 기존 CSV에서 브랜드·이름이 같은 행의 한글 이름을 이어받고, 없는 향수는 개수를 알려 줍니다.

### 향수 순서

향수 찾기, 메인, 브랜드 화면, 취향 정보가 없을 때의 추천, 향 상담(조건이 똑같이 맞을 때)이 모두 이 순서 하나를 씁니다(`perfume/PerfumeOrder.java`).

1. 찜 많은 순. 찜이 5개(`app.popular-min-likes`)보다 적으면 0개로 봅니다. 관심 없음은 세지 않고, 찜을 취소하거나 탈퇴하면 빠집니다.
2. "먼저 추천"이 켜진 향수
3. 한국 날짜마다 바뀌는 섞기. 같은 날에는 순서가 같아 페이지를 넘겨도 겹치거나 빠지지 않습니다(그사이 찜 수가 기준을 넘나들면 바뀔 수 있습니다).

메인 제목은 나온 향수가 모두 찜 5개 이상이면 "지금 많이 찾는 향수", 아니면 "이런 향수는 어때요?"입니다.

### 향수 추가 요청과 관리자 화면

- **추가 요청**: 브랜드와 이름만 받습니다. 이미 있는 향수면(영어·한글, 띄어쓰기와 대소문자 무시) 저장하지 않고 링크를 보여줍니다. 같은 요청은 한 줄(`perfume_request`)로 합치고 횟수만 셉니다. 한 사람 하루 5개, 서버 전체 하루 200개까지이고(`app.perfume-request`), 하루 횟수는 메모리에만 두어 누가 요청했는지 DB에 남지 않습니다. 사람은 회원 번호, 로그인 안 했으면 무작위 번호 쿠키(`hn_vid`)로 구분합니다. 향수 상세, 향 상담, 추가 요청 중 처음 쓰는 곳에서 쿠키를 주고 첫 요청부터 그 번호로 셉니다(`user/Visitor.java`).
- **향수 추가** (`/admin`): 재료는 규칙표(`data/note_feel_rules.csv`, `analysis/retag/note_feel_rules.csv`의 복사본)에 있는 것만 고릅니다. 향 느낌은 규칙표로, 계열, 계절, 시간대는 재료가 많이 겹치는 향수 20개를 보고 미리 채웁니다. 제안이라 저장하기 전에 확인합니다(원래 482개로 재 보니 계열은 43%만 맞았습니다).
- **공식 사이트 주소**: 같은 화면에서 브랜드와 향수의 주소를 넣고 바꿉니다. `https://` 주소만 받습니다. 브랜드 주소는 그 브랜드의 모든 향수에 쓰입니다.
- **수정**: 모든 향수를 수정할 수 있습니다. 재료와 향 느낌이 그대로면 들어 있는 향은 다시 계산하지 않고, 화면에 없는 값(설명 등)은 그대로 둡니다.
- **삭제**: DB에서 지웁니다. 노트 연결, 비슷한 향수, 찜, 가지고 있는 향수, 본 기록도 함께 지워지고 되돌릴 수 없습니다. 그 향수로 끝났던 추가 요청은 다시 목록에 나옵니다. 취향 유형의 대표 향수는 브랜드·이름·농도로 찾으므로, 지우거나 이름을 고치면 대표에서 빠집니다.
- 거절한 요청은 따로 보고 되돌릴 수 있습니다.
- 바꾼 내용은 모든 화면에 바로 반영됩니다. 비슷한 향수는 저장이 끝난 뒤 뒤에서 다시 계산합니다.

### 찾는 향수 (여성용 / 남성용)

사람의 성별이 아니라 추천에서 어떤 향수를 볼지입니다(`user/PreferredGender.java`). 여성용이면 여성용과 공용, 남성용이면 남성용과 공용만 추천하고, "상관없어요"거나 고른 적이 없으면 거르지 않습니다.

- 취향 테스트의 첫 질문과 내 향노트에서 고릅니다. 유형 계산에는 쓰지 않고 취향 테스트의 대표 향수와 추천 향수, 나를 위한 추천, 향 상담에 씁니다.
- 결과의 대표 향수는 맞는 것만 남기고, 4개보다 모자라면 유형 중심에 가까운 맞는 향수로 채웁니다(같은 브랜드 1개, 추천 향수와 겹치지 않음). 누구나 보는 유형 소개 화면의 대표 향수는 거르지 않습니다.
- 로그인했으면 `users.preferred_gender`에, 안 했으면 브라우저(localStorage)에만 둡니다. 로그인하면 회원 정보로 옮기고, 이미 값이 있으면 덮어쓰지 않습니다.
- 향 상담은 문장에 받는 사람이 나오면 그것을 먼저 따릅니다. 친구처럼 성별을 알 수 없는 사람이면 저장한 값도 쓰지 않습니다(낱말로 찾습니다: `ScentMapRules.hasRecipient`). 결과 아래의 "여성용 / 남성용 / 전체"는 그 결과에만 쓰고 저장하지 않습니다.
- 향수 찾기의 성별 필터는 추천과 달리 누른 것만 정확히 나옵니다.

### 추천이 마음에 드는지

취향 테스트 결과, 향 상담 결과, 메인의 나를 위한 추천 아래에서 묻습니다. 기능, 답, 보여준 향수, 유형이나 상담 조건, 날짜만 저장하고(`recommendation_feedback`), 누가 답했는지와 상담 문장은 저장하지 않습니다.
같은 결과에는 한 번만 답할 수 있습니다. 누구인지 DB에 남기지 않으므로 서버는 그날 답한 결과를 메모리에만 두고, 그 뒤에는 브라우저 기억으로 막습니다. 한 사람 하루 20개, 서버 전체 하루 2,000개까지입니다(`app.feedback`).
만족도는 "마음에 들어요"의 비율입니다. 답이 20개보다 적으면 화면에 "아직 적어서 참고만"이라고 표시합니다.

### ERD

![ERD](images/erd.png)

<details>
<summary>모든 열 보기</summary>

| 테이블 | 열 | 종류 | 키 | 설명 |
|---|---|---|---|---|
| **brand** | `id` | bigint | PK |  |
|  | `name` | varchar | UK |  |
|  | `name_ko` | varchar |  | 한글 이름 (예: 르라보) |
|  | `official_url` | varchar |  | 공식 사이트 (https, 모르면 null) |
| **perfume** | `id` | bigint | PK |  |
|  | `brand_id` | bigint | FK |  |
|  | `name` | varchar |  |  |
|  | `concentration` | varchar |  | EDP, EDT 등 |
|  | `release_year` | int |  |  |
|  | `source_url` | varchar |  |  |
|  | `family` | varchar |  | 주 계열 (예: Wood & Root) |
|  | `secondary_family` | varchar |  | 보조 계열 |
|  | `character` | varchar |  | 향 느낌, ; 구분 |
|  | `seasons` | varchar |  | 계절, ; 구분 |
|  | `times_of_day` | varchar |  | 시간대, ; 구분 |
|  | `description` | varchar |  |  |
|  | `name_ko` | varchar |  | 한글 이름 (예: 상탈 33) |
|  | `gender` | varchar |  | FEMALE, MALE, UNISEX (확신이 낮으면 UNISEX) |
|  | `contained_feels` | varchar |  | 들어 있는 향, ; 구분 |
|  | `priority` | boolean |  | 먼저 추천 |
|  | `main_feels` | varchar |  | 상담용으로 직접 고친 주된 향 (없으면 null) |
|  | `official_url` | varchar |  | 공식 사이트의 향수 주소 (https, 없으면 null) |
| **note** | `id` | bigint | PK |  |
|  | `name` | varchar | UK |  |
|  | `material_family` | varchar |  | 노트 묶음 (예: Wood) |
| **perfume_note** | `id` | bigint | PK |  |
|  | `perfume_id` | bigint | FK |  |
|  | `note_id` | bigint | FK |  |
|  | `position` | varchar |  | TOP, MIDDLE, BASE, UNSTAGED |
| **similar_perfume** | `id` | bigint | PK |  |
|  | `perfume_id` | bigint | FK | 기준 향수 |
|  | `similar_perfume_id` | bigint | FK | 추천 향수 |
|  | `rank_no` | int |  | 1~20 |
|  | `score` | double |  |  |
|  | `overlap_notes` | varchar |  | 겹치는 노트, ; 구분 |
| **users** | `id` | bigint | PK |  |
|  | `provider` | varchar |  | KAKAO, GOOGLE |
|  | `provider_id` | varchar |  | 그 서비스의 회원 번호 |
|  | `nickname` | varchar |  |  |
|  | `role` | varchar |  | USER, ADMIN |
|  | `preferred_gender` | varchar |  | 찾는 향수: FEMALE, MALE, ANY (고른 적 없으면 null) |
|  | `created_at` | timestamptz |  | 가입일 |
| **taste_result** | `id` | bigint | PK |  |
|  | `user_id` | bigint | FK | 회원 (탈퇴하면 함께 삭제) |
|  | `type_id` | varchar |  | 유형 id (예: woody) |
|  | `answers` | varchar |  | 답 id, 질문 순서, ; 구분 |
|  | `created_at` | timestamptz |  |  |
| **perfume_reaction** | `id` | bigint | PK |  |
|  | `user_id` | bigint | FK | 회원 (탈퇴하면 함께 삭제) |
|  | `perfume_id` | bigint | FK |  |
|  | `reaction` | varchar |  | LIKE, DISLIKE |
|  | `created_at` | timestamptz |  |  |
| **owned_perfume** | `id` | bigint | PK |  |
|  | `user_id` | bigint | FK | 회원 (탈퇴하면 함께 삭제) |
|  | `perfume_id` | bigint | FK |  |
|  | `created_at` | timestamptz |  |  |
| **perfume_request** | `id` | bigint | PK |  |
|  | `request_key` | varchar | UK | 브랜드와 이름 (띄어쓰기 없이 소문자) |
|  | `brand` | varchar |  |  |
|  | `name` | varchar |  |  |
|  | `request_count` | int |  |  |
|  | `rejected` | boolean |  |  |
|  | `perfume_id` | bigint | FK | 추가한 향수 (아직이면 null) |
|  | `created_at` | timestamptz |  |  |
| **recommendation_feedback** | `id` | bigint | PK |  |
|  | `feature` | varchar |  | TASTE, CONSULT, HOME |
|  | `good` | boolean |  | 마음에 들어요면 true |
|  | `perfume_ids` | varchar |  | 보여준 향수 id, ; 구분 |
|  | `type_id` | varchar |  | 취향 유형 (TASTE, HOME) |
|  | `want` | varchar |  | 상담 조건 (CONSULT), ; 구분 |
|  | `avoid` | varchar |  |  |
|  | `seasons` | varchar |  |  |
|  | `target` | varchar |  | FEMALE, MALE, NONE |
|  | `created_on` | date |  |  |
| **perfume_view** | `id` | bigint | PK |  |
|  | `user_id` | bigint | FK | 회원이면 (탈퇴하면 함께 삭제) |
|  | `anonymous_id` | uuid |  | 비회원이면 무작위 번호 쿠키 |
|  | `perfume_id` | bigint | FK |  |
|  | `source` | varchar |  | SEARCH, SIMILAR, TASTE, HOME, RECOMMEND (모르면 비움) |
|  | `position` | int |  | 목록에서 몇 번째 (1부터) |
|  | `created_at` | timestamptz |  |  |

</details>

`users`는 (provider, provider_id) 조합이 유일합니다. `taste_result`는 로그인한 회원의 취향 테스트 결과입니다.
`perfume_reaction`은 (user_id, perfume_id)가 유일해서 한 향수에 반응이 하나만 있습니다(LIKE = 하트로 찜, DISLIKE = 추천 카드의 ×). `owned_perfume`(가지고 있는 향수)은 찜과 별개이고 찜 수에 세지 않습니다. `perfume_view`는 user_id와 anonymous_id 중 하나만 채웁니다(개인정보는 넣지 않음).

### API

| 주소 | 설명 |
|------|------|
| `GET /api/perfumes?q=&family=&season=&gender=&page=0&size=20` | 향수 목록 (페이지). `q`: 이름·브랜드 검색(영어·한글 모두, 대소문자와 띄어쓰기 무시: `상탈`, `santal`, `르 라보` 모두 Santal 33), `family`: 주 계열(Scento 이름, 예: `Wood & Root`), `season`: `spring`·`summer`·`autumn`·`winter`, `gender`: `FEMALE`·`MALE`·`UNISEX`(그 값인 향수만). 순서는 위 "향수 순서". `page`는 0부터, `size`는 1~100(기본 20). 응답: `content`(id, brand, name, concentration, releaseYear, family, familyCode, brandKo, nameKo), `page`, `size`, `totalElements`, `totalPages`, `popular`(이 페이지의 향수가 모두 찜 기준을 넘었는지). 목록 향수마다 `feel`(향 느낌 앞의 두 개로 만든 한 줄, 예: "포근하고 달콤해요.", 없으면 null)이 있음. |
| `GET /api/perfumes/{id}` | 향수 상세. `notes.top / middle / base / unstaged`, 주·보조 계열(`family`, `secondaryFamily`, 한글), 향 느낌(`character`), 계절(`seasons`), 시간대(`timesOfDay`), 설명(`description`), 성별(`gender`), 공식 사이트(`officialUrl`: 향수 주소, 없으면 브랜드 주소, 둘 다 없으면 null) 포함. 향 느낌·계절·시간대·설명은 Scento 원문(영어). 없는 id면 404 |
| `GET /api/perfumes/{id}/similar?limit=10` | 비슷한 향수. 아래 참고 |
| `GET /api/me` | 내 정보(`provider`: kakao·google, `nickname`, `role`, `createdAt`, `preferredGender`). 로그인 안 했으면 401 |
| `PUT /api/me/preferred-gender` | `{"gender": "FEMALE" \| "MALE" \| "ANY"}` 찾는 향수 정하기. `"ifEmpty": true`면 고른 적 없을 때만(로그인 전에 고른 값을 옮길 때). 204 |
| `POST /api/logout` | 로그아웃. CSRF 토큰 필요. 204 |
| `DELETE /api/me` | 회원 탈퇴: 카카오·구글 연결 끊기(가능할 때) + 회원 정보 삭제 + 로그아웃. CSRF 토큰 필요. 204 |
| `GET /api/taste-test/questions` | 취향 테스트 질문과 답 (`id`, `text`, `answers[].id`, `answers[].text`) |
| `POST /api/taste-test/result` | `{"answers": ["q1a2", ...]}` (질문마다 답 하나, `preferredGender`를 함께 보내면 대표 향수와 추천 향수에만 씀. 없으면 회원이 저장한 값) → 유형(`type`: id, name, description, 대표 향수 `representatives` 5개, 찾는 향수를 골랐으면 맞는 것만 4~5개), 추천 향수 `recommendations` 10개(결과 유형의 대표 향수는 빼고, 같은 브랜드 최대 2개. 개수와 상한은 config의 `recommend`), `saved`, `createdAt`. 로그인했으면 결과를 저장. CSRF 토큰 필요. 답이 빠지거나 겹치면 400 |
| `GET /api/taste-test/types/{id}` | 유형 소개 (공유 페이지 `/taste/types/{id}`용). 없는 유형이면 404 |
| `GET /api/me/taste-result` | 내 최근 취향 테스트 결과 (저장한 답으로 다시 계산). 로그인 필요, 없으면 404 |
| `PUT /api/me/reactions/{perfumeId}` | `{"reaction": "LIKE" \| "DISLIKE"}` 좋아요(화면의 하트)·관심 없음(추천 카드의 ×) (있으면 바꿈). 204 |
| `DELETE /api/me/reactions/{perfumeId}` | 반응 취소. 204 |
| `PUT`·`DELETE /api/me/owned/{perfumeId}` | 가지고 있는 향수에 넣기·빼기 (찜과 별개, 여러 번 보내도 같음). 204 |
| `GET /api/me/perfumes` | 내 향수 `liked`(하트로 찜), `disliked`(×), `owned`(가지고 있는 향수) (각각 최근 것부터) |
| `GET /api/me/recommendations?limit=10` | 나를 위한 추천 `perfumes`와 근거 `basis`(`TASTE_TEST`, `PERSONAL`, `NONE`). 아래 참고. `limit`은 1~config의 `max_limit` |
| `POST /api/perfumes/{id}/views` | `{"source": "SEARCH", "position": 3}` 본 향수 기록. 로그인 안 했으면 무작위 번호 쿠키(`hn_vid`, HttpOnly, 1년)로 남기고 없으면 새로 줌. 위치가 1~10000 밖이면 비움. 기록은 90일 보관(`app.view-retention-days`), 매일 새벽 4시에 지난 기록 삭제. 204 |
| `POST /api/consult` | 향 상담. `{"message": "엄마 줄 봄 향수, 너무 달지 않게"}` (앞뒤 공백을 빼고 1~200자, 아니면 400). Gemini는 문장에서 조건만 뽑고 향수는 서버가 고름(`analysis/05_gift_search.ipynb`의 방식 E, 3개, 같은 브랜드 1개, 피할 향이 "들어 있는 향"에 있는 향수는 넣지 않음, 후보는 DB의 모든 향수, 계절 → 원하는 느낌 겹치는 수 → 주 계열이 원하는 느낌과 맞는 것 → 위 "향수 순서"). 응답: `type`(`RECOMMEND`, `VAGUE`, `PERFUME_NAME`, `HEALTH`, `OFF_TOPIC`), `text`(서버가 만든 문장), `conditions`(`want`, `avoid`, `seasons`), `perfumes`(`perfume`: 목록과 같은 요약, `reason`: 겹친 향 느낌 문장; `RECOMMEND`일 때만. 들어 있는 재료 문장은 화면이 카드 재료 사진과 같은 재료로 붙임. 카드 재료는 찾는 향 느낌과 맞는 재료부터), `notices`(가격·지속력·파는 곳은 아직 정보가 없다는 안내, 계절을 풀었다는 안내). 받는 사람이 여자면(엄마 등) 남성용, 남자면(아빠 등) 여성용 향수를 뺌(공용과 확신 낮은 성별은 남김). 받는 사람의 성별은 성별이 분명한 말일 때만 정하고, 동생·친구·부모님·선생님·상사·애인처럼 알 수 없으면 보지 않음. Gemini는 문장에 실제로 나온 단서(`clues`: 받는 사람, 나이, 상황·장소·계절·날씨, 원하는 느낌, 싫은 향)도 돌려주고, `RECOMMEND`인데 단서가 하나도 없으면("좋은 향수 추천해줘") 서버가 `VAGUE`로 바꿔 되물음. 반대로 Gemini가 단서를 찾고도 `VAGUE`라고 하면 변환표로 한 번 더 보고, 변환표가 고르면 그 결과로 추천함(기록의 방식은 `RULE`, 이 답은 저장하지 않음). 503처럼 바로 실패하면 0.5초 뒤 한 번만 다시 부름(합쳐서 8초 안, 429는 다시 안 부름). Gemini를 못 쓰면(키 없음, 실패, 8초 초과, 429 뒤 10분, 서버 하루 450번 초과) 변환표와 낱말 규칙(건강 질문, 가격·지속력·파는 곳, 받는 사람, 싫은 향 표현)으로 고름. 프롬프트와 답 형식은 `backend/src/main/resources/consult/`의 `prompt.txt`, `schema.json`. 같은 문장의 Gemini 답은 30일 재사용. 방문자 한 명당(회원 번호, 로그인 안 했으면 `hn_vid` 쿠키이고 없으면 새로 줌) 하루 20번, 넘으면 429와 `text`. 배포(prod)에서는 IP 하나당 하루 100번도 함께 셈(`ip-daily-limit`). `message`와 함께 `preferredGender`(로그인 전 브라우저에 저장한 값)를 보내면 문장에 받는 사람이 없을 때 씀. 회원이 저장한 값이 있으면 그것이 먼저. **결과 화면에서 조건 바꾸기**: `message` 대신 `conditions`(`want`, `avoid`, `seasons`), `target`(`NONE`, `FEMALE`, `MALE`), `excludeIds`(이미 본 향수 id, 30개까지)를 보내면 Gemini 없이 그 조건으로 다시 고름(✕로 조건 빼기, 느낌 버튼, 다른 향수 보기. 기록하지 않음, 하루 20번과 따로 방문자당 하루 200번). `message`와 `conditions`는 둘 중 하나만 보내야 함(둘 다 또는 둘 다 없으면 400). 본 향수를 빼고 3개가 안 되면 남은 것과 "더 보여 드릴 향수가 없어요." 목록에 없는 값, `want` 5개 이상, `want`와 `avoid` 겹침은 400. 응답에 `target`도 있음. 화면은 `/consult`(문장은 주소에 넣지 않고, 결과는 탭 안 sessionStorage에 둠). 로그인 없이 가능, CSRF 토큰 필요. 기록(문장, 조건, 방식, 고른 향수, 걸린 시간)은 회원·방문자 번호 없이 90일 보관. 설정은 `application.yml`의 `app.consult`, 키는 `gemini.api-key`(배포 때는 환경변수 `GEMINI_API_KEY`) |
| `POST /api/feedback` | 추천이 마음에 드는지. `{"feature": "TASTE" \| "CONSULT" \| "HOME", "good": true, "perfumeIds": [1, 2]}`에 TASTE는 `typeId`, CONSULT는 `conditions`와 `target`을 더함. 로그인 없이 가능(HOME은 로그인 필요), CSRF 토큰 필요. 같은 결과에 다시 보내면 처음 답만 남음. 204, 하루 한도를 넘으면 429 |
| `GET /api/admin/feedback` | 관리자: 기능마다 최근 30일과 전체의 답한 수와 만족도(`scores`), 최근 "별로예요" 20개(`recentBad`) |
| `GET /api/admin/requests?rejected=false` | 관리자: 추가 요청 (많이 요청된 순). `POST /api/admin/requests/{id}/reject` 거절, `/restore` 되돌리기 (204) |
| `GET /api/admin/perfumes?q=&page=0` | 관리자: 모든 향수 20개씩 (`perfume`, `priority`, `likes`). `POST` 추가(201), `GET`·`PUT`·`DELETE /api/admin/perfumes/{id}` 수정할 값·수정·삭제 |

관리자 API는 요청마다 DB의 `role`을 확인하고, 관리자가 아니면 403입니다.
향수 조회, 취향 테스트, 본 향수 기록 API는 로그인 없이 쓸 수 있고, 나머지는 로그인해야 합니다(아니면 401). 상태를 바꾸는 요청(PUT, POST, DELETE)은 모두 CSRF 토큰이 필요하고, 없는 향수면 404입니다.
향수 화면 링크에 `?from=search&pos=3`처럼 붙이면 상세 화면이 본 향수로 기록하고 주소에서 지웁니다.

**나를 위한 추천**: 설정은 `backend/src/main/resources/recommend/recommend_config.json`(값은 아직 조정하지 않은 첫 값).
향수 특징은 취향 테스트와 같은 칸(계열·향 느낌·계절)을 쓰고, 사용자 벡터를 이렇게 만들어 코사인 유사도가 높은 순으로 고릅니다.

```
u = a × 취향 테스트 특징 + (1 − a) × Σ(찜하거나 가진 향수 특징) − dislike_weight × Σ(관심 없는 향수 특징)   (각 항은 길이 1로 맞춤)
a = test_half_life / (test_half_life + 찜하거나 가진 향수 수)      테스트 결과가 없으면 0
```

찜하거나 가진 향수가 `test_half_life`개 쌓이면 테스트 비중이 절반이 됩니다.
가진 향수에 ×를 눌렀으면 관심 없는 향수로만 봅니다.
이미 찜했거나 가지고 있거나 ×를 누른 향수와 "찾는 향수"에 맞지 않는 향수는 빼고, 같은 브랜드는 최대 `brand_cap`개. 테스트 결과도 좋아하거나 가진 향수도 없으면 위 "향수 순서"대로 보여줍니다(`NONE`).

**취향 테스트 계산**: `backend/src/main/resources/taste/taste_config.json`(`analysis/taste_config.json`의 복사본)을 읽습니다. 노트북을 다시 실행해 설정이 바뀌면 이 파일로 복사합니다(테스트가 두 파일이 같은지 확인).
유형은 답으로 만든 사용자 특징과 유형 중심값의 코사인 유사도, 추천은 사용자 특징과 향수 특징의 코사인 유사도로 고릅니다(README 아래 "취향 테스트 유형" 참고). 파이썬과 같은 유형이 나오는지는 config의 예시 29개로 `TasteCalculatorTest`가, 같은 추천 10개(순서·점수)가 나오는지는 노트북이 저장한 정답 파일(`backend/src/test/resources/taste/expected_recommendations.json`, 예시 12개)로 `TasteRecommendationTest`가 확인합니다. 특징이 똑같아 점수가 같은 향수끼리는 순서가 바뀌어도 통과합니다.
로그인 안 하고 테스트한 결과는 브라우저 탭(sessionStorage)에 답만 잠깐 두었다가, 같은 탭에서 로그인하면 저장합니다.

### 비슷한 향수 API

`GET /api/perfumes/{id}/similar?limit=10`

- `limit`: 1~20, 기본 10. 범위를 벗어나면 400, 없는 향수면 404
- 점수가 높은 순서로 돌려줍니다. 계산 방식은 아래 "추천 방식 실험"의 F입니다.

```bash
curl "http://localhost:8080/api/perfumes/6/similar?limit=2"   # 6 = Le Labo Santal 33 (로컬 DB 기준)
```

```json
[
  {
    "id": 969,
    "brand": "Bvlgari",
    "name": "Man Glacial Essence",
    "family": "우디",
    "score": 0.5913,
    "overlapNotes": [
      "아이리스",
      "시더우드",
      "샌달우드"
    ],
    "reason": "아이리스·시더우드·샌달우드가 겹치고 같은 우디 계열이에요"
  },
  {
    "id": 104,
    "brand": "Frédéric Malle",
    "name": "Dans tes Bras",
    "family": "파우더리",
    "score": 0.5842,
    "overlapNotes": [
      "바이올렛",
      "샌달우드"
    ],
    "reason": "바이올렛·샌달우드가 겹쳐요"
  }
]
```
(점수는 소수 넷째 자리까지 줄여 적었습니다)

| 필드 | 뜻 |
|------|------|
| `family` | 추천 향수의 주 계열(한글). Scento 계열 이름을 옮긴 것 |
| `score` | 비슷한 정도. 클수록 비슷함. 방식에 따라 범위가 다름 (F는 대략 0~1.05) |
| `overlapNotes` | 두 향수에 함께 있는 노트. 드문 노트가 먼저 |
| `reason` | 겹치는 노트 앞 3개와 계열로 만든 문장. 계열이 다르면 "…가 겹쳐요", 겹치는 노트가 없으면 계열만 말함 |

**미리 계산해서 저장합니다.** 요청마다 계산하지 않고 `similar_perfume` 테이블에서 읽습니다.

- 향수마다 상위 20개 저장 (같은 향수의 다른 버전은 빼고, 같은 브랜드는 최대 2개)
- 향수를 추가하거나, 재료·계열·브랜드·이름을 고치거나, 삭제하면 저장이 끝난 뒤 뒤에서 바로 다시 계산. 한 번에 하나만 돌고, 계산 중에 또 바뀌면 끝난 뒤 한 번 더. 실패하면 로그를 남기고 전 결과를 둠
- 서버를 켤 때 비슷한 향수가 없는 향수가 있으면 계산, 매일 새벽 3시(한국 시간)에 다시 계산
- 걸린 시간은 로그에 남습니다: `비슷한 향수 계산 완료 (방식 F): ... 합계 ...ms`
- 가중치는 `backend/src/main/resources/similarity/similarity_config.json`에서 읽습니다. 지금은 `analysis/similarity_config.json`(F)의 복사본입니다.
  G로 바꾸려면 `analysis/similarity_config_learned.json`을 이 파일 이름으로 복사하면 됩니다(코드 수정 없음).
  테이블에 이미 결과가 있으면 다음 새벽 3시에 바뀌므로, 바로 바꾸려면 `similar_perfume` 테이블을 비우고 서버를 다시 켭니다.
- 계산식이 파이썬 노트북과 같은지는 테스트(`SimilarityCalculatorTest`)가 확인합니다. 노트북 02·03 마지막 칸이 유명 향수 5개의 상위 10개를 `backend/src/test/resources/similarity/`에 정답 파일로 저장하고, Java 결과와 순서·점수를 비교합니다.

## 데이터 분석 환경

필요한 것: Python 3.13 (Windows: `winget install Python.Python.3.13`)

```bash
cd analysis
py -3.13 -m venv .venv                       # 가상환경 만들기 (처음 한 번)
.venv\Scripts\activate                       # macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt              # 패키지 설치

# 노트북 실행 후 결과를 노트북에 저장
python -m jupyter nbconvert --to notebook --execute --inplace 01_eda.ipynb
```

VS Code에서 열 때는 `analysis/01_eda.ipynb`를 열고 커널로 `analysis/.venv`를 고르면 됩니다.
노트북은 향 계열 정보를 위해 Scento 원본을 인터넷에서 받으므로 인터넷 연결이 필요합니다.

## 추천 방식 실험

비슷한 향수 추천 방식을 `analysis/02_similarity.ipynb`에서 비교했습니다. 최종 방식과 값은 `analysis/similarity_config.json`에 있습니다.

**최종 방식 (F)**
- 노트를 TF-IDF로 바꿔 흔한 노트(머스크, 베르가못 등)의 점수를 낮춤
- 노트 분류(Scento `materials.csv`의 material_family 17종)를 노트와 같은 비중(1.0)으로 붙임
- 탑/미들/베이스 가중치는 모두 1.0 (베이스에 가중치를 주면 오히려 점수가 떨어짐)
- 코사인 유사도에 향 계열 보너스: 주 계열이 같으면 +0.05, 주·보조 계열 중 하나라도 겹치면 +0.025
- 추천 10개 중 같은 브랜드는 최대 2개, 같은 향수의 다른 버전(예: Very Good Girl / Very Good Girl Elixir)은 제외

**채점 기준** (향수마다 추천 10개)

| 기준 | 뜻 |
|------|----|
| 향 계열 일치율 | 추천 향수 중 주 계열(family)이 같은 비율 |
| 계열 겹침률 | 주 계열 또는 보조 계열이 하나라도 겹치는 비율 |
| 브랜드 종류 수 | 추천 10개에 브랜드가 몇 종류인지 (다양성) |
| 다른 버전 적중률 | 같은 향수의 다른 버전 233쌍 중, 짝이 추천 10개 안에 나오는 비율 |
| 향 느낌·계절 겹침 | Scento character, seasons의 자카드 유사도 평균 |

| 방식 | 향 계열 일치율 | 계열 겹침률 | 브랜드 종류 수 | 다른 버전 적중률 | 향 느낌 겹침 | 계절 겹침 |
|------|------|------|------|------|------|------|
| 기본 코사인 (A) | 32.1% | - | 8.11 | 23.8% | 0.408 | 0.820 |
| **최종 (F)** | **59.3%** | **90.1%** | **8.69** | **24.0%** | **0.502** | **0.861** |
| 무작위 | 11.4% | - | 9.11 | 0.7% | 0.222 | 0.722 |

한계: 향 계열은 Scento가 노트를 보고 붙인 정보이고 최종 방식은 계열을 직접 쓰므로, 계열 점수는 실제보다 좋게 나옵니다.
그래서 계열을 쓰지 않는 다른 버전 적중률과 향 느낌·계절 겹침이 떨어지지 않는 범위에서 보너스를 골랐습니다.

### 학습한 가중치(G)와 비교

`analysis/03_learned_similarity.ipynb`에서 가중치를 사람이 정하지 않고 데이터로 학습하는 방식(G)도 시험했습니다. 학습 결과는 `analysis/similarity_config_learned.json`에 있습니다.

- **학습 방법**: 같은 향수의 다른 버전 233쌍을 "비슷한 쌍", 무작위 쌍(5배)을 "안 비슷한 쌍"으로 두고 로지스틱 회귀로 학습했습니다.
  특징은 탑/미들/베이스/전체 노트 겹침(TF-IDF 코사인), 노트 묶음 겹침, 주 계열 같음, 보조 계열 겹침, 노트 개수 차이 8개입니다. 브랜드가 같은지는 정답을 베끼게 되므로 넣지 않았습니다.
  비슷한 쌍은 다른 버전 묶음 단위로 학습용 70% / 시험용 30%로 나누고, 시험용에서만 채점했습니다.

| 방식 | 다른 버전 적중률 (시험용) | 향 계열 일치율 | 계열 겹침률 | 향 느낌 겹침 | 계절 겹침 | 브랜드 종류 수 | 시험용 AUC |
|------|------|------|------|------|------|------|------|
| **F (사람이 정함)** | **19.8%** | 59.3% | **90.1%** | **0.502** | **0.861** | **8.69** | 0.721 |
| G (학습) | 19.0% | 68.7% | 81.4% | 0.455 | 0.847 | 8.63 | **0.759** |
| G2 (노트 개수 차이 뺌) | 17.5% | **69.2%** | 82.0% | 0.456 | 0.848 | **8.69** | 0.728 |

- **지름길 문제**: G가 가장 중요하게 배운 특징은 "노트 개수 차이"였습니다. 같은 제품군은 Scento에 비슷한 분량으로 기록돼 있어서 생긴 지름길로, 향이 비슷한지와는 거리가 있습니다.
  이 특징을 뺀 G2는 시험용 AUC가 0.759 → 0.728로 떨어져 F와 비슷해졌습니다.
- **F를 고른 이유**: 추천 결과로 채점하면 F가 대부분의 점수에서 앞서고, G·G2가 앞서는 건 주 계열 일치율뿐입니다. 적중률 차이는 시험용 쌍 1~3개 차이라 우연일 수 있습니다.
  학습한 모델도 전체 노트 겹침과 노트 묶음 겹침을 가장 중요하게 골라, F의 설계 방향을 뒷받침했습니다. 정답 쌍이 233개로 적고, 이름 규칙으로 찾은 것이라 부정확할 수 있다는 한계가 있습니다.

### 취향 테스트 유형

향수를 몰라도 답할 수 있는 질문 10개로 취향 유형을 정하는 방식을 `analysis/04_taste_types.ipynb`에서 실험했습니다. 유형 중심값과 질문 점수표는 `analysis/taste_config.json`에 있습니다(유형 이름·설명·질문 문구는 초안).

- **유형 만드는 방법**: 향수마다 노트 묶음 비율(17칸), 향 느낌(21칸), 계절(4칸)을 덩어리별로 길이 1로 맞추고 가중치 3 : 0.7 : 0.5를 곱해 붙인 뒤 K-means(9개)로 묶었습니다.
  사용자는 고른 답의 점수를 같은 칸에 더하고 같은 방식으로 바꿔, 코사인 유사도가 가장 큰 유형 중심에 넣습니다.
- **대표 향수**: 사람이 고른 `analysis/taste_representatives.json`(유형 id → 브랜드·이름·농도 목록)을 먼저 씁니다. 지금 9개 유형 모두 5개씩 채워져 있습니다.
  목록이 비어 있는 유형은 중심에 가까운 40% 안에서 인기순으로, 같은 브랜드는 1개만 자동으로 고릅니다. 유형 안 인기순으로만 고르면 경계에 걸친 유명 향수(뮈글러 엔젤이 레모네이드형 대표로 나옴)가 대표가 됐고,
  중심 기준만 쓰면 한국에서 낯선 향수가 많이 나와서, 노트북의 후보 표(유형마다 10개)에서 사람이 골랐습니다. 다른 유형에 묶인 향수를 고르면 노트북이 경고합니다.
- **9개, 우디 유형을 고른 이유**: 지난 가중치(노트 묶음 1 : 향 느낌 1)는 향 느낌 태그에 끌려 델리나가 시트러스 유형에 들어갔습니다. 노트 묶음 비중을 높이자 노트 일치율 0.508 → 0.636, 계열 NMI 0.359 → 0.436으로 올랐습니다.
  묶음 수는 실루엣이 6~12개 모두 0.1 안팎이라 점수보다 해석으로 골랐고, 9개부터 우디 유형이 따로 생겨 상탈 33이 인센스 유형이 아닌 우디 유형에 들어갑니다.

| 검증 | 결과 |
|------|------|
| 시작 난수를 바꿔 다시 묶기 (ARI) | 0.90 이상 |
| 무작위 응답자 1만 명의 유형 분포 (고르면 11.1%) | 8.3% ~ 13.9%, 안 나온 유형 없음 |
| 답 하나를 고른 사람이 한 유형에 몰리는 비율 | 최대 29.3% (상한 30%) |
| 유형마다 그 유형에 맞는 답을 골랐을 때 그 유형이 나오는지 | 9 / 9 |

- **추천은 유형이 아니라 취향 점수로**: 유형 경계가 흐려서(1·2위 유형 유사도 차이 중앙값 0.053) 추천은 사용자 특징과 향수 특징의 코사인 유사도로 하고, 유형은 결과 이름과 공유용으로만 씁니다.
- **한계**: 실루엣이 0.111로 향수가 뚜렷한 덩어리로 나뉘지 않습니다. 질문 점수표는 사람이 정했고 답 세기는 무작위 응답자에게 고르게 나오도록 맞춘 것이라, 실제 사용자 응답이나 만족도로는 검증하지 않았습니다.
  노트 데이터가 실제 인상과 다른 향수는 엉뚱한 유형에 들어갈 수 있습니다.
- **서비스 480개**: 유형(중심값)은 원본 1,479개로 만든 그대로 두고, 대표 향수와 추천은 서버에 있는 480개에서 고릅니다. 대표 향수가 서버에 없으면 같은 규칙(유형 중심에 가까운 40% 안에서 인기순, 같은 브랜드 1개)으로 다시 골랐습니다(resinous: James Heeley Cardinal → Maison Francis Kurkdjian Grand Soir).

### 말로 찾기 방식 비교

"엄마 생신 선물, 우아한 느낌" 같은 문장으로 향수 10개를 고르는 방식을 `analysis/05_gift_search.ipynb`에서 비교했습니다. 점수는 추천 10개 중 정답 비율(정밀도@10)입니다.

| 방식 | 처음 30문장 | 새 15문장 | 싫은 향이 섞인 비율 (30 / 15) |
|------|------|------|------|
| A: 문장 그대로 임베딩 검색 | 0.410 | 0.373 | 56% / 64% |
| B: A + 상황 → 향 느낌 변환표 | 0.553 | 0.367 | 56% / 66% |
| C: B + 싫은 향 빼기 | 0.620 | 0.367 | 30% / 66% |
| D: 변환표만 (임베딩 없음) | 0.590 | 0.407 | 37% / 48% |
| **E: Gemini가 조건만 뽑고 우리 코드가 고름** | **0.847** | **0.813** | **1% / 0%** |
| E, 서비스 (`consult-v4` 저장된 답, 후보 547개) — 기준 | 0.837 | 0.813 | - |
| E, 서비스 (`consult-v5`, 후보 547개, 계열 순서 넣기 전) | 0.743 | 0.867 | - |
| E, 서비스 (`consult-v5`, 후보 547개) | 0.763 | 0.867 | - |
| 인기순 / 무작위 | 0.253 / 0.239 | 0.167 / 0.195 | - |

- **E를 고른 이유**: 두 시험 모두 가장 높고, E − C 차이의 부트스트랩 95% 구간이 0을 넘습니다 (처음 30: [+0.087, +0.363], 새 15: [+0.287, +0.613]).
  방식을 정한 뒤에 받은 새 15문장에서도 점수가 유지됐습니다. 반면 B·C·D는 변환표에 없는 말이 나오면 A 수준으로 떨어졌습니다.
  Gemini는 정해진 향 느낌·계절 목록 안에서만 고르고, 향수는 우리 코드가 고르므로 없는 향수가 나올 일이 없고 싫은 향은 확실히 빠집니다.
- **한계**: 정답을 향 느낌 태그로 정해서 태그로 고르는 D·E에 유리하고, 문장·정답·변환표를 같은 사람이 만들었으며 실제 사용자로 확인하지 않았습니다.
  같은 문장을 다시 부르면 조건이 똑같이 나온 비율이 48.9%입니다 (대부분 좋아할 향 개수 차이, 점수는 비슷했음).
- **서비스와 같은 규칙으로 다시 채점** (노트북 13번): 서버는 문장 종류, 받는 사람, 가격 등 안내, 문장에 나온 단서(`clues`)까지 받고, 싫은 향은 "들어 있는 향"으로 빼고, 후보를 상담 추천 목록 547개로 줄이고, 받는 사람과 반대 성별용 향수를 빼고, 계절·겹침이 같으면 국내 인기 목록에 있는 향수를 먼저 고릅니다. 후보와 순서가 달라 처음 실험(1,479개)과 바로 비교할 수 없어서, 바로 전 버전(`consult-v4`)의 저장된 답을 새 규칙으로 채점한 값(합친 45문장 0.820)을 기준으로 삼았습니다. `consult-v5`로 45문장을 새로 받아 채점하면 0.784로 기준보다 3.6%p 낮습니다(처음 30문장은 8.0%p 낮고, 새 15문장은 5.4%p 높음). "향수 처음 써보는 스무 살 대학생 동생"은 Gemini가 단서(받는 사람, 나이)를 적고도 VAGUE로 답해 0점입니다. 정답은 기존 태그 기준이라, 노트에만 있는 싫은 향 때문에 빠진 향수는 점수에서 손해를 봅니다. 서버가 보여 주는 3개 기준으로 45문장에서 나온 향수는 58종이고, 가장 자주 나온 것은 입생로랑 리브르, 르라보 상탈 33(각 8번), 바이레도 집시 워터, 이니시오 머스크 테라피, 메종 프란시스 커정 아쿠아 유니버설리스(각 7번)입니다.
- **계열 순서** (노트북 13번): "비 오는 숲 같은 향"에 마크 제이콥스 퍼펙트(구르망 계열)가 나와서, 겹치는 향 느낌 수가 같으면 주 계열이 원하는 향과 맞는 향수(예: woody → 우디 계열, `ConsultPicker.FEEL_FAMILIES`)를 먼저 추천과 인기순(지금은 위 "향수 순서")보다 앞에 두었습니다. 저장된 Gemini 답만으로 다시 채점해 점수가 오른 것을 보고 썼습니다: 서버 후보 482개 기준 보여 주는 3개 0.778 → 0.800, 10개 0.780 → 0.796 (합친 45문장). 위 표의 기준 점수도 같은 규칙으로 다시 매긴 값입니다.

## 테스트

DB 테스트는 Testcontainers가 Docker로 띄운 진짜 PostgreSQL 16에서 돌고, 테이블은 운영과 같은 Flyway SQL로 만듭니다.
**Docker가 켜져 있어야 합니다** (Docker Desktop 실행). `docker compose`로 띄운 로컬 DB와는 따로 돌아서 로컬 데이터는 건드리지 않습니다.

```bash
cd backend
./gradlew test           # Windows: .\gradlew.bat test
```

프론트엔드 검사:

```bash
cd frontend
npm run lint
npm run typecheck        # 라우트 타입 생성(next typegen) 후 tsc
npm run build
```

데이터 스크립트 테스트 (저장소 루트에서):

```bash
node --test scripts/*.test.mjs
```

PR을 열거나 main에 올리면 GitHub Actions(`.github/workflows/ci.yml`)가 위 검사를 모두 자동으로 돌립니다.

## 개선할 점

- **처음 데이터 불러오기가 느림**: DB가 비어 있을 때 향수 약 1,480개(지금은 480개)를 넣는 데 로컬에서 약 2분 40초가 걸렸습니다. 이미 들어간 뒤 다시 켤 때는 몇 초면 끝납니다.
  원인은 노트와 브랜드를 하나 넣을 때마다 DB에 따로 조회하고 저장해서 쿼리가 수만 번 나가기 때문입니다.
  개선 방법: 브랜드와 노트를 처음에 한 번에 읽어 메모리에 두고, 저장을 묶어서(batch) 처리합니다.
