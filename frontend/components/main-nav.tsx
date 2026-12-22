"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const MENU = [
  { href: "/taste", label: "취향 테스트" },
  { href: "/consult", label: "향 상담" },
  { href: "/perfumes", label: "향수 찾기" },
];

// 로고 아래 메뉴. 지금 보고 있는 메뉴에 밑줄
export function MainNav() {
  const path = usePathname();
  return (
    <nav aria-label="주 메뉴" className="flex justify-center gap-[26px] pt-2 pb-3 text-[15.5px] font-light sm:gap-11 sm:pt-3 sm:pb-5 sm:text-[17px]">
      {MENU.map((m) => (
        <Link
          key={m.href}
          href={m.href}
          aria-current={path === m.href || path.startsWith(`${m.href}/`) ? "page" : undefined}
          className="py-2.5 underline-offset-4 hover:underline aria-[current]:underline"
        >
          {m.label}
        </Link>
      ))}
    </nav>
  );
}
