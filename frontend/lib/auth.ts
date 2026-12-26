// 로그인 관련 호출. 브라우저(클라이언트 컴포넌트)에서만 쓴다: 세션 쿠키가 브라우저에 있기 때문.

export type Me = {
  provider: "kakao" | "google";
  nickname: string;
  role: "USER" | "ADMIN";
  createdAt: string; // ISO 시각
  preferredGender: "FEMALE" | "MALE" | "ANY" | null; // 찾는 향수, 고른 적 없으면 null
};

/** 로그인 안 했으면 null. */
export async function getMe(): Promise<Me | null> {
  const res = await fetch("/api/me", { cache: "no-store" });
  if (res.status === 401) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: /api/me`);
  return res.json() as Promise<Me>;
}

// 상태를 바꾸는 요청에는 CSRF 토큰이 필요하다. 서버가 준 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보낸다.
function csrfToken(): string {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : "";
}

/** 아직 백엔드에 요청한 적이 없어 CSRF 쿠키가 없으면 하나 받아 온다 (서버가 모든 응답에 쿠키를 준다). */
async function ensureCsrfToken(): Promise<string> {
  if (!csrfToken()) await fetch("/api/health", { cache: "no-store" });
  return csrfToken();
}

/** text: 서버나 nginx(요청이 너무 잦을 때)가 준 안내 문장 (없으면 undefined) */
export class ApiError extends Error {
  constructor(public status: number, path: string, public text?: string) {
    super(`API 오류 ${status}: ${path}`);
  }
}

/** 상태를 바꾸는 요청. body가 있으면 JSON으로 보낸다. 실패하면 ApiError. */
export async function send(method: "POST" | "PUT" | "DELETE", path: string, body?: unknown) {
  const headers: Record<string, string> = { "X-XSRF-TOKEN": await ensureCsrfToken() };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  if (!res.ok) throw new ApiError(res.status, path, ((await res.json().catch(() => null)) as { text?: string } | null)?.text);
  return res;
}

export const logout = () => send("POST", "/api/logout");
export const withdraw = () => send("DELETE", "/api/me");

export const PROVIDER_LABELS: Record<Me["provider"], string> = { kakao: "카카오", google: "구글" };
