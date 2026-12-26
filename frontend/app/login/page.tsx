import type { Metadata } from "next";
import Link from "next/link";
import { NO_INDEX } from "@/lib/metadata";

export const metadata: Metadata = { ...NO_INDEX, title: "로그인" };

// 간편 로그인. 버튼은 일반 링크로 백엔드의 /oauth2/authorization/{kakao|google}에 보낸다 (Next.js가 백엔드로 넘김).
// 버튼 모양은 각 회사 가이드를 따른다:
// - 카카오: 배경 #FEE500, 말풍선 심볼 #000000, 글자 #000000 85%, 모서리 12px
// - 구글: 흰 배경, 테두리 #747775, 글자 #1F1F1F, 4색 G 로고, 서비스 이름은 "Google"로 표기, 모서리는 카카오와 같게
export default async function LoginPage({ searchParams }: PageProps<"/login">) {
  const { error } = await searchParams;

  return (
    <div className="mx-auto max-w-sm space-y-10">
      <div className="space-y-3 text-center">
        <h1 className="text-[28px] sm:text-[38px]">로그인</h1>
        <p className="font-light text-muted-foreground sm:text-[17px]">
          로그인하면 찜한 향수와 취향 테스트 결과를 저장하고, 나에게 맞춘 추천을 받을 수 있어요.
        </p>
      </div>

      {error !== undefined && (
        <p role="alert" className="border border-destructive px-4 py-3 text-destructive">
          로그인하지 못했어요. 다시 시도해 주세요.
        </p>
      )}

      <div className="space-y-3">
        <a
          href="/oauth2/authorization/kakao"
          className="flex h-12 w-full items-center justify-center gap-2 rounded-[12px] bg-[#FEE500] text-[15px] font-medium text-black/85"
        >
          <KakaoSymbol />
          카카오로 시작하기
        </a>
        <a
          href="/oauth2/authorization/google"
          className="flex h-12 w-full items-center justify-center gap-2.5 rounded-[12px] border border-[#747775] bg-white text-[15px] font-medium text-[#1F1F1F]"
        >
          <GoogleLogo />
          Google로 시작하기
        </a>
      </div>

      <p className="text-center text-sm text-muted-foreground">
        시작하면 <Link href="/terms" className="underline underline-offset-4">이용약관</Link>과{" "}
        <Link href="/privacy" className="underline underline-offset-4">개인정보처리방침</Link>에 동의하는 것으로 봐요.
      </p>
    </div>
  );
}

function KakaoSymbol() {
  return (
    <svg width="18" height="18" viewBox="0 0 18 18" aria-hidden>
      <path
        fill="#000000"
        d="M9 1.5C4.58 1.5 1 4.32 1 7.8c0 2.24 1.49 4.21 3.73 5.33l-.95 3.48c-.08.3.26.54.52.37l4.15-2.76c.18.01.36.02.55.02 4.42 0 8-2.82 8-6.3S13.42 1.5 9 1.5Z"
      />
    </svg>
  );
}

function GoogleLogo() {
  return (
    <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden>
      <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z" />
      <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z" />
      <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z" />
      <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z" />
    </svg>
  );
}
