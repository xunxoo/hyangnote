import type { Metadata, Viewport } from "next";
import { Gowun_Batang } from "next/font/google";
import Link from "next/link";
import { SiteFooter } from "@/components/site-footer";
import { HeaderIcons } from "@/components/user-menu";
import { cn, pageBox } from "@/lib/utils";
// 글자 범위별로 나뉜 파일이라 화면에 쓰인 글자가 든 파일만 받는다
import "pretendard/dist/web/variable/pretendardvariable-dynamic-subset.css";
import "./globals.css";

// 제목·로고·향수 이름·버튼용 명조. 한글 파일은 글자 범위별로 나뉘어 필요한 것만 받는다.
const batang = Gowun_Batang({ weight: "400", subsets: ["latin"], variable: "--font-batang", display: "swap" });

export const metadata: Metadata = {
  title: "향노트",
  description: "취향 기반 향수 추천 서비스",
};

export const viewport: Viewport = { themeColor: "#ffffff" };

const iconLink = "flex size-11 items-center justify-center";

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`h-full antialiased ${batang.variable}`}>
      <body className="flex min-h-full flex-col font-sans">
        <a
          href="#main"
          className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:border focus:border-foreground focus:bg-white focus:px-4 focus:py-2"
        >
          본문으로 건너뛰기
        </a>
        {/* 왼쪽 검색, 가운데 로고, 오른쪽 찜과 로그인. 메뉴는 로고 아래 한 줄 */}
        <header className="text-center">
          <div className="grid grid-cols-[1fr_auto_1fr] items-center px-2.5 pt-3 sm:px-8 sm:pt-5">
            <Link href="/perfumes" aria-label="향수 검색" className={`${iconLink} justify-self-start`}>
              <svg viewBox="0 0 24 24" aria-hidden className="size-[23px] fill-none stroke-current stroke-[1.3]">
                <circle cx="10.5" cy="10.5" r="6.5" />
                <path d="m15.5 15.5 5 5" />
              </svg>
            </Link>
            <Link href="/" className="font-heading text-[27px] leading-tight tracking-[0.02em] sm:text-[34px]">
              향노트
            </Link>
            <HeaderIcons className="justify-self-end" />
          </div>
          <nav aria-label="주 메뉴" className="flex justify-center gap-[26px] pt-2 pb-3 text-[15.5px] font-light sm:gap-11 sm:pt-3 sm:pb-5 sm:text-[17px]">
            <Link href="/taste" className="py-2.5 hover:underline hover:underline-offset-4">
              취향 테스트
            </Link>
            <Link href="/perfumes" className="py-2.5 hover:underline hover:underline-offset-4">
              향수 찾기
            </Link>
            <Link href="/#gift" className="py-2.5 hover:underline hover:underline-offset-4">
              선물하기
            </Link>
          </nav>
        </header>
        {/* 페이지 맨 바깥에 data-bleed가 있으면 가운데 정렬 틀을 풀고 화면 끝까지 쓴다 (메인 화면) */}
        <main
          id="main"
          className={cn(pageBox, "flex-1 has-[>[data-bleed]]:max-w-none has-[>[data-bleed]]:p-0")}
        >
          {children}
        </main>
        <SiteFooter />
      </body>
    </html>
  );
}
