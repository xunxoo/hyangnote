// 백엔드 API 타입과 호출 함수.
// 서버 컴포넌트는 백엔드에 직접, 브라우저는 같은 주소의 /api(next.config.ts의 rewrites)로 요청한다.

export type PerfumeSummary = {
  id: number;
  brand: string;
  name: string;
  concentration: string | null;
  releaseYear: number | null;
  family: string | null; // 한글 계열
  familyCode: string | null; // Scento 계열 이름 (필터·색 카드용)
  brandKo: string | null; // 한글 브랜드 이름 (예: 르라보)
  nameKo: string | null; // 한글 향수 이름 (예: 상탈 33)
  brandId: number;
};

export type Brand = {
  id: number;
  name: string;
  nameKo: string | null;
  perfumeCount: number;
};

export type Page<T> = {
  content: T[];
  page: number; // 0부터
  size: number;
  totalElements: number;
  totalPages: number;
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
};

const BASE = typeof window === "undefined" ? (process.env.BACKEND_URL ?? "http://localhost:8080") : "";

async function get<T>(path: string): Promise<T | null> {
  const res = await fetch(`${BASE}${path}`, { cache: "no-store" });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: ${path}`);
  return res.json() as Promise<T>;
}

export type PerfumeQuery = {
  q?: string;
  family?: string;
  season?: string;
  brand?: number;
  sort?: "id" | "popular"; // popular: Scento 인기 순위 순 (순위 없는 향수는 뒤)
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
