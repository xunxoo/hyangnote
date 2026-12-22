# 향 태그 다시 붙이기 시험 (원본 perfumes.csv는 읽기만 한다).
# 1) 노트 → 향 느낌 규칙표(note_feel_rules.csv)를 만든다: 노트 묶음(material_family)의 기본값 + 노트별 예외.
# 2) 향수마다 노트의 향 느낌을 모아 "주된 향"(최대 4개)과 "들어 있는 향"(전부)을 붙인다.
#    점수: 노트의 첫 번째 향 느낌 1점, 나머지 0.5점. 높은 순, 같으면 먼저 나온 순(탑 → 미들 → 베이스 → 단계 없음).
# 3) 성별: 이름(영어·한글)에 성별 단어가 있거나 설명에 for men / for women / unisex가 분명히 있으면 넣고, 아니면 모름.
# 실행: analysis 폴더에서 python retag/retag.py
import csv, re, sys

DATA = '../backend/src/main/resources/data/'
FAMILY = {
    'Aromatic herb': ['herbal'], 'Floral': ['floral'], 'White floral': ['floral'], 'Wood': ['woody'],
    'Powdery': ['powdery'], 'Marine & mineral': ['salty', 'fresh'], 'Gourmand': ['sweet'], 'Amber': ['amber'],
    'Musk': ['musky'], 'Green': ['green'], 'Spice': ['spicy'], 'Fruit': ['fruity'], 'Resin & incense': ['resinous'],
    'Citrus': ['citrusy', 'fresh'], 'Smoke & leather': ['smoky'], 'Earth & moss': ['earthy'], 'Oud': ['woody', 'resinous'],
}
NOTE = {  # 노트 묶음이 거칠어서 따로 정한 것 (영어 이름 기준)
    # 구르망: 단맛이 아닌 것과 크림 같은 것
    'Vanilla': ['sweet', 'warm'], 'Ultravanil': ['sweet', 'warm'], 'Salty vanilla': ['sweet', 'salty'],
    'Tonka Bean': ['sweet', 'warm'], 'Coumarin': ['sweet', 'warm'], 'Honey': ['sweet', 'warm'], 'Beeswax': ['sweet', 'warm'],
    'Coffee': ['warm', 'rich'], 'Cognac': ['rich', 'warm'], 'Whisky': ['rich', 'warm'], 'Rum': ['rich', 'sweet'],
    'Liquor': ['rich'], 'Liqueur': ['rich', 'sweet'], 'Amaretto': ['sweet', 'rich'], 'Vodka': ['fresh'],
    'Milk': ['creamy'], 'Almond milk': ['creamy', 'sweet'], 'Coconut': ['creamy', 'sweet'], 'Lactones': ['creamy'],
    'Chantilly': ['creamy', 'sweet'], 'Kulfi': ['creamy', 'sweet'], 'Milk mousse': ['creamy', 'sweet'],
    'Panna cotta': ['creamy', 'sweet'], 'Ice Cream': ['creamy', 'sweet'], 'Basmati Rice': ['creamy'], 'Sesame': ['warm'],
    'Candied Orange': ['citrusy', 'sweet'], 'Dates': ['sweet', 'fruity'], 'Palm Date': ['sweet', 'fruity'],
    'Dried Fruits': ['sweet', 'fruity'], 'Gingerbread': ['sweet', 'spicy', 'warm'],
    # 향신료: 따뜻한 것과 시원한 것
    'Cinnamon': ['spicy', 'warm'], 'Clove': ['spicy', 'warm'], 'Nutmeg': ['spicy', 'warm'], 'Saffron': ['spicy', 'warm'],
    'Safraleine': ['spicy', 'warm'], 'Pimento': ['spicy', 'warm'], 'Cumin': ['spicy', 'warm'], 'Curry': ['spicy', 'warm'],
    'Fenugreek': ['spicy', 'warm'], 'Turmeric': ['spicy', 'warm'],
    'Ginger': ['spicy', 'fresh'], 'Blue ginger': ['spicy', 'fresh'], 'Pink Pepper': ['spicy', 'fresh'],
    'Cold spices': ['spicy', 'fresh'], 'Cardamom': ['spicy', 'fresh'], 'Coriander': ['spicy', 'fresh'],
    # 앰버
    'Amber': ['amber', 'warm'], 'Amberwood': ['amber', 'woody'], 'Ambergris': ['amber', 'salty'],
    # 머스크: 빨래·면 같은 것
    'Fresh Cotton': ['musky', 'clean'], 'Linen': ['musky', 'clean'], 'White Linen': ['musky', 'clean'], 'White Fur': ['musky', 'powdery'],
    # 파우더리
    'Aldehydes': ['clean', 'powdery'], 'Soap bubbles': ['clean'], 'Mimosa': ['powdery', 'floral'], 'Violet': ['powdery', 'floral'],
    'Heliotrope': ['powdery', 'sweet'], 'Heliotropin': ['powdery', 'sweet'],
    # 시트러스
    'Candied citrus': ['citrusy', 'sweet'], 'Lemongrass': ['citrusy', 'green'], 'Petitgrain': ['citrusy', 'green'],
    # 바다
    'Fresh wind': ['fresh'], 'Aquatic flowers': ['floral', 'fresh'], 'Water fruits and flowers': ['fruity', 'floral', 'fresh'],
    'Green Watery Accord': ['green', 'fresh'], 'Mineral Accord': ['salty'], 'Caviar': ['salty'],
    # 그린
    'Cucumber': ['green', 'fresh'], 'Pine': ['green', 'woody'], 'Pine Needle': ['green', 'woody'], 'Cypress': ['green', 'woody'],
    'Fir Balsam': ['green', 'resinous'], 'Mandarin leaf': ['green', 'citrusy'],
    # 나무
    'Sandalwood': ['woody', 'creamy'], 'Palo Santo': ['woody', 'resinous'], 'Fig Wood': ['woody', 'green'],
    # 흰 꽃: 크림 같은 것과 산뜻한 것
    'Tuberose': ['floral', 'creamy'], 'Gardenia': ['floral', 'creamy'], 'Frangipani': ['floral', 'creamy'],
    'Tiaré': ['floral', 'creamy'], 'Monoi': ['floral', 'creamy'], 'Ylang-Ylang': ['floral', 'creamy'],
    'Neroli': ['floral', 'fresh'], 'Hedione': ['floral', 'fresh'], 'Honeysuckle': ['floral', 'sweet'],
    # 꽃
    'Lily of the Valley': ['floral', 'fresh'], 'Osmanthus': ['floral', 'fruity'],
    # 과일
    'Fig': ['fruity', 'green'], 'Candied fruits': ['fruity', 'sweet'], 'Blackcurrant liquor': ['fruity', 'rich'],
    # 수지
    'Benzoin': ['resinous', 'sweet', 'warm'], 'Balsam of Peru': ['resinous', 'sweet'], 'Opoponax': ['resinous', 'sweet'],
    'Labdanum': ['resinous', 'amber'], 'Cistus Ambrein': ['amber', 'resinous'], 'Incense': ['resinous', 'smoky'],
    'Styrax': ['resinous', 'smoky'],
    # 가죽·연기
    'Leather': ['leathery'], 'Suede': ['leathery', 'powdery'], 'Marine Leather': ['leathery', 'salty'],
    'Castoreum': ['leathery', 'musky'], 'Birch': ['smoky', 'leathery'], 'Cade': ['smoky', 'leathery'], 'Tobacco': ['warm', 'smoky'],
    # 흙·이끼
    'Oakmoss': ['earthy', 'green'], 'Treemoss': ['earthy', 'green'], 'Lichen': ['earthy', 'green'],
    'Crystal Moss': ['earthy', 'green'], 'Mossy Stones': ['earthy', 'green'], 'Vetiver': ['earthy', 'woody'],
    'Patchouli': ['earthy', 'woody'],
    # 허브
    'Mint': ['herbal', 'fresh'], 'Wintergreen': ['herbal', 'fresh'], 'Camphor': ['herbal', 'fresh'], 'Juniper': ['herbal', 'green'],
}
FEEL_KO = {'floral': '플로럴', 'creamy': '크리미', 'fresh': '프레시', 'citrusy': '시트러스', 'sweet': '달콤한', 'warm': '따뜻한',
           'powdery': '파우더리', 'spicy': '스파이시', 'earthy': '흙내음', 'fruity': '프루티', 'woody': '우디', 'green': '그린',
           'herbal': '허브', 'resinous': '레진', 'rich': '풍부한', 'musky': '머스키', 'amber': '앰버', 'salty': '짭짤한',
           'smoky': '스모키', 'leathery': '레더', 'clean': '깨끗한'}
MALE = re.compile(r"(?i)(?<![a-z])(homme|man|men|him)(?![a-z]|['’]s)|(?<![가-힣])(옴므|맨)(?![가-힣])")   # 서버 ConsultRules와 같다
FEMALE = re.compile(r"(?i)(?<![a-z])(femme|woman|women|her)(?![a-z])|(?<![가-힣])(팜므|우먼)(?![가-힣])")
DESC = {'남성': re.compile(r'(?i)\bfor (men|him)\b|\bmen\'s\b'), '여성': re.compile(r'(?i)\bfor (women|her)\b|\bwomen\'s\b'),
        '공용': re.compile(r'(?i)\bunisex\b|\bgenderless\b|\bfor (everyone|all genders)\b')}

dictionary = list(csv.DictReader(open('data/notes_dictionary_420.csv', encoding='utf-8')))
rules = {}
for r in dictionary:
    feels = NOTE.get(r['english'], FAMILY[r['material_family']])
    assert all(f in FEEL_KO for f in feels), r
    rules[r['korean']] = (r['english'], r['material_family'], feels)
assert set(NOTE) <= {r['english'] for r in dictionary}, set(NOTE) - {r['english'] for r in dictionary}
with open('retag/note_feel_rules.csv', 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f); w.writerow(['korean', 'english', 'material_family', 'feels', 'source'])
    for ko, (en, fam, feels) in rules.items():
        w.writerow([ko, en, fam, ';'.join(feels), '노트별' if en in NOTE else '묶음 기본값'])

def gender(r):
    both = f"{r['name']} / {r['name_ko']}"
    m, f = bool(MALE.search(both)), bool(FEMALE.search(both))
    if m != f:
        return ('남성' if m else '여성'), '이름: ' + (MALE.search(both) or FEMALE.search(both)).group(0)
    hits = [g for g, p in DESC.items() if p.search(r['description'])]
    if len(hits) == 1:
        return hits[0], '설명: ' + DESC[hits[0]].search(r['description']).group(0)
    return '모름', ''

def retag(r):
    score, first, order = {}, {}, 0
    for t in ['top_notes', 'middle_notes', 'base_notes', 'unstaged_notes']:
        for n in filter(None, r[t].split(';')):
            for k, feel in enumerate(rules[n][2]):
                score[feel] = score.get(feel, 0) + (1 if k == 0 else 0.5)
                first.setdefault(feel, order); order += 1
    ranked = sorted(score, key=lambda f: (-score[f], first[f]))
    return ranked[:4], ranked, score

rows = list(csv.DictReader(open('data/perfumes_1479.csv', encoding='utf-8')))
MUST = [('Yves Saint Laurent', 'Libre'), ('Mugler', 'Angel'), ('Yves Saint Laurent', "La Nuit de L'Homme"), ('Creed', 'Green Irish Tweed')]
pick = [next(r for r in rows if (r['brand'], r['name']) == m) for m in MUST]
for r in sorted((r for r in rows if r['popularity_rank']), key=lambda r: int(r['popularity_rank'])):
    if len(pick) == 30: break
    if r not in pick: pick.append(r)

with open('retag/retag_trial30.csv', 'w', encoding='utf-8', newline='') as f:
    w = csv.writer(f)
    w.writerow(['brand', 'name', 'concentration', 'popularity_rank', 'old_character', 'main_feels', 'all_feels', 'feel_scores', 'gender', 'gender_basis'])
    for r in pick:
        main, allf, score = retag(r)
        g, basis = gender(r)
        w.writerow([r['brand'], r['name'], r['concentration'], r['popularity_rank'], r['character'], ';'.join(main), ';'.join(allf),
                    ';'.join(f'{k}={score[k]:g}' for k in allf), g, basis])
print('규칙', len(rules), '노트 (노트별', sum(en in NOTE for en, _, _ in rules.values()), ') / 향수', len(pick))
