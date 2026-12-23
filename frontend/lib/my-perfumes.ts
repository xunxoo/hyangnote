// 내 향수(좋아요 = 하트, 관심 없음 = 추천의 ×, 가지고 있어요)와 본 향수 기록. 브라우저에서만 쓴다.
// 내 향수 목록은 한 번 받아서 페이지의 모든 버튼이 같이 쓰고, 버튼을 누르면 다시 받는다.
import { useEffect, useSyncExternalStore } from "react";
import { VIEW_SOURCES, type PerfumeSummary, type ViewSource } from "@/lib/api";
import { send } from "@/lib/auth";

export type Reaction = "LIKE" | "DISLIKE";

export type MyPerfumes = {
  liked: PerfumeSummary[];
  disliked: PerfumeSummary[];
  owned: PerfumeSummary[]; // 가지고 있는 향수 (찜과 별개)
};

// version: 내 향수가 바뀔 때마다 1씩 늘어난다 (추천을 다시 받는 신호)
export type MyPerfumesState =
  | { status: "loading" }
  | { status: "anonymous" }
  | { status: "error" }
  | { status: "ready"; data: MyPerfumes; version: number };

const LOADING: MyPerfumesState = { status: "loading" };
let state: MyPerfumesState = LOADING;
let loading: Promise<void> | null = null; // 처음 받는 중인 요청 (한 번만 보낸다)
const listeners = new Set<() => void>();

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

async function load() {
  const res = await fetch("/api/me/perfumes", { cache: "no-store" });
  if (res.status === 401) state = { status: "anonymous" };
  else if (!res.ok) state = { status: "error" };
  else {
    const version = state.status === "ready" ? state.version + 1 : 0;
    state = { status: "ready", data: (await res.json()) as MyPerfumes, version };
  }
  listeners.forEach((l) => l());
}

export function useMyPerfumes(): MyPerfumesState {
  const current = useSyncExternalStore(subscribe, () => state, () => LOADING);
  useEffect(() => {
    if (loading) return;
    loading = load().catch(() => {
      state = { status: "error" };
      listeners.forEach((l) => l());
    });
  }, []);
  return current;
}

/** 내 향수를 다시 받는다. version이 올라가 나를 위한 추천도 다시 받는다 (찾는 향수를 바꿨을 때). */
export const refreshMyPerfumes = () => load();

/** 처음 받는 중이면 끝날 때까지 기다린 뒤의 상태. */
export async function loadedState(): Promise<MyPerfumesState> {
  await loading;
  return state;
}

export function reactionOf(data: MyPerfumes, id: number): Reaction | null {
  if (data.liked.some((p) => p.id === id)) return "LIKE";
  if (data.disliked.some((p) => p.id === id)) return "DISLIKE";
  return null;
}

/** null이면 지운다 (하트를 다시 누르면 취소). */
export async function setReaction(perfumeId: number, reaction: Reaction | null) {
  await (reaction ? send("PUT", `/api/me/reactions/${perfumeId}`, { reaction }) : send("DELETE", `/api/me/reactions/${perfumeId}`));
  await load();
}

export async function setOwned(perfumeId: number, owned: boolean) {
  await send(owned ? "PUT" : "DELETE", `/api/me/owned/${perfumeId}`);
  await load();
}

/** 본 향수 기록. 실패해도 화면에는 영향을 주지 않는다. */
export async function recordView(perfumeId: number, from: string | null, pos: string | null) {
  const source = VIEW_SOURCES.includes(from as ViewSource) ? from!.toUpperCase() : null;
  const position = pos && /^\d+$/.test(pos) ? Number(pos) : null;
  try {
    await send("POST", `/api/perfumes/${perfumeId}/views`, { source, position });
  } catch {
    // 기록은 덤이라 무시한다
  }
}

export type Recommendations = { basis: "TASTE_TEST" | "PERSONAL" | "NONE"; perfumes: PerfumeSummary[] };

/** 로그인 안 했으면 null. */
export async function getRecommendations(limit: number): Promise<Recommendations | null> {
  const res = await fetch(`/api/me/recommendations?limit=${limit}`, { cache: "no-store" });
  if (res.status === 401) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: /api/me/recommendations`);
  return res.json() as Promise<Recommendations>;
}
