"use client";

import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { buttonVariants } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export type TimelineStage = {
  time: string; // 예: "뿌린 직후"
  photo: string; // public/images/notes의 사진 (세 장 모두 창문과 테이블이 같은 자리라 겹쳐 바꾼다)
  alt: string;
  notes: string[]; // 이 단계의 실제 노트 이름
  description: string;
};

// "향은 시간에 따라 변해요": 왼쪽 사진, 오른쪽 글. 시간 탭을 누르면 사진과 노트가 바뀐다 (누를 때만 바뀐다).
export function ScentTimeline({ stages, perfumeHref, perfumeName }: { stages: TimelineStage[]; perfumeHref: string; perfumeName: string }) {
  // prev: 바로 전 사진. 새 사진이 그 위에서 0.8초 동안 나타나야 중간에 바탕이 비치지 않는다.
  const [{ active, prev }, setShown] = useState({ active: 1, prev: 1 });
  const setActive = (i: number) => setShown((s) => (s.active === i ? s : { active: i, prev: s.active }));

  return (
    <section aria-labelledby="time-title" className="grid md:h-[580px] md:grid-cols-2">
      <div className="relative h-[290px] overflow-hidden bg-muted md:h-full">
        {/* 사진 세 장을 모두 겹쳐 두어 함께 미리 받아 두고(다음 사진을 눌러도 기다리지 않게), 고른 것만 맨 위에 보인다 */}
        {stages.map((s, i) => (
          <Image
            key={s.photo}
            src={s.photo}
            alt={i === active ? s.alt : ""}
            fill
            sizes="(min-width: 768px) 50vw, 100vw"
            quality={90}
            className={cn(
              // 재료가 오른쪽에 있어 잘릴 때는 오른쪽 아래를 남긴다. 확대나 이동 없이 투명도만 바꾼다.
              "object-cover object-[70%_60%] transition-opacity duration-800 ease-in-out motion-reduce:transition-none",
              i === active ? "z-10 opacity-100" : i === prev ? "opacity-100" : "opacity-0",
            )}
          />
        ))}
      </div>
      <div className="flex flex-col items-center justify-center px-[22px] pt-11 pb-[60px] text-center md:px-16 md:py-12">
        <h2 id="time-title" className="text-[28px] sm:text-[38px]">향은 시간에 따라 변해요</h2>
        <div role="tablist" aria-label="뿌린 뒤 지난 시간" className="mt-[30px] mb-[34px] flex border-t border-border">
          {stages.map((s, i) => (
            <button
              key={s.time}
              type="button"
              role="tab"
              aria-selected={i === active}
              aria-controls="time-panel"
              onClick={() => setActive(i)}
              className="relative min-h-11 px-4 pt-3.5 text-[15px] text-muted-foreground aria-selected:text-foreground aria-selected:before:absolute aria-selected:before:inset-x-0 aria-selected:before:-top-px aria-selected:before:h-px aria-selected:before:bg-foreground sm:px-[26px] sm:pt-4"
            >
              {s.time}
            </button>
          ))}
        </div>
        {/* 세 단계 글을 모두 같은 칸에 겹쳐 두고 고른 것만 보인다: 칸 높이가 가장 긴 글에 맞춰져 탭을 눌러도 아래가 밀리지 않는다 */}
        <div id="time-panel" role="tabpanel" aria-live="polite" className="grid">
          {stages.map((s, i) => (
            <div key={s.time} aria-hidden={i !== active} className={cn("[grid-area:1/1]", i !== active && "invisible")}>
              <p className="font-heading text-[40px] leading-[1.2] sm:text-[52px]">{s.notes.join(", ")}</p>
              <p className="mx-auto mt-4 mb-7 max-w-[24em] text-base font-light text-muted-foreground sm:text-[17px]">{s.description}</p>
            </div>
          ))}
        </div>
        <Link href={perfumeHref} className={buttonVariants()}>
          {perfumeName} 보기
        </Link>
      </div>
    </section>
  );
}
