// 실행: node --test scripts/import-scento.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { carryKoreanNames, convertRow, findDuplicateKorean, isSamePerfume, merge, splitCsvLine, toCsvField } from './import-scento.mjs';

const dict = new Map([['Rose', '장미'], ['Turkish Rose', '장미'], ['Musk', '머스크'], ['Pear', '배']]);
const scento = (o) => ({ house: 'B', name: 'N', concentration: 'eau-de-parfum', year: null,
  top_notes: [], heart_notes: [], base_notes: [], notes: [], url: 'https://www.scento.com/x',
  family: 'Wood & Root', secondary_family: '', character: ['woody', 'warm'], seasons: ['autumn'], times_of_day: ['evening'],
  description: 'Soft, warm "wood".', popularity_rank: 7, ...o });

test('단계가 있으면 탑/미들/베이스로, 같은 한글 이름은 한 번만', () => {
  const row = convertRow(scento({ top_notes: ['Rose', 'Turkish Rose'], base_notes: ['Musk'], notes: ['Rose', 'Musk'] }), dict, new Set());
  assert.deepEqual(row, ['B', 'N', 'EDP', '', '장미', '', '머스크', '', 'https://www.scento.com/x',
    'Wood & Root', '', 'woody;warm', 'autumn', 'evening', 'Soft, warm "wood".', 7]);
});

test('단계가 없으면 전체 노트를 unstaged로', () => {
  const row = convertRow(scento({ notes: ['Pear', 'Musk'], year: 2011 }), dict, new Set());
  assert.equal(row[3], 2011);
  assert.equal(row[7], '배;머스크');
});

test('사전에 없는 노트는 모아서 알려준다', () => {
  const missing = new Set();
  convertRow(scento({ notes: ['Unknown'] }), dict, missing);
  assert.deepEqual([...missing], ['Unknown']);
});

test('같은 향수 판단: 브랜드 접미어와 비어 있는 농도 허용, 다른 농도는 다른 향수', () => {
  const s = ['Maison Margiela Fragrances', 'Replica', 'EDT'];
  assert.ok(isSamePerfume(['Maison Margiela', 'replica', 'EDT'], s));
  assert.ok(isSamePerfume(['Jo Malone London', 'W', 'Cologne'], ['Jo Malone London', 'W', '']));
  assert.ok(!isSamePerfume(['Diptyque', 'Tam Dao', 'EDP'], ['Diptyque', 'Tam Dao', 'EDT']));
  assert.ok(!isSamePerfume(['Dior', 'Sauvage', 'EDT'], ['Dior', 'Sauvage Elixir', 'Elixir']));
});

test('merge: 겹치는 직접 입력은 바꾸고, 안 겹치면 남기고, 예전 Scento 행은 버린다', () => {
  const s = [['Dior', 'Sauvage', 'EDT', '', '', '', '', '', 'https://www.scento.com/a']];
  const existing = [
    ['Dior', 'Sauvage', 'EDT', '', '베르가못', '', '', '', 'https://www.dior.com/x'],
    ['Diptyque', 'Tam Dao', 'EDP', '', '', '', '', '', 'https://diptyque/x'],
    ['Old', 'Scento', '', '', '', '', '', '', 'https://www.scento.com/old'],
  ];
  const { rows, replaced, kept } = merge(s, existing);
  assert.equal(replaced.length, 1);
  assert.deepEqual(kept.map((r) => r[1]), ['Tam Dao']);
  assert.deepEqual(rows.map((r) => r[1]), ['Sauvage', 'Tam Dao']);
});

test('CSV 쓰기/읽기: 쉼표와 따옴표가 있는 이름', () => {
  const name = 'Love, Don\'t Be "Shy"';
  assert.deepEqual(splitCsvLine(['a', toCsvField(name), 'c'].join(',')), ['a', name, 'c']);
});

test('사전에서 한글 이름이 겹치면 찾아낸다', () => {
  assert.deepEqual(findDuplicateKorean(dict), [['장미', ['Rose', 'Turkish Rose']]]);
  assert.deepEqual(findDuplicateKorean(new Map([['Rose', '로즈'], ['Turkish Rose', '터키쉬 로즈']])), []);
});

test('한글 이름은 기존 CSV에서 브랜드·이름으로 이어받고, 없으면 빈칸과 개수', () => {
  const row = (brand, name, conc = 'EDP') => [brand, name, conc, ...Array(13).fill('')];
  const existing = [[...row('Le Labo', 'Santal 33'), '르라보', '상탈 33']];
  const { rows, missing } = carryKoreanNames(
    [row('Le Labo', 'Santal 33', 'Parfum'), row('Le Labo', 'Another 13'), ['B', 'N', 'EDP']], existing);
  assert.deepEqual(rows[0].slice(16), ['르라보', '상탈 33']); // 농도가 달라도 같은 이름
  assert.deepEqual(rows[1].slice(16), ['르라보', '']); // 브랜드만 알면 브랜드만
  assert.equal(rows[2].length, 18); // 열이 모자란 예전 행도 18열로
  assert.equal(missing, 2);
});
