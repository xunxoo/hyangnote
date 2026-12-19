"use client";

import { useEffect, useState } from "react";
import { NotInterestedButton } from "@/components/my-perfume-buttons";
import { PerfumeCard } from "@/components/perfume-card";
import { getRecommendations, useMyPerfumes, type Recommendations } from "@/lib/my-perfumes";

const BASIS_TEXT: Record<Recommendations["basis"], string> = {
  POPULAR: "아직 취향 정보가 없어 인기 향수를 보여드려요. 취향 테스트를 하거나 마음에 드는 향수에 하트를 눌러 보세요.",
  TASTE_TEST: "취향 테스트 결과로 골랐어요. 하트를 누르거나 관심 없는 향수에 ×를 누를수록 더 정확해져요.",
  PERSONAL: "좋아요한 향수와 취향 테스트로 골랐어요. 관심 없는 향수는 ×를 눌러 주세요.",
};

// 나를 위한 추천. 로그인 안 했으면 아무것도 그리지 않는다 (메인 화면용). 하트나 ×를 누르면 다시 받는다.
export function MyRecommendations({ limit, title = "나를 위한 추천" }: { limit: number; title?: string }) {
  const mine = useMyPerfumes();
  const version = mine.status === "ready" ? mine.version : -1;
  const [result, setResult] = useState<Recommendations | null | undefined>(undefined);
  const [error, setError] = useState(false);
  const [hidden, setHidden] = useState<ReadonlySet<number>>(new Set()); // × 눌러서 바로 뺀 향수

  useEffect(() => {
    if (version < 0) return; // 로그인 여부를 아직 모르거나 로그인 안 함
    getRecommendations(limit).then(
      (r) => {
        setResult(r);
        setError(false);
      },
      () => setError(true),
    );
  }, [limit, version]);

  if (mine.status === "anonymous" || result === null) return null;

  return (
    <section className="space-y-4">
      <h2 className="text-xl font-semibold">{title}</h2>
      {error || mine.status === "error" ? (
        <p role="alert" className="text-sm text-destructive">추천을 불러오지 못했어요.</p>
      ) : !result ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : (
        <>
          <p className="text-sm text-muted-foreground">{BASIS_TEXT[result.basis]}</p>
          <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
            {result.perfumes.map((p, i) =>
              hidden.has(p.id) ? null : (
                <PerfumeCard key={p.id} perfume={p} from="recommend" position={i + 1}>
                  <NotInterestedButton
                    perfumeId={p.id}
                    onHide={() => setHidden((h) => new Set(h).add(p.id))}
                    onRestore={() =>
                      setHidden((h) => {
                        const next = new Set(h);
                        next.delete(p.id);
                        return next;
                      })
                    }
                  />
                </PerfumeCard>
              ),
            )}
          </div>
        </>
      )}
    </section>
  );
}
