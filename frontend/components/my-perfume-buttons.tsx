"use client";

import { Check, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { cn } from "@/lib/utils";
import {
  loadedState,
  reactionOf,
  setOwned,
  setReaction,
  useMyPerfumes,
} from "@/lib/my-perfumes";

let closeNotice = () => {}; // 지금 떠 있는 안내창을 닫는다

// 누를 때 로그인 안 했거나 실패했으면 버튼 옆에 짧게 알린다. 안내창은 화면 전체에서 한 번에 하나만 뜬다.
function useAction() {
  const state = useMyPerfumes();
  const [message, setMessage] = useState<"login" | "error" | null>(null);
  const [busy, setBusy] = useState(false);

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

  const notice =
    message === "login" ? (
      <p role="status" className="text-sm text-muted-foreground">
        저장하려면{" "}
        <Link href="/login" className="text-foreground underline underline-offset-4">
          로그인
        </Link>
        해 주세요
      </p>
    ) : message === "error" ? (
      <p role="alert" className="text-sm text-destructive">
        저장하지 못했어요. 다시 눌러 주세요.
      </p>
    ) : null;

  return { state, busy, run, notice };
}

// 하트(찜). 다시 누르면 취소. 사진 위 오른쪽에 올라가도록 relative z-10. 알림 글은 하트 아래 오른쪽에 띄운다.
export function LikeButton({ perfumeId, name, className }: { perfumeId: number; name?: string; className?: string }) {
  const { state, busy, run, notice } = useAction();
  const liked = state.status === "ready" && reactionOf(state.data, perfumeId) === "LIKE";

  return (
    <div className={cn("z-10", className)}>
      <button
        type="button"
        aria-label={name ? `${name} 찜하기` : "찜하기"}
        aria-pressed={liked}
        disabled={busy}
        onClick={() => run(() => setReaction(perfumeId, liked ? null : "LIKE"))}
        className="flex size-11 items-center justify-center text-foreground disabled:opacity-50"
      >
        <svg viewBox="0 0 24 24" aria-hidden className={cn("size-[23px] stroke-current stroke-[1.3]", liked ? "fill-current" : "fill-none")}>
          <path d="M12 20.3S4 15.4 4 9.5A4.3 4.3 0 0 1 12 7.3 4.3 4.3 0 0 1 20 9.5c0 5.9-8 10.8-8 10.8z" />
        </svg>
      </button>
      {notice && (
        <div className="absolute top-full right-0 w-max max-w-52 border border-border bg-white px-3 py-2 text-right">{notice}</div>
      )}
    </div>
  );
}

// 가지고 있어요. 찜과 따로 켜고 끈다. 켜면 검은 선과 체크 표시.
export function OwnedButton({ perfumeId, name }: { perfumeId: number; name: string }) {
  const { state, busy, run, notice } = useAction();
  const owned = state.status === "ready" && state.data.owned.some((p) => p.id === perfumeId);

  return (
    <div className="relative">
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
      {notice && (
        <div className="absolute top-full right-0 w-max max-w-52 border border-border bg-white px-3 py-2 text-right">{notice}</div>
      )}
    </div>
  );
}

// "나를 위한 추천" 카드에만 붙는 × (관심 없어요). 싫어요로 저장해서 비슷한 향수도 덜 나오게 한다.
// 누르자마자 onHide로 목록에서 빼고, 저장에 실패하면 다시 보이게 한다.
export function NotInterestedButton({
  perfumeId,
  onHide,
  onRestore,
}: {
  perfumeId: number;
  onHide: () => void;
  onRestore: () => void;
}) {
  const { busy, run } = useAction();
  return (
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
  );
}
