"use client";

import Image from "next/image";
import Link from "next/link";
import { useEffect, useReducer, useRef, useState, useSyncExternalStore } from "react";
import { PauseButton } from "@/components/pause-button";
import { buttonVariants } from "@/components/ui/button";
import { initialTimeline, STAGE_MS, timelineReducer, timelineRunning } from "@/lib/timeline";
import { cn } from "@/lib/utils";

const REDUCED_MOTION = "(prefers-reduced-motion: reduce)";
const subscribeMotion = (onChange: () => void) => {
  const mq = window.matchMedia(REDUCED_MOTION);
  mq.addEventListener("change", onChange);
  return () => mq.removeEventListener("change", onChange);
};
const subscribeHidden = (onChange: () => void) => {
  document.addEventListener("visibilitychange", onChange);
  return () => document.removeEventListener("visibilitychange", onChange);
};

export type TimelineStage = {
  time: string; // 예: "뿌린 직후"
  photo: string; // public/images/notes의 사진 (세 장 모두 창문과 테이블이 같은 자리라 겹쳐 바꾼다)
  alt: string;
  notes: string[]; // 이 단계의 실제 노트 이름
  description: string;
};

// "향은 시간에 따라 변해요": 왼쪽 사진, 오른쪽 글. PC 높이 580px, 넓어지면 사진(폭의 절반)이 가로 1.75배보다 납작해지지 않게 같이 커진다.
// 화면에 보이기 시작하면 "뿌린 직후"부터 5초마다 다음 단계로 (끝나면 처음으로). 고른 탭 위의 선이 5초 동안 차오르고 다 차면 넘어간다.
// 탭을 직접 누르면 그 단계에서 멈춘다(선은 꽉 찬 채로). 키보드로 안에 들어와 있거나, 화면이나 브라우저 탭에서 안 보이면 멈췄다가 이어 간다. 마우스를 올려도 멈추지 않는다.
// 움직임 줄이기면 저절로 넘어가지 않는다. 화면 읽기 프로그램은 직접 눌렀을 때만 읽는다. 시간 탭을 누르면 사진과 노트가 바뀐다 (누를 때만 바뀐다).
export function ScentTimeline({ stages, perfumeHref, perfumeName }: { stages: TimelineStage[]; perfumeHref: string; perfumeName: string }) {
  // prev: 바로 전 사진. 새 사진이 그 위에서 0.8초 동안 나타나야 중간에 바탕이 비치지 않는다.
  const [state, dispatch] = useReducer(timelineReducer, initialTimeline);
  const { active, prev } = state;
  const ref = useRef<HTMLElement>(null);
  const [visible, setVisible] = useState(false);
  const [paused, setPaused] = useState(false); // 멈춤 버튼
  const [focus, setFocus] = useState(false);
  const reduced = useSyncExternalStore(subscribeMotion, () => window.matchMedia(REDUCED_MOTION).matches, () => true);
  const hidden = useSyncExternalStore(subscribeHidden, () => document.hidden, () => false);
  const running = timelineRunning(state, { paused, focus, visible, hidden, reduced });
  const filling = state.auto && !reduced; // 선이 차오르는 중 (멈춰 있으면 그 자리에서 기다린다)

  // 멈춤 버튼: 넘어가는 중이면 멈추고, 멈췄거나 탭을 눌러 꺼졌으면 지금 단계부터 다시
  function togglePlay() {
    if (state.auto && !paused) return setPaused(true);
    setPaused(false);
    if (!state.auto) dispatch({ type: "play" });
  }

  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => setVisible(entry.isIntersecting), { threshold: 0.3 });
    observer.observe(ref.current!);
    return () => observer.disconnect();
  }, []);

  return (
    <section
      ref={ref}
      aria-labelledby="time-title"
      // 키보드로 들어온 것만 멈춘다. 마우스로 누른 탭·버튼은 :focus-visible이 아니라서 포커스가 남아도 계속 넘어간다
      onFocus={(e) => setFocus(e.target.matches(":focus-visible"))}
      onBlur={(e) => !e.currentTarget.contains(e.relatedTarget) && setFocus(false)}
      className="grid md:h-[max(580px,calc(var(--page-w)/3.5))] md:grid-cols-2">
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
        {!reduced && (
          <PauseButton
            paused={!state.auto || paused}
            onClick={togglePlay}
            label={state.auto && !paused ? "저절로 넘기기 멈추기" : "저절로 넘기기 다시 하기"}
            className="z-20"
          />
        )}
      </div>
      <div className="flex flex-col items-center justify-center px-[22px] pt-11 pb-[60px] text-center md:px-8 md:py-12 lg:px-16">
        <h2 id="time-title" className="text-[28px] sm:text-[38px]">향은 시간에 따라 변해요</h2>
        <div role="tablist" aria-label="뿌린 뒤 지난 시간" className="mt-[30px] mb-[34px] flex border-t border-border">
          {stages.map((s, i) => (
            <button
              key={s.time}
              type="button"
              role="tab"
              aria-selected={i === active}
              aria-controls="time-panel"
              onClick={() => dispatch({ type: "select", index: i })}
              className="relative min-h-11 px-4 pt-3.5 text-[15px] whitespace-nowrap text-muted-foreground aria-selected:text-foreground sm:px-[26px] sm:pt-4 md:px-4 lg:px-[26px]"
            >
              {/* 고른 탭 위의 검은 선: 자동이면 5초 동안 왼쪽부터 차오르고, 다 차면 다음으로. 직접 고르면 꽉 찬 채로 */}
              {i === active && (
                <span
                  key={state.cycle}
                  aria-hidden
                  onAnimationEnd={() => dispatch({ type: "tick", count: stages.length })}
                  style={filling ? { animationDuration: `${STAGE_MS}ms`, animationPlayState: running ? "running" : "paused" } : undefined}
                  className={cn("absolute inset-x-0 -top-px h-px origin-left bg-foreground", filling && "animate-timeline-fill")}
                />
              )}
              {s.time}
            </button>
          ))}
        </div>
        {/* 세 단계 글을 모두 같은 칸에 겹쳐 두고 고른 것만 보인다: 칸 높이가 가장 긴 글에 맞춰져 탭을 눌러도 아래가 밀리지 않는다 */}
        <div id="time-panel" role="tabpanel" aria-live={state.manual ? "polite" : "off"} className="grid">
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
