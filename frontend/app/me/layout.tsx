import type { Metadata } from "next";

// 화면이 브라우저에서 그려져서(use client) 탭 제목만 여기서 정한다
export const metadata: Metadata = { title: "내 향노트" };

export default function Layout({ children }: LayoutProps<"/me">) {
  return children;
}
