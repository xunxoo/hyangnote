"use client";

import { Heart, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { cn } from "@/lib/utils";
import {
  reactionOf,
  setReaction,
  useMyPerfumes,
} from "@/lib/my-perfumes";

// 누를 때 로그인 안 했거나 실패했으면 버튼 옆에 짧게 알린다.
function useAction() {
  const state = useMyPerfumes();
  const [message, setMessage] = useState<"login" | "error" | null>(null);
  const [busy, setBusy] = useState(false);

  async function run(action: () => Promise<void>) {
    if (state.status === "anonymous") {
      setMessage("login");
      return;
    }
    if (state.status !== "ready" || busy) return;
    setBusy(true);
    setMessage(null);
    try {
      await action();
    } catch {
      setMessage("error");
    } finally {
      setBusy(false);
    }
  }

  const notice =
    message === "login" ? (
      <p role="status" className="text-xs text-muted-foreground">
        저장하려면{" "}
        <Link href="/login" className="underline hover:text-foreground">
          로그인
        </Link>
        해 주세요
      </p>
    ) : message === "error" ? (
      <p role="alert" className="text-xs text-destructive">
        저장하지 못했어요. 다시 눌러 주세요.
      </p>
    ) : null;

  return { state, busy, run, notice };
}

// 하트(좋아요). 다시 누르면 취소. 카드 위에 올라가도록 relative z-10.
export function LikeButton({ perfumeId, className }: { perfumeId: number; className?: string }) {
  const { state, busy, run, notice } = useAction();
  const liked = state.status === "ready" && reactionOf(state.data, perfumeId) === "LIKE";

  return (
    <div className={cn("relative z-10 space-y-1", className)}>
      <button
        type="button"
        aria-label="좋아요"
        aria-pressed={liked}
        disabled={busy}
        onClick={() => run(() => setReaction(perfumeId, liked ? null : "LIKE"))}
        className="rounded-full p-1 text-muted-foreground hover:text-primary aria-pressed:text-primary disabled:opacity-50"
      >
        <Heart className={cn("size-5", liked && "fill-current")} />
      </button>
      {notice}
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
      className="absolute top-1.5 right-1.5 z-10 rounded-full bg-background/80 p-1 text-muted-foreground shadow-sm hover:text-foreground disabled:opacity-50"
    >
      <X className="size-4" />
    </button>
  );
}
