// Scento 향수 데이터(CC BY 4.0)를 받아서 원본 analysis/data/perfumes_1479.csv(서버 perfumes.csv와 같은 형식)로 바꾼다.
// 서버가 쓰는 482개(backend/src/main/resources/data/)는 이 원본에서 analysis/retag/consult_pool.py가 만든다.
// 실행: node scripts/import-scento.mjs   (저장소 루트에서, Node 18 이상)
//
// - 노트 이름은 analysis/data/notes_dictionary_420.csv(english,korean)로 한글로 바꾼다. 사전에 없는 노트가 있으면 멈춘다.
// - 사전의 material_family(노트 묶음) 열은 Scento materials.csv에서 채워 다시 쓴다.
// - 향 계열(주/보조), 향 느낌, 계절, 시간대, 설명, 인기 순위(popularity_rank, 1이 가장 유명, 없으면 빈칸)도 넣는다. 목록 값은 ';'로 구분한다.
// - 탑/하트/베이스가 없는 향수는 notes(전체 노트)를 unstaged_notes(단계 없음)에 넣는다.
// - 기존 perfumes.csv에서 직접 넣은 행(scento.com 주소가 아닌 행)은, Scento에 같은 향수가 있으면 Scento 것으로 바꾸고 없으면 남긴다.
// - 한글 이름(brand_ko, name_ko)은 손으로 넣은 값이라 기존 perfumes.csv에서 브랜드·이름이 같은 행의 값을 이어받는다.
// - source_url에는 Scento 페이지 주소를 넣는다. (Scento 데이터에는 브랜드 원문 출처 주소가 들어 있지 않다)
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

// 같은 결과가 나오도록 특정 커밋에 고정한다. 새 데이터를 받으려면 이 값을 최신 커밋으로 바꾼다.
const SCENTO_COMMIT = '086769ecf1add770ea6646bd4d88d39f0e7cddeb';
const SCENTO_BASE = `https://raw.githubusercontent.com/Scento-com/perfume-dataset/${SCENTO_COMMIT}/`;
const DATA_DIR = new URL('../analysis/data/', import.meta.url);
const DICTIONARY = 'notes_dictionary_420.csv';
const PERFUMES = 'perfumes_1479.csv';
const HEADER = 'brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,'
  + 'family,secondary_family,character,seasons,times_of_day,description,popularity_rank,brand_ko,name_ko';
const BRAND_KO = 16; // 한글 브랜드 이름 열 위치
const NAME_KO = 17; // 한글 향수 이름 열 위치

const CONCENTRATIONS = {
  'eau-de-parfum': 'EDP',
  'eau-de-toilette': 'EDT',
  'eau-de-cologne': 'Cologne',
  extrait: 'Extrait',
  parfum: 'Parfum',
  elixir: 'Elixir',
  '': '',
};

export function splitCsvLine(line) {
  const cols = [];
  let cur = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (inQuotes) {
      if (c === '"' && line[i + 1] === '"') { cur += '"'; i++; }
      else if (c === '"') inQuotes = false;
      else cur += c;
    } else if (c === '"') inQuotes = true;
    else if (c === ',') { cols.push(cur); cur = ''; }
    else cur += c;
  }
  cols.push(cur);
  return cols;
}

export function toCsvField(value) {
  const s = value == null ? '' : String(value);
  return /[",\r\n]/.test(s) ? `"${s.replaceAll('"', '""')}"` : s;
}

export function mapConcentration(raw) {
  if (!(raw in CONCENTRATIONS)) throw new Error(`모르는 농도 값: ${raw}`);
  return CONCENTRATIONS[raw];
}

/** Scento 한 줄 → 우리 CSV 열 배열. missing에 사전에 없는 노트를 모은다. */
export function convertRow(p, dict, missing) {
  const ko = (names) => [...new Set(names.map((n) => {
    if (!dict.has(n)) missing.add(n);
    return dict.get(n) ?? n;
  }))].join(';');
  const tiered = p.top_notes.length + p.heart_notes.length + p.base_notes.length > 0;
  return [
    p.house, p.name, mapConcentration(p.concentration), p.year ?? '',
    ko(p.top_notes), ko(p.heart_notes), ko(p.base_notes),
    tiered ? '' : ko(p.notes),
    p.url,
    p.family, p.secondary_family, p.character.join(';'), p.seasons.join(';'), p.times_of_day.join(';'), p.description,
    p.popularity_rank ?? '',
  ];
}

/**
 * 직접 넣은 행이 Scento 행과 같은 향수인지.
 * 브랜드: 같거나, Scento 쪽이 "우리 브랜드 + 공백"으로 시작 (예: "Maison Margiela" ↔ "Maison Margiela Fragrances").
 * 농도: 같거나, Scento 쪽이 비어 있으면(기록 없음) 같은 향수로 본다.
 */
export function isSamePerfume(manual, scento) {
  const lc = (s) => s.trim().toLowerCase();
  const [mb, sb] = [lc(manual[0]), lc(scento[0])];
  const brandOk = mb === sb || sb.startsWith(mb + ' ');
  return brandOk && lc(manual[1]) === lc(scento[1]) && (scento[2] === '' || manual[2] === scento[2]);
}

/** 서로 다른 영어 노트가 같은 한글 이름을 쓰면 DB에서 하나로 합쳐지므로, 그런 한글 이름을 찾는다. */
export function findDuplicateKorean(dict) {
  const seen = new Map();
  for (const [en, ko] of dict) seen.set(ko, [...(seen.get(ko) ?? []), en]);
  return [...seen].filter(([, ens]) => ens.length > 1);
}

export function merge(scentoRows, existingRows) {
  const manual = existingRows.filter((r) => !r[8].startsWith('https://www.scento.com/'));
  const replaced = manual.filter((m) => scentoRows.some((s) => isSamePerfume(m, s)));
  const kept = manual.filter((m) => !replaced.includes(m));
  return { rows: [...scentoRows, ...kept], replaced, kept };
}

// 한글 이름(brand_ko, name_ko)은 Scento에 없고 손으로 넣은 값이라, 기존 CSV에서 이어받는다.
// 브랜드는 브랜드 이름으로, 향수는 브랜드+이름으로 찾는다 (농도가 달라도 같은 이름). 못 찾은 수를 함께 돌려준다.
export function carryKoreanNames(rows, existingRows) {
  const brandKo = new Map();
  const nameKo = new Map();
  for (const r of existingRows) {
    if (r[BRAND_KO]) brandKo.set(r[0], r[BRAND_KO]);
    if (r[NAME_KO]) nameKo.set(`${r[0]}|${r[1]}`, r[NAME_KO]);
  }
  let missing = 0;
  const out = rows.map((r) => {
    const base = [...r.slice(0, BRAND_KO), ...Array(Math.max(0, BRAND_KO - r.length)).fill('')];
    const bk = brandKo.get(r[0]) ?? '';
    const nk = nameKo.get(`${r[0]}|${r[1]}`) ?? '';
    if (!bk || !nk) missing++;
    return [...base, bk, nk];
  });
  return { rows: out, missing };
}

async function main() {
  const dict = new Map(readFileSync(new URL(DICTIONARY, DATA_DIR), 'utf8')
    .trim().split(/\r?\n/).slice(1).map(splitCsvLine).map(([en, ko]) => [en, ko]));
  const dup = findDuplicateKorean(dict);
  if (dup.length) {
    console.error(`notes_dictionary.csv에서 한글 이름이 겹침:\n${dup.map(([ko, ens]) => `${ko}: ${ens.join(', ')}`).join('\n')}`);
    process.exit(1);
  }

  const download = async (file) => {
    const res = await fetch(SCENTO_BASE + file);
    if (!res.ok) throw new Error(`Scento ${file} 다운로드 실패: HTTP ${res.status}`);
    return res.text();
  };
  const perfumes = (await download('perfumes.jsonl')).trim().split('\n').map((l) => JSON.parse(l));

  // 노트 묶음(material_family)을 사전에 채운다
  const materialRows = (await download('materials.csv')).trim().split(/\r?\n/).map(splitCsvLine);
  const mHead = materialRows[0];
  const groupOf = new Map(materialRows.slice(1).map((r) => [r[mHead.indexOf('name')], r[mHead.indexOf('material_family')]]));
  const noGroup = [...dict.keys()].filter((en) => !groupOf.get(en));
  if (noGroup.length) {
    console.error(`materials.csv에서 노트 묶음을 못 찾은 노트: ${noGroup.join(', ')}`);
    process.exit(1);
  }
  writeFileSync(new URL(DICTIONARY, DATA_DIR), ['english,korean,material_family',
    ...[...dict].map(([en, ko]) => [en, ko, groupOf.get(en)].map(toCsvField).join(','))].join('\n') + '\n');

  const missing = new Set();
  const scentoRows = perfumes.map((p) => convertRow(p, dict, missing));
  if (missing.size) {
    console.error(`notes_dictionary.csv에 없는 노트 ${missing.size}개:\n${[...missing].sort().join('\n')}`);
    process.exit(1);
  }

  const csvPath = new URL(PERFUMES, DATA_DIR);
  const existing = readFileSync(csvPath, 'utf8').trim().split(/\r?\n/).slice(1).filter((l) => l.trim()).map(splitCsvLine);
  const { rows, replaced, kept } = merge(scentoRows, existing);

  const seen = new Set();
  for (const r of rows) {
    const key = `${r[0]}|${r[1]}|${r[2]}`.toLowerCase();
    if (seen.has(key)) console.warn(`경고: 같은 향수가 두 번 있음 (서버는 처음 것만 넣음): ${key}`);
    seen.add(key);
  }

  // 직접 넣은 예전 행은 열이 모자랄 수 있어 빈칸으로 채우고, 한글 이름은 기존 CSV에서 이어받는다
  const { rows: padded, missing: noKorean } = carryKoreanNames(rows, existing);
  if (noKorean) console.warn(`한글 이름이 없는 향수 ${noKorean}개: perfumes.csv의 brand_ko, name_ko 열을 채워 주세요`);
  writeFileSync(csvPath, [HEADER, ...padded.map((r) => r.map(toCsvField).join(','))].join('\n') + '\n');
  console.log(`Scento ${scentoRows.length}개 + 직접 넣은 행 ${kept.length}개 = ${rows.length}개 저장`);
  console.log(`Scento 것으로 바뀐 직접 넣은 행: ${replaced.map((r) => `${r[0]} ${r[1]}`).join(', ') || '없음'}`);
  console.log(`남긴 직접 넣은 행: ${kept.map((r) => `${r[0]} ${r[1]} (${r[2]})`).join(', ') || '없음'}`);
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main().catch((e) => { console.error(e.message); process.exit(1); });
}
