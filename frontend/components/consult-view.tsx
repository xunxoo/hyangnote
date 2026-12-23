"use client";

import { X } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { ConsultForm } from "@/components/consult-form";
import { PerfumeCard } from "@/components/perfume-card";
import { RecommendationFeedback } from "@/components/recommendation-feedback";
import { Button, buttonVariants } from "@/components/ui/button";
import {
  addSeen,
  addWant,
  allowAgain,
  CONSULT_TARGETS,
  loadState,
  removeSeason,
  removeWant,
  requestConsult,
  saveState,
  VAGUE_FEELS,
  type ConsultRequest,
  type ConsultResult,
  type Conditions,
  type Target,
} from "@/lib/consult";
import { seasonLabel, sortSeasons } from "@/lib/labels";
import { browserPreferredGender } from "@/lib/preferred-gender";
import { perfumeImage } from "@/lib/perfume-image";
import { feelWord, ingredientSentence } from "@/lib/scent-summary";
import { cn } from "@/lib/utils";

const title = "text-balance break-keep text-[28px] leading-[1.35] sm:text-[38px]";
const chip = "inline-flex min-h-11 items-center gap-1 border border-foreground py-1 pr-1 pl-3 text-[15px]";
// PC는 세 칸 카드: 카드마다 사진, 이름, 브랜드, 이유, 재료를 같은 줄(subgrid)에 두어 재료 사진이 없는 카드도 옆 카드와 줄이 맞는다.
// 폰은 한 줄에 하나 (사진 왼쪽, 글 오른쪽). 재료는 추천 이유 아래로 보낸다.
const card =
  "flex flex-col [&>[data-notes]]:order-last sm:grid sm:row-span-5 sm:grid-rows-subgrid sm:gap-y-0 sm:content-start max-sm:grid max-sm:grid-cols-[132px_1fr] max-sm:content-start max-sm:gap-x-4 max-sm:text-left max-sm:[&>*]:col-start-2 max-sm:[&>div:first-child]:col-start-1 max-sm:[&>div:first-child]:row-span-5 max-sm:[&>div:first-child]:row-start-1 max-sm:[&>h3]:mt-0 max-sm:[&>ul]:justify-start";
const cards = "mx-auto grid max-w-5xl gap-y-8 sm:grid-cols-3 sm:gap-x-[22px] sm:gap-y-10";

/** 향 상담 화면: 처음 화면 → 결과. 결과는 탭 안(sessionStorage)에 두어 상세에 갔다 와도 남는다. */
export function ConsultView() {
  const [ready, setReady] = useState(false);
  const [message, setMessage] = useState(""); // 위 입력창 (실패해도 그대로 둔다)
  const [result, setResult] = useState<ConsultResult | null>(null);
  const [seen, setSeen] = useState<number[]>([]);
  const [loading, setLoading] = useState(false);
  const [slow, setSlow] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const busy = useRef(false);

  async function run(body: ConsultRequest, keepSeen = false) {
    if (busy.current) return; // 두 번 누르기 막기
    busy.current = true;
    setLoading(true);
    setSlow(false);
    setError(null);
    const timer = setTimeout(() => setSlow(true), 3000);
    const outcome = await requestConsult(body);
    clearTimeout(timer);
    if (outcome.ok) {
      setResult(outcome.result);
      setSeen((s) => addSeen(keepSeen ? s : [], outcome.result));
    } else {
      setError(outcome.text);
    }
    setLoading(false);
    busy.current = false;
  }

  // 처음 열 때: 지난 결과가 있으면 되살린다 (상세 화면에 갔다 와도 남게)
  useEffect(() => {
    const saved = loadState();
    /* eslint-disable react-hooks/set-state-in-effect -- sessionStorage는 브라우저에서만 읽을 수 있다 */
    if (saved) {
      setMessage(saved.message);
      setResult(saved.result);
      setSeen(saved.seen);
    }
    setReady(true);
    /* eslint-enable react-hooks/set-state-in-effect */
  }, []);

  useEffect(() => {
    if (ready) saveState({ message, result, seen });
  }, [ready, message, result, seen]);

  const recondition = (conditions: Conditions) => run({ conditions, target: result?.target });
  // 로그인했으면 서버가 회원이 저장한 값을 쓴다
  const ask = (m: string) => run({ message: m, preferredGender: browserPreferredGender() });
  const status = loading ? (slow ? "조금만 기다려 주세요." : "향을 고르고 있어요…") : (error ?? "");
  const started = loading || result || error;

  return (
    <div className="pt-6 pb-[60px] sm:pt-10 sm:pb-[104px]">
      {/* 결과가 바뀌면 화면 읽기 프로그램에 알린다 */}
      <p aria-live="polite" className="sr-only">
        {loading ? status : error ? error : result ? `${result.text} ${result.perfumes.length ? `향수 ${result.perfumes.length}개` : ""}` : ""}
      </p>

      {!ready ? (
        <div className="min-h-[60vh]" />
      ) : !started ? (
        <section className="mx-auto flex min-h-[52vh] max-w-xl flex-col justify-center text-center">
          <h1 className={title}>어떤 향을 찾으세요?</h1>
          <p className="mt-3 mb-10 font-light text-balance break-keep text-muted-foreground">떠오르는 대로 말해 주세요. 선물할 사람 이야기도 좋아요.</p>
          <ConsultForm value={message} onChange={setMessage} onSubmit={ask} examples />
          <p className="mt-10 text-sm text-balance break-keep text-muted-foreground">
            이름이나 연락처는 쓰지 마세요. 아직 잘 모르겠다면{" "}
            <Link href="/taste" className="text-foreground underline underline-offset-4">
              취향 테스트
            </Link>
            부터 해 보세요.
          </p>
        </section>
      ) : (
        <>
          <h1 className="sr-only">향 상담</h1>
          {/* 방금 쓴 문장이 남아 있고, 고쳐서 찾으면 처음부터 새로 찾는다 */}
          <ConsultForm value={message} onChange={setMessage} onSubmit={ask} busy={loading} />

          {loading ? (
            <section aria-busy className="mt-12 text-center">
              <p className="font-heading text-[22px] text-muted-foreground">{status}</p>
              <div className={cn(cards, "mt-10")}>
                {[0, 1, 2].map((i) => (
                  <div key={i} className="grid grid-cols-[132px_1fr] gap-4 sm:block">
                    <div className="aspect-[5/6] bg-muted" />
                    <div className="space-y-3 pt-1 sm:mx-auto sm:mt-4 sm:w-2/3">
                      <div className="h-5 bg-muted" />
                      <div className="h-4 w-1/2 bg-muted sm:mx-auto" />
                    </div>
                  </div>
                ))}
              </div>
            </section>
          ) : (
            <>
              {error && <p className="mt-12 text-center text-destructive">{error}</p>}
              {result && <Result result={result} onConditions={recondition} onTarget={(target) => run({ conditions: result.conditions, target })} onMore={() => run({ conditions: result.conditions, target: result.target, excludeIds: seen }, true)} />}
            </>
          )}
        </>
      )}
    </div>
  );
}

function Result({
  result,
  onConditions,
  onTarget,
  onMore,
}: {
  result: ConsultResult;
  onConditions: (c: Conditions) => void;
  onTarget: (t: Target) => void;
  onMore: () => void;
}) {
  const c = result.conditions;
  const recommend = result.type === "RECOMMEND"; // 본 향수를 다 빼서 0개여도 조건과 버튼은 남긴다
  return (
    <section className="mt-12 text-center sm:mt-16">
      {result.notices.length > 0 && (
        <ul className="mb-4 space-y-1 text-sm text-muted-foreground">
          {result.notices.map((n) => (
            <li key={n}>{n}</li>
          ))}
        </ul>
      )}
      <h2 className={cn(title, "mx-auto max-w-2xl font-heading")}>{result.text}</h2>

      {recommend && (
        <ul aria-label="지금 조건" className="mt-6 flex flex-wrap justify-center gap-2">
          {c.want.map((w) => (
            <li key={w} className={cn(chip, c.want.length === 1 && "pr-3")}>
              {feelWord(w)}
              {c.want.length > 1 && (
                <button type="button" onClick={() => onConditions(removeWant(c, w))} aria-label={`${feelWord(w)} 빼기`} className="flex size-9 items-center justify-center">
                  <X aria-hidden className="size-4" strokeWidth={1.3} />
                </button>
              )}
            </li>
          ))}
          {sortSeasons(c.seasons).map((s) => (
            <li key={s} className={chip}>
              {seasonLabel(s)}
              <button type="button" onClick={() => onConditions(removeSeason(c, s))} aria-label={`${seasonLabel(s)} 빼기`} className="flex size-9 items-center justify-center">
                <X aria-hidden className="size-4" strokeWidth={1.3} />
              </button>
            </li>
          ))}
          {c.avoid.map((a) => (
            <li key={a}>
              <button type="button" onClick={() => onConditions(allowAgain(c, a))} aria-label={`${feelWord(a)} 뺀 것 되돌리기`} className={cn(chip, "px-3 text-muted-foreground line-through decoration-1 hover:text-foreground")}>
                {feelWord(a)}
              </button>
            </li>
          ))}
        </ul>
      )}

      {/* 이번 결과에만 쓰고 저장하지 않는다 */}
      {recommend && (
        <div role="group" aria-label="성별" className="mt-2 flex justify-center gap-5 text-sm">
          {CONSULT_TARGETS.map((t) => (
            <button
              key={t.code}
              type="button"
              aria-pressed={result.target === t.code}
              onClick={() => result.target !== t.code && onTarget(t.code)}
              className="min-h-11 min-w-11 text-muted-foreground underline-offset-[6px] hover:text-foreground aria-pressed:text-foreground aria-pressed:underline"
            >
              {t.label}
            </button>
          ))}
        </div>
      )}

      {result.perfumes.length > 0 && (
        <div className={cn(cards, "mt-10 sm:mt-14")}>
          {result.perfumes.map(({ perfume, reason }) => (
            <PerfumeCard
              key={perfume.id}
              // 상담 카드는 아래 추천 이유가 향 느낌을 말하므로 브랜드 아래 느낌 줄(feel)은 뺀다
              perfume={{ ...perfume, feel: undefined }}
              preferFeels={c.want}
              sizes="(min-width: 1024px) 320px, (min-width: 640px) 33vw, 132px"
              className={card}
            >
              {/* 재료 문장은 아래 재료 사진과 같은 재료로 (찾는 향과 맞는 재료, 그다음 사진 있는 재료 순) */}
              <p className="mt-2 text-[15px] text-muted-foreground">
                {reason} {ingredientSentence(perfumeImage(perfume.familyCode, perfume.notes, c.want).notes.map((n) => n.name))}
              </p>
            </PerfumeCard>
          ))}
        </div>
      )}

      {recommend && (
        <div className="mt-12 flex justify-center sm:mt-14">
          <Button onClick={onMore}>다른 향수 보기</Button>
        </div>
      )}
      {result.perfumes.length > 0 && (
        <RecommendationFeedback
          className="mt-8"
          shown={{ feature: "CONSULT", conditions: c, target: result.target, perfumeIds: result.perfumes.map((p) => p.perfume.id) }}
        />
      )}

      {result.type === "VAGUE" && (
        <ul aria-label="향 느낌 고르기" className="mt-8 flex flex-wrap justify-center gap-2 sm:gap-3">
          {VAGUE_FEELS.map((f) => (
            <li key={f.label}>
              <Button onClick={() => onConditions(addWant(c, f.want))} className="px-6">
                {f.label}
              </Button>
            </li>
          ))}
        </ul>
      )}

      {result.type === "PERFUME_NAME" && (
        <Link href="/perfumes" className={cn(buttonVariants(), "mt-8")}>
          향수 찾기에서 검색하기
        </Link>
      )}
    </section>
  );
}
