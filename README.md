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
