// 추천이 마음에 드는지(POST /api/feedback). 브라우저에서만 쓴다.
// 이미 답한 결과는 브라우저가 기억해서 다시 묻지 않는다. 같은 날에는 서버도 한 번만 받는다.
import { send } from "./auth";
import type { Conditions, Target } from "./consult";

/** 답할 추천 결과. perfumeIds는 화면에 보여준 향수 */
export type Shown =
  | { feature: "TASTE"; typeId: string; perfumeIds: number[] }
  | { feature: "CONSULT"; conditions: Conditions; target: Target; perfumeIds: number[] }
  | { feature: "HOME"; perfumeIds: number[] };

const KEY = "hyangnote:feedback";
const MAX_REMEMBERED = 200;

export const shownKey = (shown: Shown) => JSON.stringify(shown);

function answered(): string[] {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? "[]") as string[];
  } catch {
    return [];
  }
}

export const isAnswered = (key: string) => answered().includes(key);

export async function sendFeedback(shown: Shown, good: boolean) {
  await send("POST", "/api/feedback", { ...shown, good });
  try {
    localStorage.setItem(KEY, JSON.stringify([...answered(), shownKey(shown)].slice(-MAX_REMEMBERED)));
  } catch {
    // 기억하지 못해도 같은 날에는 서버가 한 번만 받는다
  }
}
