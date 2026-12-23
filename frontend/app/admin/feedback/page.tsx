"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { buttonVariants } from "@/components/ui/button";
import { errorText, getFeedback, type BadFeedback, type FeedbackOverview, type Score } from "@/lib/admin";
import { CONSULT_TARGETS } from "@/lib/consult";
import { seasonLabel, sortSeasons } from "@/lib/labels";
import { feelWord } from "@/lib/scent-summary";

const FEATURES: Record<BadFeedback["feature"], string> = { TASTE: "취향 테스트", CONSULT: "향 상담", HOME: "나를 위한 추천" };
const FEW = 20; // 답이 이보다 적으면 참고만

// 관리자: 추천이 마음에 들었는지. 기능마다 만족도와 최근 "별로예요"
export default function AdminFeedbackPage() {
  const [data, setData] = useState<FeedbackOverview | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getFeedback().then(setData, (e) => setError(errorText(e)));
  }, []);

  return (
    <div className="mx-auto max-w-3xl space-y-[60px] sm:space-y-[84px]">
      <section className="text-center">
        <h1 className="text-[28px] sm:text-[38px]">추천 만족도</h1>
        <Link href="/admin" className={`${buttonVariants({ variant: "link" })} mt-2`}>
          관리자 화면으로
        </Link>
      </section>
      {error ? (
        <p role="alert" className="text-sm text-destructive">{error}</p>
      ) : !data ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : (
        <>
          <table className="w-full table-fixed border-y border-border text-left align-top">
            <caption className="sr-only">기능마다 답한 수와 만족도</caption>
            <thead className="text-sm text-muted-foreground">
              <tr className="border-b border-border">
                <th scope="col" className="py-3 pr-3 font-normal">기능</th>
                <th scope="col" className="py-3 pr-3 font-normal">최근 30일</th>
                <th scope="col" className="py-3 font-normal">전체</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {data.scores.map((s) => (
                <tr key={s.feature}>
                  <th scope="row" className="py-5 pr-3 align-top font-normal">{FEATURES[s.feature]}</th>
                  <ScoreCell score={s.recent} />
                  <ScoreCell score={s.total} />
                </tr>
              ))}
            </tbody>
          </table>

          <section aria-labelledby="bad-title">
            <h2 id="bad-title" className="text-[22px]">최근 별로예요</h2>
            {data.recentBad.length === 0 ? (
              <p className="mt-4 text-muted-foreground">아직 없어요.</p>
            ) : (
              <ul className="mt-6 divide-y divide-border border-y border-border">
                {data.recentBad.map((b) => (
                  <li key={b.id} className="py-5">
                    <p className="text-sm text-muted-foreground tabular-nums">
                      {FEATURES[b.feature]}, {b.date.replaceAll("-", ". ")}
                    </p>
                    <p className="mt-1">{conditionText(b)}</p>
                    <p className="mt-1 flex flex-wrap gap-x-4">
                      {b.perfumes.length === 0 && <span className="text-muted-foreground">지금은 없는 향수예요</span>}
                      {b.perfumes.map((p) => (
                        <Link key={p.id} href={`/perfumes/${p.id}`} className="flex min-h-11 items-center font-heading underline decoration-1 underline-offset-[6px] hover:decoration-2">
                          {p.brandKo ?? p.brand} {p.nameKo ?? p.name}
                        </Link>
                      ))}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  );
}

function ScoreCell({ score }: { score: Score }) {
  return (
    <td className="py-5 pr-3 align-top tabular-nums">
      <p className="font-heading text-[22px] leading-[1.35]">{score.satisfaction === null ? "-" : `${score.satisfaction}%`}</p>
      <p className="mt-1 text-sm text-muted-foreground">답 {score.count.toLocaleString()}개</p>
      {score.count < FEW && <p className="text-sm text-muted-foreground">아직 적어서 참고만</p>}
    </td>
  );
}

/** 유형 이름이나 상담 조건 한 줄 */
function conditionText({ typeName, conditions: c, target }: BadFeedback) {
  if (!c) return typeName ?? "유형 없음";
  return [
    ...c.want.map(feelWord),
    ...sortSeasons(c.seasons).map(seasonLabel),
    ...c.avoid.map((a) => `${feelWord(a)} 향 빼기`),
    CONSULT_TARGETS.find((t) => t.code === target)?.label,
  ]
    .filter(Boolean)
    .join(", ");
}
