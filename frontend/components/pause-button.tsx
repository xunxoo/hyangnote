import { cn } from "@/lib/utils";

// 사진 위 오른쪽 위의 멈춤/재생 아이콘 (메인 첫 영상, "향은 시간에 따라 변해요"가 같이 쓴다).
// 흰 아이콘만 (밝은 벽 위에서도 보이게 옅은 그림자). 누르는 영역은 44px, 키보드로 오면 흰 테두리.
export function PauseButton({ paused, label, onClick, className }: { paused: boolean; label: string; onClick: () => void; className?: string }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      className={cn(
        "absolute top-2 right-2 flex size-11 items-center justify-center text-white drop-shadow-[0_1px_3px_rgb(0_0_0/0.35)] focus-visible:outline-white md:top-4 md:right-4",
        className,
      )}
    >
      <svg viewBox="0 0 16 16" aria-hidden className="size-[18px] fill-current">
        {paused ? <path d="M4 2.5v11l9-5.5z" /> : <path d="M4 2.5h3v11H4zM9 2.5h3v11H9z" />}
      </svg>
    </button>
  );
}
