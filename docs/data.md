# 향수 데이터

## 출처

[Scento](https://www.scento.com/perfume-database) 데이터([저장소](https://github.com/Scento-com/perfume-dataset), CC BY 4.0)를 바꿔 썼습니다.

- 1,479개 중 국내에서 알려진 480개를 골랐습니다.
- 형식을 이 프로젝트에 맞추고, 노트와 브랜드, 향수 이름을 한글로 옮겼습니다.
- 들어 있는 향, 성별, 먼저 추천 표시, 공식 사이트 주소는 직접 더했습니다.

향수 사진은 실제 제품이 아니라 향의 계열과 재료를 표현한 이미지입니다.

## 파일

원본 1,479개는 `analysis/data`에, 서비스용 480개는 `backend/src/main/resources/data`에 있습니다.

| 서비스 파일 | 내용 |
|---|---|
| `perfumes.csv` | 향수와 노트 |
| `notes_dictionary.csv` | 노트의 한글, 영어 이름과 묶음 |
| `perfume_contains.csv` | 들어 있는 향 |
| `consult_pool.csv` | 성별, 먼저 추천 |
| `brand_urls.csv` | 브랜드 공식 사이트 |

**기준은 DB입니다.** CSV는 DB에 향수가 하나도 없을 때 한 번만 읽습니다. 그 뒤에는 관리자 화면에서 추가하고 고칩니다.

## 직접 더한 값

- **들어 있는 향**: 원래 태그는 주된 향만 적혀 있어서, 바닐라가 들어 있어도 "달콤함"이 없는 향수가 많았습니다. 노트마다 향 느낌을 정한 규칙표로 빠진 향을 채웠습니다. 향 상담에서 **싫은 향을 뺄 때만** 씁니다.
- **성별**: 향의 느낌이 아니라 브랜드가 누구용으로 파는지입니다. 확신이 낮은 42개는 공용처럼 다룹니다. 판단한 근거는 `analysis/retag/gender_judgments.csv`에 있습니다.

## 향수를 보여주는 순서

향수 찾기와 메인 화면이 같은 순서를 씁니다(`PerfumeOrder.java`).

1. 찜이 많은 순. 5개보다 적으면 0개로 봅니다.
2. 먼저 추천 표시가 있는 향수
3. 날마다 바뀌는 섞기. 같은 날에는 순서가 같아서 페이지를 넘겨도 겹치지 않습니다.

## 데이터 다시 만들기

```bash
node scripts/import-scento.mjs                    # 원본 받기 (저장소 루트에서)

cd analysis
python retag/retag.py                             # 노트마다 향 느낌 정하기
python retag/consult_pool.py <국내 목록 CSV>       # 480개 고르기
python retag/contains.py                          # 들어 있는 향 계산
```
