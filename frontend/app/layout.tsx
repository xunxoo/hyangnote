import type { Metadata } from "next";
import Link from "next/link";
import { Noto_Sans_KR } from "next/font/google";
import { UserMenu } from "@/components/user-menu";
import "./globals.css";

// 한글 글자는 Google Fonts가 글자 범위별로 나눠서 필요한 것만 받는다. subsets는 미리 받을 라틴 글자.
const notoSansKr = Noto_Sans_KR({ variable: "--font-sans", subsets: ["latin"] });

export const metadata: Metadata = {
  title: "향노트",
  description: "취향 기반 향수 추천 서비스",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`${notoSansKr.variable} h-full antialiased`}>
      <body className="flex min-h-full flex-col font-sans">
        <header className="border-b bg-background/80">
          <nav className="mx-auto flex h-14 max-w-5xl items-center justify-between px-4">
            <Link href="/" className="text-lg font-bold text-primary">
              향노트
            </Link>
            <div className="flex items-center gap-5">
              <Link href="/taste" className="text-sm text-muted-foreground hover:text-foreground">
                취향 테스트
              </Link>
              <Link href="/perfumes" className="text-sm text-muted-foreground hover:text-foreground">
                향수 찾기
              </Link>
              <UserMenu />
            </div>
          </nav>
        </header>
        <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-8">{children}</main>
        <footer className="border-t py-6 text-center text-xs text-muted-foreground">
          <p>
            향수 데이터: <a href="https://www.scento.com/perfume-database" className="underline">Scento</a> (CC BY 4.0)
          </p>
          <p className="mt-2 space-x-3">
            <Link href="/terms" className="hover:underline">이용약관</Link>
            <Link href="/privacy" className="hover:underline">개인정보처리방침</Link>
          </p>
        </footer>
      </body>
    </html>
  );
}
