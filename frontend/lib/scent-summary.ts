// 향수 데이터(재료, 느낌, 계절, 시간대)만으로 한국어 소개 문장을 만든다. 데이터에 없는 말은 넣지 않는다.
import type { NoteTiers } from "./note-stories";

const batchim = (w: string) => {
  const c = w.charCodeAt(w.length - 1) - 0xac00;
  return c >= 0 && c < 11172 ? c % 28 : 0;
};
const wa = (w: string) => w + (batchim(w) ? "과" : "와");
const ro = (w: string) => w + (batchim(w) && batchim(w) !== 8 ? "으로" : "로"); // 받침 ㄹ은 "로"
const iga = (w: string) => w + (batchim(w) ? "이" : "가");
const pair = (l: string[]) => (l.length > 1 ? `${wa(l[0])} ${l[1]}` : l[0]);

// [이어 줄 때, 꾸며 줄 때]
const FEELS: Record<string, [string, string]> = {
  floral: ["꽃향기가 나고", "꽃향기가 나는"], warm: ["따뜻하고", "따뜻한"], citrusy: ["상큼하고", "상큼한"],
  fresh: ["산뜻하고", "산뜻한"], sweet: ["달콤하고", "달콤한"], spicy: ["알싸하고", "알싸한"],
  woody: ["나무 향이 나고", "나무 향이 나는"], fruity: ["과일처럼 싱그럽고", "과일처럼 싱그러운"],
  earthy: ["흙내음이 나고", "흙내음이 나는"], creamy: ["부드럽고", "부드러운"],
  herbal: ["허브 향이 나고", "허브 향이 나는"], powdery: ["보송하고", "보송한"], resinous: ["그윽하고", "그윽한"],
  musky: ["포근하고", "포근한"], green: ["풀잎처럼 푸릇하고", "풀잎처럼 푸릇한"],
  amber: ["은은하게 달고", "은은하게 단"], smoky: ["스모키하고", "스모키한"], clean: ["깨끗하고", "깨끗한"],
  salty: ["짭짤하고", "짭짤한"], leathery: ["가죽 향이 나고", "가죽 향이 나는"], rich: ["진하고", "진한"],
};
export const FEEL_CODES = Object.keys(FEELS);
/** 향 느낌을 꾸미는 말 (예: fresh → 산뜻한). 모르는 값은 그대로 */
export const feelWord = (code: string) => FEELS[code]?.[1] ?? code;
const SEASON: Record<string, string> = { spring: "봄", summer: "여름", autumn: "가을", winter: "겨울" };
const TIME: Record<string, string> = { day: "낮", evening: "저녁", night: "밤" };
const inOrder = (map: Record<string, string>, codes: string[]) =>
  Object.keys(map).filter((k) => codes.includes(k)).map((k) => map[k]);
const list = (l: string[]) => (l.length > 2 ? `${l.slice(0, -1).join(", ")}, ${l[l.length - 1]}` : pair(l));

/** 예) ["베르가못", "재스민"] → "베르가못과 재스민이 들어 있어요." 재료가 없으면 빈 문자열 */
export const ingredientSentence = (names: string[]) => (names.length ? `${iga(list(names))} 들어 있어요.` : "");

export type SummaryInput = { notes: NoteTiers; character: string[]; seasons: string[]; timesOfDay: string[] };

export function scentSummary({ notes, character, seasons, timesOfDay }: SummaryInput): string[] {
  const out: string[] = [];
  const seen = new Set<string>();
  const take = (l: string[]) => {
    const r = l.filter((n) => !seen.has(n)).slice(0, 2);
    r.forEach((n) => seen.add(n));
    return r;
  };
  const top = take(notes.top), mid = take(notes.middle), base = take(notes.base);

  if (top.length && mid.length && base.length)
    out.push(`${ro(pair(top))} 시작해 ${ro(pair(mid))} 이어지고, 마지막에는 ${iga(pair(base))} 남아요.`);
  else if (top.length && (mid.length || base.length))
    out.push(`${ro(pair(top))} 시작해 ${ro(pair(mid.length ? mid : base))} 이어져요.`);
  else if (mid.length && base.length) out.push(`${iga(pair(mid))} 먼저 느껴지고, 마지막에는 ${iga(pair(base))} 남아요.`);
  else {
    const all = [...top, ...mid, ...base, ...notes.unstaged].slice(0, 3);
    if (all.length) out.push(`${iga(list(all))} 어우러져 있어요.`);
  }

  const feels = character.map((c) => FEELS[c]).filter(Boolean).slice(0, 2);
  if (feels.length === 2) out.push(`${feels[0][0]} ${feels[1][1]} 향수예요.`);
  else if (feels.length === 1) out.push(`${feels[0][1]} 향수예요.`);

  const s = inOrder(SEASON, seasons), t = inOrder(TIME, timesOfDay);
  const time = t.length && t.length < 3 ? list(t) : ""; // 낮, 저녁, 밤이 다 있으면 굳이 말하지 않는다
  if (s.length === 4) out.push(time ? `계절에 상관없이 ${time}에 잘 어울려요.` : "사계절 내내 잘 어울려요.");
  else if (s.length) out.push(`${list(s)}${time ? `의 ${time}` : ""}에 잘 어울려요.`);
  else if (time) out.push(`${time}에 잘 어울려요.`);
  return out;
}
