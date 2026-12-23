"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { type ReactNode, useCallback, useEffect, useRef, useState } from "react";
import { cn } from "@/lib/utils";

const arrow =
  "absolute z-20 hidden size-11 -translate-y-1/2 items-center justify-center border border-foreground bg-white text-foreground transition-colors duration-200 hover:bg-foreground hover:text-white motion-reduce:transition-none";

// 메인의 가로 줄(향수 줄, "나를 위한 추천"). 768px부터 줄 양 끝, 병 사진 높이 가운데에 화살표 버튼.
// 누르면 보이는 만큼 넘기고, 카드 왼쪽 끝에 맞춰 멈춘다 (카드가 반쯤 잘린 채로 시작하지 않게). 휴대폰은 손가락으로 넘긴다.
// 맨 앞이면 왼쪽, 맨 끝이면 오른쪽 버튼을 숨기고, 넘길 게 없으면 둘 다 숨긴다. 계열 탭을 바꾸면 key를 바꿔 맨 앞으로.
// 줄 아래 가운데에 160px 가는 회색 선, 지금 보이는 만큼만 검게 (휴대폰에서도). 넘길 게 없으면 숨기고, 화면 읽기 프로그램은 읽지 않는다.
export function ScrollRow({ className, children }: { className: string; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  const [edge, setEdge] = useState({ start: true, end: true, left: 0, width: 1 }); // left, width: 보이는 부분 (전체 대비 비율)

  const update = useCallback(() => {
    const el = ref.current;
    if (!el) return;
    setEdge({
      start: el.scrollLeft <= 1,
      end: el.scrollLeft + el.clientWidth >= el.scrollWidth - 1,
      left: el.scrollLeft / el.scrollWidth,
      width: el.clientWidth / el.scrollWidth,
    });
  }, []);

  useEffect(() => {
    const el = ref.current!;
    update();
    const observer = new ResizeObserver(update);
    observer.observe(el);
    return () => observer.disconnect();
  }, [update]);

  function go(dir: 1 | -1) {
    const el = ref.current!;
    const cards = ([...el.children] as HTMLElement[]).filter((c) => c.offsetWidth > 0); // 감춘 카드(×)는 뺀다
    const pad = cards[0]?.offsetLeft ?? 0; // 줄의 왼쪽 여백 (첫 카드 위치)
    const goal = dir > 0 ? el.scrollLeft + el.clientWidth : el.scrollLeft - el.clientWidth;
    // 다음: 화면 오른쪽에 걸친 첫 카드를 맨 앞에. 이전: 한 화면 앞에서 가장 가까운 카드 시작에
    const card =
      dir > 0
        ? cards.find((c) => c.offsetLeft + c.offsetWidth > goal - 1) ?? cards[cards.length - 1]
        : cards.find((c) => c.offsetLeft - pad >= goal - 1) ?? cards[0];
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    el.scrollTo({ left: Math.max(0, card.offsetLeft - pad), behavior: reduce ? "auto" : "smooth" });
  }

  return (
    <div className="relative">
      <div ref={ref} data-scroll-row onScroll={update} className={cn("relative", className)}>
        {children}
      </div>
      {/* 병 사진(카드 폭의 1.2배 높이)의 가운데: 카드 폭 292px × 0.6 */}
      {!edge.start && (
        <button type="button" aria-label="이전 향수" onClick={() => go(-1)} className={cn(arrow, "top-[175px] left-0 md:flex")}>
          <ChevronLeft aria-hidden className="size-5" strokeWidth={1.2} />
        </button>
      )}
      {!edge.end && (
        <button type="button" aria-label="다음 향수" onClick={() => go(1)} className={cn(arrow, "top-[175px] right-11 md:flex")}>
          <ChevronRight aria-hidden className="size-5" strokeWidth={1.2} />
        </button>
      )}
      {/* 줄은 왼쪽 여백(18px, 640px부터 44px)만 있어서 그 절반만큼 왼쪽으로 옮겨 화면 가운데에 둔다 */}
      {!(edge.start && edge.end) && (
        <div aria-hidden className="relative mx-auto mt-8 h-px w-40 -translate-x-[9px] bg-border sm:-translate-x-[22px]">
          <div className="absolute inset-y-0 bg-foreground" style={{ left: `${edge.left * 100}%`, width: `${edge.width * 100}%` }} />
        </div>
      )}
    </div>
  );
}
