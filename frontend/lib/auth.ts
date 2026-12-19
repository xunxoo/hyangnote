// 로그인 관련 호출. 브라우저(클라이언트 컴포넌트)에서만 쓴다: 세션 쿠키가 브라우저에 있기 때문.

export type Me = {
  provider: "kakao" | "google";
  nickname: string;
  role: "USER" | "ADMIN";
  createdAt: string; // ISO 시각
};

/** 로그인 안 했으면 null. */
export async function getMe(): Promise<Me | null> {
  const res = await fetch("/api/me", { cache: "no-store" });
  if (res.status === 401) return null;
  if (!res.ok) throw new Error(`API 오류 ${res.status}: /api/me`);
  return res.json() as Promise<Me>;
}

// 상태를 바꾸는 요청에는 CSRF 토큰이 필요하다. 서버가 준 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 돌려보낸다.
export function csrfToken(): string {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : "";
}

async function send(method: "POST" | "DELETE", path: string) {
  const res = await fetch(path, { method, headers: { "X-XSRF-TOKEN": csrfToken() } });
  if (!res.ok) throw new Error(`API 오류 ${res.status}: ${path}`);
}

export const logout = () => send("POST", "/api/logout");
export const withdraw = () => send("DELETE", "/api/me");

export const PROVIDER_LABELS: Record<Me["provider"], string> = { kakao: "카카오", google: "구글" };
