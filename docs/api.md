# DB와 API

## DB

![ERD](images/erd.png)

- `users`는 (로그인 서비스, 그 서비스의 회원 번호)가 유일합니다. 이메일과 비밀번호는 저장하지 않습니다.
- `perfume_reaction`은 (회원, 향수)가 유일해서, 한 향수에 찜이나 관심 없음 중 하나만 남습니다.
- `perfume_view`는 회원이면 회원 번호, 아니면 무작위 번호만 채웁니다. 90일 뒤 지웁니다.
- 회원이 탈퇴하면 취향 테스트 결과, 찜, 가지고 있는 향수, 본 기록도 함께 지워집니다.
- `recommendation_feedback`에는 누가 답했는지 저장하지 않습니다.

### DB를 바꿀 때

테이블은 Flyway가 `backend/src/main/resources/db/migration`의 SQL로 만듭니다. JPA는 엔티티와 테이블이 맞는지만 검사합니다(`ddl-auto: validate`).

- 다음 번호의 새 SQL 파일을 추가하고 엔티티도 같이 고칩니다.
- 이미 적용한 파일은 고치지 않습니다. 고치면 서버가 켜지지 않습니다.

## 로그인

- 카카오와 구글 로그인만 있습니다. 로그인 상태는 서버 세션(HttpOnly 쿠키)으로 14일 유지합니다.
- 세션을 DB에 저장해서 백엔드를 다시 켜도 로그인이 풀리지 않습니다.
- 상태를 바꾸는 요청(POST, PUT, DELETE)에는 CSRF 토큰이 필요합니다. `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보냅니다.
- 관리자 API는 요청마다 DB의 권한을 확인합니다.

## API

로그인하지 않았으면 401, 권한이 없으면 403, 없는 향수면 404, 하루 횟수를 넘으면 429를 돌려줍니다.

### 누구나

| 주소 | 설명 |
|---|---|
| `GET /api/perfumes` | 향수 목록. `q`(이름, 브랜드), `family`, `season`, `gender`, `page`, `size` |
| `GET /api/perfumes/{id}` | 향수 상세 |
| `GET /api/perfumes/{id}/similar?limit=10` | 비슷한 향수 (1~20개) |
| `POST /api/perfumes/{id}/views` | 본 향수 기록 |
| `GET /api/brands` | 브랜드 목록 |
| `GET /api/taste-test/questions` | 취향 테스트 질문 |
| `POST /api/taste-test/result` | 답을 보내 유형과 추천 향수 받기 |
| `GET /api/taste-test/types/{id}` | 유형 소개 (공유 화면) |
| `POST /api/consult` | 향 상담 |
| `POST /api/perfume-requests` | 향수 추가 요청 |
| `POST /api/feedback` | 추천 만족도 |

### 로그인한 회원

| 주소 | 설명 |
|---|---|
| `GET /api/me`, `DELETE /api/me` | 내 정보, 탈퇴 |
| `PUT /api/me/preferred-gender` | 찾는 향수 정하기 (여성용, 남성용, 상관없음) |
| `GET /api/me/taste-result` | 최근 취향 테스트 결과 |
| `GET /api/me/perfumes` | 찜한 향수, 관심 없는 향수, 가지고 있는 향수 |
| `PUT`, `DELETE /api/me/reactions/{perfumeId}` | 찜, 관심 없음 |
| `PUT`, `DELETE /api/me/owned/{perfumeId}` | 가지고 있는 향수 |
| `GET /api/me/recommendations?limit=10` | 나를 위한 추천 |
| `POST /api/logout` | 로그아웃 |

### 관리자

| 주소 | 설명 |
|---|---|
| `GET`, `POST /api/admin/perfumes` | 모든 향수, 추가 |
| `GET`, `PUT`, `DELETE /api/admin/perfumes/{id}` | 수정할 값, 수정, 삭제 |
| `GET /api/admin/notes`, `/suggestions` | 향수를 추가할 때 고를 재료, 미리 채울 값 |
| `GET /api/admin/requests` | 추가 요청 (많이 요청된 순) |
| `POST /api/admin/requests/{id}/reject`, `/restore` | 거절, 되돌리기 |
| `GET /api/admin/feedback` | 추천 만족도 |

### 예시: 비슷한 향수

`GET /api/perfumes/6/similar?limit=1`

```json
[
  {
    "id": 969,
    "brand": "Bvlgari",
    "name": "Man Glacial Essence",
    "family": "우디",
    "score": 0.5913,
    "overlapNotes": ["아이리스", "시더우드", "샌달우드"],
    "reason": "아이리스·시더우드·샌달우드가 겹치고 같은 우디 계열이에요"
  }
]
```

### 향 상담이 답을 만드는 순서

1. 같은 문장의 답이 30일 안에 있으면 Gemini를 부르지 않고 그 답을 씁니다.
2. Gemini가 문장에서 좋아할 향, 피할 향, 계절, 받는 사람을 찾습니다. 향수는 고르지 않습니다.
3. 백엔드가 DB에서 조건에 맞는 향수 3개를 고릅니다. 피할 향이 들어 있는 향수는 뺍니다.
4. Gemini가 실패하거나 8초를 넘기면, 직접 만든 낱말 규칙으로 고릅니다.

한 사람 하루 20번, 서버 전체에서 Gemini 하루 450번까지입니다. 상담 문장은 누가 썼는지 없이 90일만 보관합니다.
