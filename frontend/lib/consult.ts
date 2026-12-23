// 향 상담(POST /api/consult) 요청과 결과 화면의 조건 바꾸기. 브라우저에서만 쓴다.
import type { PerfumeSummary } from "./api";
import { ensureCsrfToken } from "./auth";
import type { PreferredGender } from "./preferred-gender";

type ConsultType = "RECOMMEND" | "VAGUE" | "PERFUME_NAME" | "HEALTH" | "OFF_TOPIC";
export type Target = "NONE" | "FEMALE" | "MALE";
// 결과 아래에서 바꿀 수 있는 성별. 서버가 여성용이면 여성용과 공용만 고른다
export const CONSULT_TARGETS: { code: Target; label: string }[] = [
  { code: "FEMALE", label: "여성용" },
  { code: "MALE", label: "남성용" },
  { code: "NONE", label: "전체" },
];
export type Conditions = { want: string[]; avoid: string[]; seasons: string[] };

export type ConsultResult = {
  type: ConsultType;
  text: string; // 서버가 만든 문장 (결과 제목)
  conditions: Conditions;
  perfumes: { perfume: PerfumeSummary; reason: string }[];
  notices: string[];
  target: Target;
};

// 문장으로 처음부터 찾기, 또는 문장 없이 조건으로 다시 고르기 (✕, 느낌 버튼, 다른 향수 보기). 둘을 같이 보내지 않는다.
export type ConsultRequest =
  | { message: string; preferredGender?: PreferredGender } // 찾는 향수: 문장에 받는 사람이 없을 때만 쓰인다
  | { conditions: Conditions; target?: Target; excludeIds?: number[] };

export const MAX_LENGTH = 200;
const MAX_WANT = 4;
const MAX_EXCLUDE = 30;
export const EXAMPLES = ["비 오는 숲 같은 향", "첫 출근 날 은은하게", "엄마 생신 선물, 달지 않게"];
const FAILED_TEXT = "지금은 향을 고를 수 없어요. 잠시 뒤 다시 해 주세요.";

export type ConsultOutcome = { ok: true; result: ConsultResult } | { ok: false; text: string };

/** 실패해도 던지지 않고 안내 문장을 돌려준다. 한도(429)는 서버가 준 문장. */
export async function requestConsult(body: ConsultRequest): Promise<ConsultOutcome> {
  try {
    const res = await fetch("/api/consult", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": await ensureCsrfToken() },
      body: JSON.stringify(body),
    });
    if (res.status === 429) {
      const data = (await res.json().catch(() => null)) as { text?: string } | null;
      return { ok: false, text: data?.text ?? "오늘은 여기까지 도와드릴 수 있어요. 내일 다시 찾아 주세요." };
    }
    if (!res.ok) return { ok: false, text: FAILED_TEXT };
    return { ok: true, result: (await res.json()) as ConsultResult };
  } catch {
    return { ok: false, text: FAILED_TEXT };
  }
}

/** 원하는 향을 앞에 넣는다 (최대 4개). 뺀 향에 있으면 다시 허용한다. */
export function addWant(c: Conditions, codes: string[]): Conditions {
  const want = [...codes, ...c.want.filter((w) => !codes.includes(w))].slice(0, MAX_WANT);
  return { ...c, want, avoid: c.avoid.filter((a) => !codes.includes(a)) };
}

// 조건 표시를 눌렀을 때
export const removeWant = (c: Conditions, code: string): Conditions =>
  c.want.length > 1 ? { ...c, want: c.want.filter((w) => w !== code) } : c; // 하나 남으면 뺄 수 없다
export const removeSeason = (c: Conditions, code: string): Conditions => ({ ...c, seasons: c.seasons.filter((s) => s !== code) });
export const allowAgain = (c: Conditions, code: string): Conditions => ({ ...c, avoid: c.avoid.filter((a) => a !== code) });

// 되물을 때 고를 수 있는 느낌
export const VAGUE_FEELS: { label: string; want: string[] }[] = [
  { label: "상큼한", want: ["citrusy"] },
  { label: "포근한", want: ["creamy", "warm"] },
  { label: "달콤한", want: ["sweet"] },
  { label: "시원한", want: ["fresh"] },
  { label: "꽃향기", want: ["floral"] },
  { label: "나무 향", want: ["woody"] },
];

/** 이미 본 향수에 새로 본 것을 더한다. 서버가 받는 30개를 넘으면 오래된 것부터 버린다. */
export const addSeen = (seen: number[], result: ConsultResult) =>
  [...seen, ...result.perfumes.map((p) => p.perfume.id).filter((id) => !seen.includes(id))].slice(-MAX_EXCLUDE);

// 상세 화면에 갔다 와도 결과가 남게 탭 안에만 저장한다 (문장은 주소에 넣지 않는다)
export type ConsultState = { message: string; result: ConsultResult | null; seen: number[] };
const STATE_KEY = "hn-consult";

export function saveState(state: ConsultState) {
  try {
    sessionStorage.setItem(STATE_KEY, JSON.stringify(state));
  } catch {
    // 저장 공간이 막혀 있으면 돌아왔을 때만 다시 찾으면 된다
  }
}

export function loadState(): ConsultState | null {
  try {
    const raw = sessionStorage.getItem(STATE_KEY);
    return raw ? (JSON.parse(raw) as ConsultState) : null;
  } catch {
    return null;
  }
}

