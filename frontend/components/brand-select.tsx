"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { Input } from "@/components/ui/input";

export type BrandOption = { id: number; name: string; nameKo: string | null; perfumeCount: number; href: string };

// 공백을 빼고 소문자로 (백엔드 검색과 같은 규칙: 르라보 = 르 라보)
export const squash = (s: string) => s.replace(/\s+/g, "").toLowerCase();

// 펼치면 검색칸과 브랜드 목록. 한글·영어 이름 어느 쪽으로도 찾는다. 고르면 주소가 바뀐다.
export function BrandSelect({ options, selectedId, allHref }: { options: BrandOption[]; selectedId?: number; allHref: string }) {
  const [query, setQuery] = useState("");
  const ref = useRef<HTMLDetailsElement>(null);

  // 바깥을 누르거나 Esc를 누르면 닫는다 (Esc면 상자 버튼으로 포커스를 돌려준다)
  useEffect(() => {
    const details = ref.current!;
    const onPointerDown = (e: PointerEvent) => {
      if (details.open && !details.contains(e.target as Node)) details.open = false;
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key !== "Escape" || !details.open) return;
      details.open = false;
      details.querySelector("summary")?.focus();
    };
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, []);
  const selected = options.find((b) => b.id === selectedId);
  const q = squash(query);
  const shown = q ? options.filter((b) => squash(b.name).includes(q) || squash(b.nameKo ?? "").includes(q)) : options;
  const item = "flex min-h-11 items-center gap-2 px-3 hover:bg-muted aria-[current]:underline aria-[current]:underline-offset-4";

  return (
    <details ref={ref} className="relative w-full max-w-sm">
      <summary className="flex h-11 cursor-pointer list-none items-center justify-between border border-input bg-white px-4 focus-visible:border-foreground focus-visible:outline-hidden">
        <span>{selected ? (selected.nameKo ?? selected.name) : "전체 브랜드"}</span>
        <span aria-hidden className="text-muted-foreground">▾</span>
      </summary>
      <div className="absolute z-20 mt-1 w-full border border-foreground bg-white p-2">
        <Input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="예: 르라보, Le Labo…"
          autoComplete="off"
          aria-label="브랜드 검색"
          autoFocus
          className="mb-2"
        />
        <ul className="max-h-72 overflow-y-auto">
          {!q && (
            <li>
              <Link href={allHref} aria-current={!selected ? "true" : undefined} className={item}>
                전체 브랜드
              </Link>
            </li>
          )}
          {shown.map((b) => (
            <li key={b.id}>
              <Link
                href={b.href}
                aria-current={b.id === selectedId ? "true" : undefined}
                className={item}
              >
                <span>{b.nameKo ?? b.name}</span>
                {b.nameKo && <span className="text-sm text-muted-foreground">{b.name}</span>}
                <span className="ml-auto text-sm text-muted-foreground">{b.perfumeCount}</span>
              </Link>
            </li>
          ))}
          {shown.length === 0 && <li className="px-3 py-2.5 text-muted-foreground">찾는 브랜드가 없어요.</li>}
        </ul>
      </div>
    </details>
  );
}
