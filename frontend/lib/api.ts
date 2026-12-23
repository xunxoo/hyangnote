import type { Recommendations } from "@/lib/my-perfumes";

// 백엔드 API 타입과 호출 함수.
// 서버 컴포넌트는 백엔드에 직접, 브라우저는 같은 주소의 /api(next.config.ts의 rewrites)로 요청한다.

export type PerfumeSummary = {
  id: number;
  brand: string;
  name: string;
  concentration: string | null;
  releaseYear: number | null;
  family: string | null; // 한글 계열
  familyCode: string | null; // Scento 계열 이름 (필터와 향수 사진의 병 모양용)
  brandKo: string | null; // 한글 브랜드 이름 (예: 르라보)
  nameKo: string | null; // 한글 향수 이름 (예: 상탈 33)
  brandId: number;
  notes: string[]; // 전체 노트: 탑 → 미들 → 베이스 순
  feel: string | null; // 향 느낌 앞의 두 개로 만든 한 줄 (예: 포근하고 달콤해요.), 없으면 null
};

export type Brand = {
  id: number;
  name: string;
  nameKo: string | null;
  perfumeCount: number;
  officialUrl: string | null; // 공식 사이트 (https)
};

export type Page<T> = {
  content: T[];
  page: number; // 0부터
  size: number;
  totalElements: number;
  totalPages: number;
  popular: boolean; // 나온 향수가 모두 찜이 충분히 모였는지 (백엔드 PerfumeOrder)
};

export type PerfumeDetail = {
  id: number;
  brand: string;
  name: string;
  concentration: string | null;
  releaseYear: number | null;
  sourceUrl: string | null;
  notes: { top: string[]; middle: string[]; base: string[]; unstaged: string[] };
  family: string | null;
  secondaryFamily: string | null;
  character: string[];
  seasons: string[];
  timesOfDay: string[];
  description: string | null;
  familyCode: string | null;
  brandKo: string | null;
  nameKo: string | null;
  brandId: number;
  gender: "FEMALE" | "MALE" | "UNISEX";
  officialUrl: string | null; // 공식 사이트의 향수 주소, 없으면 브랜드 주소
};

export type SimilarPerfume = {
  id: number;
  brand: string;
  name: string;
  family: string | null;
  familyCode: string | null;
  score: number;
  overlapNotes: string[];
  reason: string;
  brandKo: string | null;
  nameKo: string | null;
  brandId: number;
  notes: string[]; // 전체 노트 (향수 사진용)
};

const BASE = typeof window === "undefined" ? (process.env.BACKEND_URL ?? "http://localhost:8080") : "";

async function get<T>(path: string): Promise<T | null> {
  const res = await fetch(`${BASE}${path}`, { cache: "no-store" });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: ${path}`);
  return res.json() as Promise<T>;
}

/**
 * 서버 컴포넌트용: 로그인했는지, 저장한 취향 테스트 결과가 있는지. session은 브라우저가 보낸 세션 쿠키(JSESSIONID) 값.
 * 메인이 "나를 위한 추천" 자리를 처음부터 알맞게 그리려고 쓴다. 다른 쿠키는 백엔드로 넘기지 않는다.
 */
export async function getViewer(session: string | undefined): Promise<{ loggedIn: boolean; tested: boolean }> {
  if (!session) return { loggedIn: false, tested: false };
  const res = await fetch(`${BASE}/api/me/taste-result`, { cache: "no-store", headers: { Cookie: `JSESSIONID=${session}` } });
  if (res.ok) return { loggedIn: true, tested: true };
  if (res.status === 404) return { loggedIn: true, tested: false };
  return { loggedIn: false, tested: false }; // 401(세션 만료)이나 그 밖의 오류는 로그인 안 한 것으로 본다
}

/** 서버 컴포넌트용 나를 위한 추천 (세션 쿠키만 넘긴다). 로그인 안 했거나 실패하면 null: 그때는 화면이 다시 받는다. */
export async function getMyRecommendations(session: string, limit: number): Promise<Recommendations | null> {
  const res = await fetch(`${BASE}/api/me/recommendations?limit=${limit}`, { cache: "no-store", headers: { Cookie: `JSESSIONID=${session}` } });
  return res.ok ? (res.json() as Promise<Recommendations>) : null;
}

export type PerfumeQuery = {
  q?: string;
  family?: string;
  season?: string;
  brand?: number;
  gender?: string; // GENDERS의 code. 이 값인 향수만
  page?: number;
  size?: number;
};

export async function getPerfumes(query: PerfumeQuery): Promise<Page<PerfumeSummary>> {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== "") params.set(key, String(value));
  }
  return (await get<Page<PerfumeSummary>>(`/api/perfumes?${params}`))!;
}

export const getPerfume = (id: number) => get<PerfumeDetail>(`/api/perfumes/${id}`);

// 화면에 정해 둔 향수: DB 번호는 데이터를 다시 넣으면 바뀌므로 브랜드·이름·농도로 찾는다. 없으면 null
export async function findPerfume(brand: string, name: string, concentration: string | null) {
  const hit = (await getPerfumes({ q: name, size: 50 })).content.find(
    (p) => p.brand === brand && p.name === name && p.concentration === concentration,
  );
  return hit ? getPerfume(hit.id) : null;
}

export const getSimilar = (id: number, limit = 10) =>
  get<SimilarPerfume[]>(`/api/perfumes/${id}/similar?limit=${limit}`);

export const getBrands = async () => (await get<Brand[]>("/api/brands"))!;

export const getBrand = (id: number) => get<Brand>(`/api/brands/${id}`);

// 취향 테스트
export type TasteQuestion = { id: string; text: string; answers: { id: string; text: string }[] };

export type TasteType = {
  id: string; // 예: woody. 공유 주소 /taste/types/{id}
  name: string;
  description: string;
  representatives: PerfumeSummary[];
};

export const getTasteQuestions = async () => (await get<TasteQuestion[]>("/api/taste-test/questions"))!;

export const getTasteType = (id: string) => get<TasteType>(`/api/taste-test/types/${encodeURIComponent(id)}`);

// 본 향수 기록: 어디서 들어왔는지. 향수 링크에 ?from=search&pos=3 처럼 붙이면 상세 화면이 기록한다.
export type ViewSource = "search" | "similar" | "taste" | "home" | "recommend";
export const VIEW_SOURCES: ViewSource[] = ["search", "similar", "taste", "home", "recommend"];

export function perfumeHref(id: number, from?: ViewSource, position?: number) {
  if (!from) return `/perfumes/${id}`;
  return `/perfumes/${id}?from=${from}${position ? `&pos=${position}` : ""}`;
}
