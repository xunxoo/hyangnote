# 1,479개 전부 "들어 있는 향"을 만든다: 기존 태그(character) + 노트 규칙표(note_feel_rules.csv)로 나온 향 느낌 전부.
# 주된 향은 기존 태그를 그대로 쓰고, 이 값은 싫은 향을 뺄 때만 쓴다. 원본 perfumes.csv는 읽기만 한다.
# 결과: backend/src/main/resources/data/perfume_contains.csv (서버의 향 상담이 싫은 향을 뺄 때 읽는다)
# 실행: analysis 폴더에서 python retag/contains.py  (규칙표는 retag/retag.py가 만든다)
import csv, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
DATA = '../backend/src/main/resources/data/'
ORDER = ['floral', 'creamy', 'fresh', 'citrusy', 'sweet', 'warm', 'powdery', 'spicy', 'earthy', 'fruity', 'woody', 'green',
         'herbal', 'resinous', 'rich', 'musky', 'amber', 'salty', 'smoky', 'leathery', 'clean']   # 서버 FEEL_LABELS 순서
rules = {r['korean']: r['feels'].split(';') for r in csv.DictReader(open('retag/note_feel_rules.csv', encoding='utf-8'))}
# 직접 추가: 노트에는 단 재료가 없지만 달콤하기로 유명하거나 Scento 설명에 sweet가 나오는 인기 향수 (manual 열에 표시)
MANUAL = {('Mugler', 'Angel Nova'): ['sweet'], ('Hugo Boss', 'BOSS The Scent'): ['sweet'], ('Montale', 'Roses Musk'): ['sweet'],
          ('Burberry', 'Her Intense'): ['sweet'], ('Yves Saint Laurent', 'Tuxedo'): ['sweet'], ('Mugler', 'Angel Elixir'): ['sweet'],
          ('Juliette Has a Gun', 'Miss Charming'): ['sweet'], ('Nishane', 'Tuberóza'): ['sweet'], ('Montale', 'Dark Purple'): ['sweet'],
          ('Maison Francis Kurkdjian', 'Baccarat Rouge 540'): ['sweet']}
rows = list(csv.DictReader(open(DATA + 'perfumes.csv', encoding='utf-8')))
for k in MANUAL:
    assert sum((r['brand'], r['name']) == k for r in rows) == 1, k
out = []
for r in rows:
    old = [f for f in r['character'].split(';') if f]
    feels = set(old)
    for t in ['top_notes', 'middle_notes', 'base_notes', 'unstaged_notes']:
        for n in filter(None, r[t].split(';')):
            feels.update(rules[n])
    feels.update(MANUAL.get((r['brand'], r['name']), []))
    assert set(old) <= feels and feels <= set(ORDER)
    out.append((r, [f for f in ORDER if f in feels]))
with open(DATA + 'perfume_contains.csv', 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f, lineterminator='\n'); w.writerow(['brand', 'name', 'concentration', 'contains', 'manual'])
    for r, c in out:
        w.writerow([r['brand'], r['name'], r['concentration'], ';'.join(c), ';'.join(MANUAL.get((r['brand'], r['name']), []))])
n = len(rows)
print(f'향수 {n}개, 평균 들어 있는 향 {sum(len(c) for _, c in out) / n:.1f}개 (기존 태그 평균 {sum(len(r["character"].split(";")) for r in rows) / n:.1f}개)')
print('향 | 기존 태그로 제외 | 남음 | 들어 있는 향으로 제외 | 남음')
for feel in ORDER:
    a = sum(feel in r['character'].split(';') for r in rows); b = sum(feel in c for _, c in out)
    print(f'{feel} | {a} | {n - a} | {b} | {n - b}{"  ← 300 미만" if n - b < 300 else ""}')
