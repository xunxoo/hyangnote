"use client";

import Link from "next/link";
import { useState } from "react";
import { PerfumeCard } from "@/components/perfume-card";
import { Button, buttonVariants } from "@/components/ui/button";
import type { TasteQuestion } from "@/lib/api";
import { postTasteResult, rememberAnswers, type TasteResult } from "@/lib/taste";

// 취향 테스트: 시작 화면 → 질문 하나씩(진행 막대, 이전으로) → 결과.
export function TasteTest({ questions }: { questions: TasteQuestion[] }) {
  const [step, setStep] = useState(-1); // -1: 시작 화면
  const [answers, setAnswers] = useState<string[]>([]);
  const [result, setResult] = useState<TasteResult | null>(null);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function choose(answerId: string) {
    const next = [...answers.slice(0, step), answerId];
    setAnswers(next);
    if (step < questions.length - 1) {
      setStep(step + 1);
      return;
    }
    setSending(true);
    setError(null);
    try {
      const r = await postTasteResult(next);
      if (!r.saved) rememberAnswers(r.answers);
      setResult(r);
    } catch {
      setError("결과를 불러오지 못했습니다. 다시 시도해 주세요.");
    } finally {
      setSending(false);
    }
  }

  function restart() {
    setResult(null);
    setAnswers([]);
    setStep(-1);
  }

  if (result) return <TasteResultView result={result} onRestart={restart} />;

  if (step < 0) {
    return (
      <div className="mx-auto max-w-md space-y-6 py-12 text-center">
        <h1 className="text-2xl font-bold">취향 테스트</h1>
        <p className="text-muted-foreground">
          향수를 몰라도 괜찮아요. 질문 {questions.length}개에 답하면 나에게 맞는 향 유형과 향수를 알려드려요.
        </p>
        <Button size="lg" onClick={() => setStep(0)}>
          시작하기
        </Button>
      </div>
    );
  }

  const q = questions[step];
  return (
    <div className="mx-auto max-w-md space-y-6 py-8">
      <div className="space-y-2">
        <p className="text-sm text-muted-foreground">
          {step + 1} / {questions.length}
        </p>
        <div
          role="progressbar"
          aria-label="진행"
          aria-valuemin={1}
          aria-valuemax={questions.length}
          aria-valuenow={step + 1}
          className="h-2 overflow-hidden rounded-full bg-muted"
        >
          <div className="h-full bg-primary transition-all" style={{ width: `${((step + 1) / questions.length) * 100}%` }} />
        </div>
      </div>

      <h2 className="text-xl font-semibold">{q.text}</h2>

      <div className="space-y-2">
        {q.answers.map((a) => (
          <button
            key={a.id}
            type="button"
            disabled={sending}
            aria-pressed={answers[step] === a.id}
            onClick={() => choose(a.id)}
            className="w-full rounded-lg border px-4 py-3 text-left hover:bg-muted aria-pressed:border-primary disabled:opacity-50"
          >
            {a.text}
          </button>
        ))}
      </div>

      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      {sending && <p className="text-sm text-muted-foreground">결과를 계산하는 중…</p>}

      <Button variant="ghost" disabled={sending} onClick={() => setStep(step - 1)}>
        {step === 0 ? "처음으로" : "이전으로"}
      </Button>
    </div>
  );
}

function TasteResultView({ result, onRestart }: { result: TasteResult; onRestart: () => void }) {
  const [copied, setCopied] = useState(false);
  const { type } = result;

  async function copyLink() {
    // 공유 주소에는 유형 id만 넣는다 (답이나 회원 정보는 넣지 않는다)
    await navigator.clipboard.writeText(`${window.location.origin}/taste/types/${type.id}`);
    setCopied(true);
  }

  return (
    <div className="space-y-10">
      <section className="space-y-3 text-center">
        <p className="text-sm text-muted-foreground">나의 향 취향은</p>
        <h1 className="text-3xl font-bold text-primary">{type.name}</h1>
        <p className="text-muted-foreground">{type.description}</p>
        <div className="flex flex-wrap items-center justify-center gap-2 pt-2">
          <Button variant="outline" onClick={copyLink}>
            링크 복사
          </Button>
          {result.saved ? (
            <span className="text-sm text-muted-foreground">내 결과로 저장했어요</span>
          ) : (
            <Link href="/login" className={buttonVariants()}>
              결과 저장하려면 로그인
            </Link>
          )}
          <Button variant="ghost" onClick={onRestart}>
            다시 하기
          </Button>
        </div>
        <p aria-live="polite" className="text-sm text-muted-foreground">
          {copied ? "링크를 복사했어요" : ""}
        </p>
      </section>

      <section className="space-y-4">
        <h2 className="text-xl font-semibold">이 유형의 대표 향수</h2>
        <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
          {type.representatives.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="taste" position={i + 1} />
          ))}
        </div>
      </section>

      <section className="space-y-4">
        <h2 className="text-xl font-semibold">나를 위한 추천 향수</h2>
        <p className="text-sm text-muted-foreground">유형이 아니라 내 답 전체와 가장 가까운 향수예요.</p>
        <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
          {result.recommendations.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="taste" position={type.representatives.length + i + 1} />
          ))}
        </div>
      </section>
    </div>
  );
}
