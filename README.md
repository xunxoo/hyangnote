# hyangnote

취향 기반 향수 추천 서비스 (Spring Boot · Next.js · AWS)

## 폴더 구조

```
hyangnote/
├── backend/             Spring Boot (Java 17, Gradle, JPA, PostgreSQL)
├── frontend/            Next.js + TypeScript (예정)
└── docker-compose.yml   로컬 개발용 PostgreSQL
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

## 향수 데이터

데이터 출처: Scento (CC BY 4.0), https://github.com/Scento-com/perfume-dataset
Attribution: Scento — https://www.scento.com/perfume-database
변경 사항: 형식을 이 프로젝트 CSV에 맞게 바꾸고, 노트 이름을 한글로 옮겼습니다(원래 영어 이름은 `notes_dictionary.csv`). 다시 받으려면 `node scripts/import-scento.mjs`.

서버가 시작될 때 `backend/src/main/resources/data/perfumes.csv`를 읽어 DB에 넣습니다.
브랜드 + 이름 + 농도가 같은 향수는 이미 있다고 보고 건너뜁니다. 그래서 서버를 여러 번 켜도 중복으로 들어가지 않습니다.
이미 들어간 향수의 내용을 CSV에서 고쳐도 DB에는 반영되지 않습니다. 새 향수만 추가됩니다.

- 노트가 여러 개면 `;`로 구분합니다. 예: `베르가못;레몬`
- 공식 정보가 탑/미들/베이스를 나누지 않은 노트는 `unstaged_notes`(단계 없음) 열에 넣습니다.
- 쉼표가 들어간 칸은 큰따옴표로 감쌉니다. 예: `"이름, 부제"`
- 모르는 칸은 비워 둡니다. 형식이 잘못된 줄은 경고 로그를 남기고 건너뜁니다.

### ERD

```mermaid
erDiagram
    BRAND ||--o{ PERFUME : "만든다"
    PERFUME ||--o{ PERFUME_NOTE : "가진다"
    NOTE ||--o{ PERFUME_NOTE : "쓰인다"

    BRAND {
        bigint id PK
        varchar name UK
    }
    PERFUME {
        bigint id PK
        bigint brand_id FK
        varchar name
        varchar concentration "EDP, EDT 등"
        int release_year
        varchar source_url
    }
    NOTE {
        bigint id PK
        varchar name UK
    }
    PERFUME_NOTE {
        bigint id PK
        bigint perfume_id FK
        bigint note_id FK
        varchar position "TOP, MIDDLE, BASE, UNSTAGED"
    }
```

### API

| 주소 | 설명 |
|------|------|
| `GET /api/perfumes` | 향수 목록 (id, brand, name, concentration, releaseYear) |
| `GET /api/perfumes/{id}` | 향수 상세. `notes.top / middle / base / unstaged` 포함. 없는 id면 404 |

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

## 테스트

테스트는 메모리 DB(H2)를 써서 Docker 없이 돌아갑니다.


```bash
cd backend
./gradlew test
```

## 개선할 점

- **처음 데이터 불러오기가 느림**: DB가 비어 있을 때 향수 약 1,480개를 넣는 데 로컬에서 약 2분 40초가 걸렸습니다. 이미 들어간 뒤 다시 켤 때는 몇 초면 끝납니다.
  원인은 노트와 브랜드를 하나 넣을 때마다 DB에 따로 조회하고 저장해서 쿼리가 수만 번 나가기 때문입니다.
  개선 방법: 브랜드와 노트를 처음에 한 번에 읽어 메모리에 두고, 저장을 묶어서(batch) 처리합니다.
