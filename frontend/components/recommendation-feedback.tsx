"use client";

import { useState, useSyncExternalStore } from "react";
import { ApiError } from "@/lib/auth";
import { isAnswered, sendFeedback, shownKey, type Shown } from "@/lib/feedback";
import { cn } from "@/lib/utils";

const answer = "min-h-11 text-foreground underline decoration-1 underline-offset-[6px] hover:decoration-2 disabled:opacity-50";
const never = () => () => {};

// 추천 아래에 작게: 추천이 마음에 드는지. 누르면 고맙다는 말로 바뀌고, 이미 답한 결과면 처음부터 그 말만 보인다.
export function RecommendationFeedback({ shown, className }: { shown: Shown; className?: string }) {
  const key = shownKey(shown);
  const before = useSyncExternalStore(never, () => isAnswered(key), () => false);
  const [done, setDone] = useState<string | null>(null); // 방금 답한 결과
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function send(good: boolean) {
    setSending(true);
    setError(null);
    try {
      await sendFeedback(shown, good);
      setDone(key);
    } catch (e) {
      setError(
        e instanceof ApiError && e.status === 429 ? (e.text ?? "오늘은 여기까지 받을게요. 내일 다시 알려 주세요.") : "보내지 못했어요. 잠시 뒤 다시 눌러 주세요.",
      );
    } finally {
      setSending(false);
    }
  }

  return (
    <div className={cn("text-center text-sm text-muted-foreground", className)}>
      {before || done === key ? null : (
        <div className="flex flex-wrap items-center justify-center gap-x-5">
          <p className="basis-full sm:basis-auto">추천이 마음에 드세요?</p>
          <button type="button" disabled={sending} onClick={() => send(true)} className={answer}>
            마음에 들어요
          </button>
          <button type="button" disabled={sending} onClick={() => send(false)} className={answer}>
            별로예요
          </button>
        </div>
      )}
      <p aria-live="polite" className={cn((before || done === key) && "flex min-h-11 items-center justify-center", error && "text-destructive")}>
        {before || done === key ? "알려 주셔서 고마워요." : error}
      </p>
    </div>
  );
}
