import type { Metadata } from "next";

// 화면이 브라우저에서 그려져서(use client) 탭 제목만 여기서 정한다
export const metadata: Metadata = { title: "추천 만족도" };

export default function Layout({ children }: LayoutProps<"/admin/feedback">) {
  return children;
}
