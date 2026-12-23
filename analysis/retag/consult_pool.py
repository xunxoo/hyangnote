# 서비스에서 쓰는 향수 480개를 원본 1,479개(analysis/data/perfumes_1479.csv)에서 고르고, 서버 데이터 파일을 만든다.
# 고르지 않은 향수는 서버 데이터에서 빠지고, 서버가 켜질 때 DB에서도 지운다 (PerfumeCsvLoader).
# - 고르는 향수: 인기 순위 상위 500개 + 한국에서 유명해서 직접 고른 것(KOREA) + 국내 인기 목록에 있는 것,
#   그중 EXCLUDED 브랜드(상담에서 뺀 브랜드)와 UNKNOWN 브랜드(국내에서 잘 모르는 브랜드), 이름만 다르고 같은 향수(DUPLICATES)는 뺀다
# - priority: 국내 인기 목록(hyangnote-popular-perfumes.csv)에 있으면 1 ("먼저 추천". 계절, want 겹침 다음에 본다)
# - gender: 브랜드가 누구용으로 파는지. male / female / unisex, 확신 high / low, 근거 (low는 서버가 공용처럼 다룬다)
# - main_feels: 상담에서 기존 태그 대신 쓸 주된 향 (직접 고친 것만. 원본 perfumes.csv는 그대로)
# 입력: data/perfumes_1479.csv, data/notes_dictionary_420.csv, retag/gender_judgments.csv, 국내 인기 목록 CSV(저장소에 넣지 않는다)
# 결과: backend/src/main/resources/data/의 perfumes.csv(원본 순서, 인기 순위 열만 뺌), notes_dictionary.csv(쓰는 노트만),
#       consult_pool.csv(성별, 먼저 추천, 직접 고친 주된 향), analysis/popular/missing.csv(인기 목록 중 우리 데이터에 없는 향수)
# 다음에 python retag/contains.py 로 들어 있는 향 파일을 맞춘다
# 실행: analysis 폴더에서 python retag/consult_pool.py <인기 목록 CSV 경로>
import csv, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
DATA = '../backend/src/main/resources/data/'
SOURCE = 'data/perfumes_1479.csv'
TOP = 500
KOREA = [  # 순위 밖이지만 국내 백화점·면세점에서 잘 알려진 향수 (직접 고름)
    ('Dior', 'Sauvage'), ('Dior', 'Sauvage Eau de Parfum'), ('Dior', 'Miss Dior Blooming Bouquet'), ('Dior', 'Dior Homme Intense'),
    ('Diptyque', 'Do Son'), ('Diptyque', 'Philosykos'), ('Diptyque', 'Eau Rose'), ('Diptyque', 'Eau des Sens'),
    ('Le Labo', 'Rose 31'), ('Le Labo', 'Thé Matcha 26'), ('Le Labo', 'Néroli 36'),
    ('Jo Malone London', 'Wild Bluebell'), ('Jo Malone London', 'Red Roses'),
    ('Byredo', 'Slow Dance'), ('Byredo', 'Bibliothèque'),
    ('Maison Margiela Fragrances', 'Replica Jazz Club'), ('Maison Margiela Fragrances', 'Replica Bubble Bath'),
    ('Maison Margiela Fragrances', 'Replica Under the Lemon Trees'), ('Maison Margiela Fragrances', 'Replica Coffee Break'),
    ('Maison Francis Kurkdjian', 'À la rose'), ('Calvin Klein', 'CK One'), ('Lancôme', 'La Vie Est Belle'), ('Marc Jacobs', 'Daisy'),
    ('Chloé', 'Chloé Eau de Parfum'), ('Versace', 'Eros Eau de Toilette'), ('Dolce&Gabbana', 'Light Blue'),
    ('Bvlgari', 'Pour Homme'), ('Davidoff', 'Cool Water'), ('Issey Miyake', "L'Eau d'Issey"), ('Kenzo', 'Flower by Kenzo'),
    ('Acqua di Parma', 'Colonia'), ('Penhaligon\'s', 'Halfeti'), ('Penhaligon\'s', 'Luna'), ('Burberry', 'Brit'),
]
EXCLUDED = {'Armaf', 'Afnan', 'Lattafa', 'Ajmal', 'Rasasi', 'Al Haramain', 'Swiss Arabian', 'Arabian Oud', 'Orientica', 'Rayhaan',
            'Khadlaj', 'Nabeel', 'French Avenue', 'Kajal', 'Widian', 'Gisada', 'Montale', 'Mancera', 'Kenneth Cole', 'Trussardi'}
UNKNOWN = {'Tiziana Terenzi', 'Floris London', 'Zoologist Perfumes', 'Kayali', 'Roberto Cavalli', 'James Heeley', 'Jovoy Paris',
           'Roja Parfums', 'Orto Parisi', 'Ormonde Jayne', 'Profumum Roma', 'Dsquared2', 'Nicolaï', 'Tauer Perfumes', 'Caron',
           'Parfums Dusita', 'Carner Barcelona', 'Boucheron', 'Matière Première', 'Houbigant', 'Lalique', 'Rochas', 'Billie Eilish'}
GENDER_FIX = {  # 직접 확인해 고친 성별
    ('Dolce&Gabbana', 'Light Blue'): '여성용으로 판매 (남성용은 Light Blue pour Homme)',
    ('Dior', 'Dune'): '여성용으로 판매 (남성용은 Dune pour Homme)',
    ('Calvin Klein', 'Obsession'): '여성용으로 판매 (남성용은 Obsession for Men)',
    ('Moschino', 'Toy 2'): '여성용으로 판매',
}
DUPLICATES = {('Le Labo', 'Noir 29'), ('Jean Paul Gaultier', 'Divine')}   # 같은 향수가 이름만 다르게 또 있어서 뺀다 (Thé Noir 29, Gaultier Divine만 남긴다)
MAIN_FEELS = {('Mugler', 'Angel'): ['sweet', 'earthy', 'warm']}   # 기존 태그(citrusy, earthy, fresh, sweet)가 대표 인상과 달라 직접 고침

rows = list(csv.DictReader(open(SOURCE, encoding='utf-8')))
lines = open(SOURCE, encoding='utf-8').read().splitlines()
assert len(lines) == len(rows) + 1   # 칸 안에 줄바꿈이 없어서 줄 i+1이 향수 i
assert set(UNKNOWN) <= {r['brand'] for r in rows}
gender = {(g['brand'], g['name'], g['concentration']): g for g in csv.DictReader(open('retag/gender_judgments.csv', encoding='utf-8'))}
popular = list(csv.DictReader(open(sys.argv[1], encoding='utf-8-sig')))
pop_names = {(p['brand'], p['name']) for p in popular}
with open('popular/missing.csv', 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f, lineterminator='\n'); w.writerow(['brand', 'name', 'concentration'])
    have = {(r['brand'], r['name']) for r in rows}
    missing = [p for p in popular if (p['brand'], p['name']) not in have]
    for p in missing: w.writerow([p['brand'], p['name'], p['concentration']])

ranked = sorted((int(r['popularity_rank']), i) for i, r in enumerate(rows) if r['popularity_rank'])
top = {i for _, i in ranked[:TOP]}
korea = set()
for k in KOREA:
    hit = [i for i, r in enumerate(rows) if (r['brand'], r['name']) == k]
    assert len(hit) == 1, k
    korea.add(hit[0])
prio = {i for i, r in enumerate(rows) if (r['brand'], r['name']) in pop_names}
for k in [*GENDER_FIX, *MAIN_FEELS, *DUPLICATES]:
    assert sum((r['brand'], r['name']) == k for r in rows) == 1, k
out, kept = [], []
for i, r in enumerate(rows):
    if (i in top or i in korea or i in prio) and r['brand'] not in EXCLUDED | UNKNOWN and (r['brand'], r['name']) not in DUPLICATES:
        kept.append(i)
        g = dict(gender[(r['brand'], r['name'], r['concentration'])])
        if (r['brand'], r['name']) in GENDER_FIX:
            g.update(gender='female', confidence='high', basis=GENDER_FIX[(r['brand'], r['name'])])
        assert g['gender'] in ('male', 'female', 'unisex') and g['confidence'] in ('high', 'low') and g['basis']
        reason = ';'.join(n for n, s in [('국내 인기 목록', prio), ('인기 상위', top), ('한국에서 유명', korea)] if i in s)
        out.append([r['brand'], r['name'], r['concentration'], reason, int(i in prio), g['gender'], g['confidence'], g['basis'],
                    ';'.join(MAIN_FEELS.get((r['brand'], r['name']), []))])
with open(DATA + 'consult_pool.csv', 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f, lineterminator='\n')
    w.writerow(['brand', 'name', 'concentration', 'reason', 'priority', 'gender', 'confidence', 'basis', 'main_feels'])
    w.writerows(out)
with open(DATA + 'perfumes.csv', 'w', encoding='utf-8', newline='') as f:
    # 인기 순위(popularity_rank)는 고를 때만 쓰고 서비스 파일에는 넣지 않는다
    w = csv.DictWriter(f, [c for c in rows[0] if c != 'popularity_rank'], extrasaction='ignore', lineterminator='\n')
    w.writeheader(); w.writerows(rows[i] for i in kept)
used = {n for i in kept for t in ['top_notes', 'middle_notes', 'base_notes', 'unstaged_notes'] for n in rows[i][t].split(';') if n}
dict_lines = open('data/notes_dictionary_420.csv', encoding='utf-8').read().splitlines()
dict_rows = list(csv.DictReader(dict_lines))
assert used <= {d['korean'] for d in dict_rows}
with open(DATA + 'notes_dictionary.csv', 'w', encoding='utf-8', newline='') as f:
    f.write('\n'.join([dict_lines[0]] + [l for l, d in zip(dict_lines[1:], dict_rows) if d['korean'] in used]) + '\n')
print(f'서비스 향수 {len(kept)}개, 노트 {len(used)}개')
print(f'후보 {len(out)}개 (먼저 추천 {sum(o[4] for o in out)}개) / 인기 목록 {len(popular)}개 중 없는 향수 {len(missing)}개 → popular/missing.csv')
