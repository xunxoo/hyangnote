// 관리자 화면 요청. 브라우저에서만 쓴다. 서버가 요청마다 관리자인지 다시 확인한다 (/api/admin/**).
import type { Page, PerfumeSummary } from "./api";
import type { Conditions, Target } from "./consult";
import { ApiError, send } from "./auth";

export type AdminRequest = { id: number; brand: string; name: string; count: number };

export type NoteOption = { name: string; english: string };

export type Notes = { top: string[]; middle: string[]; base: string[]; unstaged: string[] };

export type Suggestion = { character: string[]; family: string | null; seasons: string[]; timesOfDay: string[] };

export type AdminPerfume = { perfume: PerfumeSummary; priority: boolean; likes: number };

// satisfaction: "마음에 들어요" 비율(%), 답이 없으면 null
export type Score = { count: number; satisfaction: number | null };
export type BadFeedback = {
  id: number;
  feature: "TASTE" | "CONSULT" | "HOME";
  date: string; // 2026-12-23
  typeName: string | null;
  conditions: Conditions | null; // 향 상담만
  target: Target | null;
  perfumes: PerfumeSummary[]; // 그때 보여준 향수 (삭제한 향수는 빠진다)
};
export type FeedbackOverview = {
  scores: { feature: BadFeedback["feature"]; recent: Score; total: Score }[];
  recentBad: BadFeedback[];
};

// 백엔드 AdminPerfumeService.PerfumeForm과 같다. brandId가 없으면 brandName으로 새 브랜드를 만든다.
export type PerfumeForm = {
  brandId: number | null;
  brandName: string | null;
  brandNameKo: string | null;
  name: string;
  nameKo: string | null;
  concentration: string | null;
  notes: Notes;
  gender: "FEMALE" | "MALE" | "UNISEX" | null;
  family: string | null;
  character: string[];
  seasons: string[];
  timesOfDay: string[];
  priority: boolean; // 먼저 추천
  requestId: number | null;
  officialUrl: string | null; // 향수의 공식 주소 (https)
  brandOfficialUrl: string | null; // 브랜드의 공식 주소. null이면 그대로 두고, 빈칸이면 지운다
};

async function get<T>(path: string): Promise<T> {
  const res = await fetch(`/api/admin${path}`, { cache: "no-store" });
  if (!res.ok) throw new ApiError(res.status, path, ((await res.json().catch(() => null)) as { text?: string } | null)?.text);
  return res.json() as Promise<T>;
}

export const getRequests = (rejected: boolean) => get<AdminRequest[]>(`/requests?rejected=${rejected}`);
export const rejectRequest = (id: number) => send("POST", `/api/admin/requests/${id}/reject`);
export const restoreRequest = (id: number) => send("POST", `/api/admin/requests/${id}/restore`);
export const getFeedback = () => get<FeedbackOverview>("/feedback");
export const getNotes = () => get<NoteOption[]>("/notes");
/** page는 0부터 */
export const getAdminPerfumes = (q: string, page: number) =>
  get<Page<AdminPerfume>>(`/perfumes?${new URLSearchParams({ q, page: String(page) })}`);
export const deletePerfume = (id: number) => send("DELETE", `/api/admin/perfumes/${id}`);
export const getPerfumeForm = (id: number) => get<PerfumeForm>(`/perfumes/${id}`);
export const savePerfume = (id: number | null, form: PerfumeForm) =>
  id === null ? send("POST", "/api/admin/perfumes", form) : send("PUT", `/api/admin/perfumes/${id}`, form);

export const allNotes = (n: Notes) => [...n.top, ...n.middle, ...n.base, ...n.unstaged];

export const getSuggestion = (notes: string[]) =>
  get<Suggestion>(`/suggestions?${new URLSearchParams(notes.map((n) => ["notes", n]))}`);

/** 사람에게 보여줄 오류 문장 */
export const errorText = (e: unknown) => (e instanceof ApiError && e.text) || "처리하지 못했어요. 잠시 뒤 다시 해 주세요.";
