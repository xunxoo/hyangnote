import type { Metadata } from "next";
import { NO_INDEX } from "@/lib/metadata";

// 화면이 브라우저에서 그려져서(use client) 탭 제목만 여기서 정한다
export const metadata: Metadata = { ...NO_INDEX, title: "내 향노트" };

export default function Layout({ children }: LayoutProps<"/me">) {
  return children;
}
