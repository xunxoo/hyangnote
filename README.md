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

## 테스트

```bash
cd backend
./gradlew test
```
