// 취향 테스트 결과 요청. 브라우저(클라이언트 컴포넌트)에서만 쓴다: 로그인 쿠키와 CSRF 쿠키가 브라우저에 있기 때문.
import type { PerfumeSummary, TasteType } from "@/lib/api";
import { csrfToken } from "@/lib/auth";
import type { PreferredGender } from "@/lib/preferred-gender";

export type TasteResult = {
  type: TasteType;
  recommendations: PerfumeSummary[];
  answers: string[]; // 질문 순서대로 답 id
  saved: boolean; // 로그인해서 내 결과로 저장됐는지
  createdAt: string | null;
};

/** 로그인했으면 서버가 결과를 저장한다. preferredGender: 찾는 향수. 추천 향수에만 쓰인다. */
export async function postTasteResult(answers: string[], preferredGender?: PreferredGender): Promise<TasteResult> {
  const res = await fetch("/api/taste-test/result", {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken() },
    body: JSON.stringify({ answers, preferredGender }),
  });
  if (!res.ok) throw new Error(`API 오류 ${res.status}: /api/taste-test/result`);
  return res.json() as Promise<TasteResult>;
}

/** 내 최근 결과. 저장한 결과가 없으면 null. */
export async function getMyTasteResult(): Promise<TasteResult | null> {
  const res = await fetch("/api/me/taste-result", { cache: "no-store" });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: /api/me/taste-result`);
  return res.json() as Promise<TasteResult>;
}

// 로그인 안 하고 받은 결과의 답. 로그인하고 돌아오면(같은 탭) 위쪽 메뉴가 이 답으로 결과를 다시 보내 저장한다.
// 탭을 닫으면 사라지는 sessionStorage에 둬서, 예전에 한 테스트가 나중에 엉뚱하게 저장되지 않게 한다.
const PENDING_KEY = "hyangnote:taste-answers";

export function rememberAnswers(answers: string[]) {
  sessionStorage.setItem(PENDING_KEY, JSON.stringify(answers));
}

export async function savePendingResult() {
  const raw = sessionStorage.getItem(PENDING_KEY);
  if (!raw) return;
  sessionStorage.removeItem(PENDING_KEY); // 먼저 지워서 두 번 저장하지 않게
  try {
    await postTasteResult(JSON.parse(raw) as string[]);
  } catch {
    // 저장 못 해도 화면은 그대로 둔다 (테스트를 다시 하면 저장된다)
  }
}
