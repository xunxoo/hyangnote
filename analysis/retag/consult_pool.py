# 향 상담이 추천에 쓰는 향수 목록을 만든다 (다른 화면은 이 파일을 쓰지 않는다. DB에서는 아무것도 지우지 않는다).
# - 후보: 인기 순위 상위 500개 + 한국에서 유명해서 직접 고른 것(KOREA) + 국내 인기 목록에 있는 것, 그중 EXCLUDED 브랜드는 뺀다
# - priority: 국내 인기 목록(hyangnote-popular-perfumes.csv)에 있으면 1 ("먼저 추천". 계절, want 겹침 다음에 본다)
# - gender: 브랜드가 누구용으로 파는지. male / female / unisex, 확신 high / low, 근거 (low는 서버가 공용처럼 다룬다)
# - main_feels: 상담에서 기존 태그 대신 쓸 주된 향 (직접 고친 것만. 원본 perfumes.csv는 그대로)
# 입력: perfumes.csv, retag/gender_judgments.csv, 국내 인기 목록 CSV(저장소에 넣지 않는다)
# 결과: backend/src/main/resources/data/consult_pool.csv, analysis/popular/missing.csv(인기 목록 중 우리 데이터에 없는 향수)
# 실행: analysis 폴더에서 python retag/consult_pool.py [인기 목록 CSV 경로, 기본 ../hyangnote-popular-perfumes.csv]
import csv, sys, io
sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')
DATA = '../backend/src/main/resources/data/'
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
GENDER_FIX = {  # 직접 확인해 고친 성별
    ('Dolce&Gabbana', 'Light Blue'): '여성용으로 판매 (남성용은 Light Blue pour Homme)',
    ('Dior', 'Dune'): '여성용으로 판매 (남성용은 Dune pour Homme)',
    ('Calvin Klein', 'Obsession'): '여성용으로 판매 (남성용은 Obsession for Men)',
    ('Moschino', 'Toy 2'): '여성용으로 판매',
}
MAIN_FEELS = {('Mugler', 'Angel'): ['sweet', 'earthy', 'warm']}   # 기존 태그(citrusy, earthy, fresh, sweet)가 대표 인상과 달라 직접 고침

rows = list(csv.DictReader(open(DATA + 'perfumes.csv', encoding='utf-8')))
gender = {(g['brand'], g['name'], g['concentration']): g for g in csv.DictReader(open('retag/gender_judgments.csv', encoding='utf-8'))}
popular = list(csv.DictReader(open(sys.argv[1] if len(sys.argv) > 1 else '../hyangnote-popular-perfumes.csv', encoding='utf-8-sig')))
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
for k in list(GENDER_FIX) + list(MAIN_FEELS):
    assert sum((r['brand'], r['name']) == k for r in rows) == 1, k
out = []
for i, r in enumerate(rows):
    if (i in top or i in korea or i in prio) and r['brand'] not in EXCLUDED:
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
print(f'후보 {len(out)}개 (먼저 추천 {sum(o[4] for o in out)}개) / 인기 목록 {len(popular)}개 중 없는 향수 {len(missing)}개 → popular/missing.csv')
