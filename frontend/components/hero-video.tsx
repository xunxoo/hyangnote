"use client";

import { getImageProps } from "next/image";
import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { cn } from "@/lib/utils";

type NavigatorWithData = Navigator & { connection?: { saveData?: boolean } };

const REDUCED_MOTION = "(prefers-reduced-motion: reduce)";
const PC_MEDIA = "(min-width: 768px)";
const heroImage = { alt: "", fill: true, sizes: "100vw", quality: 85 } as const;

// 메인과 취향 테스트 시작 맨 위: PC(768px 이상)는 hero-pc, 모바일은 hero-mobile. 사진(영상의 첫 장면)을 먼저 보이고 그 위에 영상을 겹친다.
// picture가 화면에 맞는 사진 하나만 받고, HeroVideo도 화면에 맞는 영상 하나만 받는다.
// 감싸는 틀은 relative이고 크기가 정해져 있어야 한다. position: 사진과 영상에 함께 줄 object-position 클래스.
export function HeroMedia({ alt, position }: { alt: string; position?: string }) {
  const { srcSet: pcSet } = getImageProps({ ...heroImage, src: "/images/notes/hero-pc.jpg" }).props;
  const { props: mobile } = getImageProps({ ...heroImage, src: "/images/notes/hero-mobile.jpg", priority: true });
  return (
    <>
      <picture>
        <source media={PC_MEDIA} srcSet={pcSet} sizes={heroImage.sizes} />
        {/* 화면 폭에 따라 사진을 바꾸려고 next/image가 만든 속성을 picture 안의 img에 쓴다 */}
        <img {...mobile} alt={alt} className={cn("object-cover", position)} />
      </picture>
      <HeroVideo pc="/videos/hero-pc.mp4" mobile="/videos/hero-mobile.mp4" pcMedia={PC_MEDIA} position={position} />
    </>
  );
}

// 메인 맨 위 배경 영상. pcMedia에 맞으면 PC 영상, 아니면 모바일 영상 하나만 붙인다.
// 움직임 줄이기나 데이터 절약을 켰으면 아무것도 그리지 않아 영상을 내려받지 않는다 (아래 사진만 보인다).
function HeroVideo({ pc, mobile, pcMedia, position }: { pc: string; mobile: string; pcMedia: string; position?: string }) {
  const src = useSyncExternalStore(
    (onChange) => {
      const queries = [pcMedia, REDUCED_MOTION].map((q) => window.matchMedia(q));
      queries.forEach((mq) => mq.addEventListener("change", onChange));
      return () => queries.forEach((mq) => mq.removeEventListener("change", onChange));
    },
    () => {
      if (window.matchMedia(REDUCED_MOTION).matches || (navigator as NavigatorWithData).connection?.saveData) return null;
      return window.matchMedia(pcMedia).matches ? pc : mobile;
    },
    () => null, // 서버에서는 그리지 않는다
  );
  // key: 화면 폭이 바뀌어 영상이 바뀌면 새로 붙여서 다시 사진에서 나타나게 한다
  return src ? <Player key={src} src={src} position={position} /> : null;
}

// 사진(같은 장면의 첫 장면) 위에 겹쳐 두고, 재생이 시작되면 0.6초 동안 나타난다. 화면에서 안 보이거나 멈춤을 누르면 멈춘다.
function Player({ src, position }: { src: string; position?: string }) {
  const ref = useRef<HTMLVideoElement>(null);
  const [ready, setReady] = useState(false);
  const [paused, setPaused] = useState(false); // 사용자가 멈춤을 눌렀는지

  useEffect(() => {
    const video = ref.current!;
    video.muted = true; // 소리 없는 영상만 자동 재생된다
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting && !paused) video.play().catch(() => {}); // 재생을 막는 브라우저면 사진만 보인다
      else video.pause();
    });
    observer.observe(video);
    return () => observer.disconnect();
  }, [paused]);

  return (
    <>
      <video
        ref={ref}
        src={src}
        muted
        loop
        playsInline // 아이폰에서 전체 화면으로 튀어나오지 않게
        preload="auto"
        aria-hidden
        onPlaying={() => setReady(true)}
        className={cn(
          "absolute inset-0 size-full object-cover transition-opacity duration-[600ms] ease-(--ease-out)",
          position,
          ready ? "opacity-100" : "opacity-0",
        )}
      />
      {ready && (
        <button
          type="button"
          onClick={() => setPaused(!paused)}
          aria-label={paused ? "배경 영상 재생하기" : "배경 영상 멈추기"}
          // 흰 아이콘만 (밝은 벽 위에서도 보이게 옅은 그림자). 누르는 영역은 44px, 키보드로 오면 흰 테두리.
          className="absolute top-2 right-2 flex size-11 items-center justify-center text-white drop-shadow-[0_1px_3px_rgb(0_0_0/0.35)] focus-visible:outline-white md:top-4 md:right-4"
        >
          <svg viewBox="0 0 16 16" aria-hidden className="size-[18px] fill-current">
            {paused ? <path d="M4 2.5v11l9-5.5z" /> : <path d="M4 2.5h3v11H4zM9 2.5h3v11H9z" />}
          </svg>
        </button>
      )}
    </>
  );
}
