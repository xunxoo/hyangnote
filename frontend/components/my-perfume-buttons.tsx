"use client";

import { Check, X } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { cn } from "@/lib/utils";
import {
  loadedState,
  reactionOf,
  setOwned,
  setReaction,
  useMyPerfumes,
} from "@/lib/my-perfumes";

const NOTICE_MS = 5000; // 안내창이 저절로 사라지는 시간
let closeNotice = () => {}; // 지금 떠 있는 안내창을 닫는다

// 누를 때 로그인 안 했거나 실패했으면 버튼 아래에 짧게 알린다. 안내창은 화면 전체에서 한 번에 하나만 뜬다.
// 바깥을 누르거나 Esc를 누르거나 5초가 지나면 닫힌다. 마우스가 올라가 있거나 안의 링크에 초점이 있으면 그대로 두고, 벗어나면 다시 5초를 센다.
// noticePlace: 안내창 자리 (가장 가까운 relative/absolute 틀 기준)
function useAction(noticePlace: string) {
  const state = useMyPerfumes();
  const [message, setMessage] = useState<"login" | "error" | null>(null);
  const [busy, setBusy] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const timer = useRef<number>(undefined);

  function startTimer() {
    clearTimeout(timer.current);
    timer.current = window.setTimeout(() => {
      if (!box.current?.matches(":hover, :focus-within")) setMessage(null);
    }, NOTICE_MS);
  }

  useEffect(() => {
    if (!message) return;
    function onPointerDown(e: PointerEvent) {
      if (!box.current?.contains(e.target as Node)) setMessage(null);
    }
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== "Escape") return;
      // 안의 링크에 있던 초점은 누른 버튼으로 돌려준다
      if (box.current?.contains(document.activeElement)) (box.current.previousElementSibling as HTMLElement | null)?.focus();
      setMessage(null);
    }
    startTimer();
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      clearTimeout(timer.current);
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [message]);

  function show(next: "login" | "error") {
    closeNotice();
    closeNotice = () => setMessage(null);
    setMessage(next);
  }

  async function run(action: () => Promise<void>) {
    if (busy) return;
    setBusy(true);
    closeNotice();
    try {
      // 페이지가 막 열려 내 향수를 아직 받는 중이면, 누른 것을 버리지 않고 받은 뒤에 처리한다
      const current = state.status === "loading" ? await loadedState() : state;
      if (current.status === "anonymous") show("login");
      else if (current.status === "ready") await action();
    } catch {
      show("error");
    } finally {
      setBusy(false);
    }
  }

  const notice = message && (
    <div
      ref={box}
      onPointerLeave={startTimer}
      onBlur={startTimer}
      className={cn("absolute z-10 w-max border border-border bg-white px-3 py-2 text-right text-sm", noticePlace)}
    >
      {message === "login" ? (
        <p role="status" className="text-muted-foreground">
          저장하려면{" "}
          <Link href="/login" className="text-foreground underline underline-offset-4">
            로그인
          </Link>
          해 주세요
        </p>
      ) : (
        <p role="alert" className="text-destructive">
          저장하지 못했어요. 다시 눌러 주세요.
        </p>
      )}
    </div>
  );

  return { state, busy, run, notice };
}

// 상세 화면의 두 버튼: 버튼 줄(absolute) 아래 오른쪽 끝, 같은 자리
const DETAIL_NOTICE = "top-full right-0";
// 카드: 사진(relative) 안, 하트 아래 오른쪽. 좁은 카드에서도 사진 폭을 넘지 않게
const CARD_NOTICE = "top-12 right-1 max-w-[calc(100%-0.5rem)]";

// 하트(찜). 다시 누르면 취소. card면 사진 위 오른쪽에 올린다.
export function LikeButton({ perfumeId, name, card = false }: { perfumeId: number; name: string; card?: boolean }) {
  const { state, busy, run, notice } = useAction(card ? CARD_NOTICE : DETAIL_NOTICE);
  const liked = state.status === "ready" && reactionOf(state.data, perfumeId) === "LIKE";

  return (
    <>
      <button
        type="button"
        aria-label={`${name} 찜하기`}
        aria-pressed={liked}
        disabled={busy}
        onClick={() => run(() => setReaction(perfumeId, liked ? null : "LIKE"))}
        className={cn("flex size-11 items-center justify-center text-foreground disabled:opacity-50", card && "absolute top-1 right-1 z-10")}
      >
        <svg viewBox="0 0 24 24" aria-hidden className={cn("size-[23px] stroke-current stroke-[1.3]", liked ? "fill-current" : "fill-none")}>
          <path d="M12 20.3S4 15.4 4 9.5A4.3 4.3 0 0 1 12 7.3 4.3 4.3 0 0 1 20 9.5c0 5.9-8 10.8-8 10.8z" />
        </svg>
      </button>
      {notice}
    </>
  );
}

// 가지고 있어요. 찜과 따로 켜고 끈다. 켜면 검은 선과 체크 표시.
export function OwnedButton({ perfumeId, name }: { perfumeId: number; name: string }) {
  const { state, busy, run, notice } = useAction(DETAIL_NOTICE);
  const owned = state.status === "ready" && state.data.owned.some((p) => p.id === perfumeId);

  return (
    <>
      <button
        type="button"
        aria-label={`${name} 가지고 있어요`}
        aria-pressed={owned}
        disabled={busy}
        onClick={() => run(() => setOwned(perfumeId, !owned))}
        className="inline-flex min-h-11 items-center gap-1.5 border border-border bg-white px-3 text-[15px] text-muted-foreground hover:text-foreground disabled:opacity-50 aria-pressed:border-foreground aria-pressed:text-foreground"
      >
        {owned && <Check aria-hidden className="size-4 stroke-[1.3]" />}
        가지고 있어요
      </button>
      {notice}
    </>
  );
}

// "나를 위한 추천" 카드에만 붙는 × (관심 없어요). 싫어요로 저장해서 비슷한 향수도 덜 나오게 한다.
// 누르자마자 onHide로 목록에서 빼고, 저장에 실패하면 다시 보이게 하고 알린다.
export function NotInterestedButton({
  perfumeId,
  onHide,
  onRestore,
}: {
  perfumeId: number;
  onHide: () => void;
  onRestore: () => void;
}) {
  const { busy, run, notice } = useAction(CARD_NOTICE);
  return (
    <>
      <button
        type="button"
        aria-label="관심 없어요"
        title="관심 없어요"
        disabled={busy}
        onClick={() =>
          run(async () => {
            onHide();
            try {
              await setReaction(perfumeId, "DISLIKE");
            } catch (e) {
              onRestore();
              throw e;
            }
          })
        }
        className="absolute top-1 left-1 z-10 flex size-11 items-center justify-center text-foreground disabled:opacity-50"
      >
        <X className="size-5 stroke-[1.3]" />
      </button>
      {notice}
    </>
  );
}
