"use client";

import { type ReactNode, useState } from "react";

// 필터 목록의 나머지를 "더 보기"로 접어 둔다. 지금 고른 값이 접힌 쪽에 있으면 처음부터 펼친다.
export function MoreChips({ defaultOpen, children }: { defaultOpen: boolean; children: ReactNode }) {
  const [open, setOpen] = useState(defaultOpen);
  return (
    <>
      {open && children}
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        className="min-h-11 text-muted-foreground underline underline-offset-[6px] hover:text-foreground"
      >
        {open ? "접기" : "더 보기"}
      </button>
    </>
  );
}
