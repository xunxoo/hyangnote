"use client";

import { type ReactNode, useEffect, useState } from "react";
import { NotInterestedButton } from "@/components/my-perfume-buttons";
import { PerfumeCard, perfumeRow, perfumeRowSizes } from "@/components/perfume-card";
import { RecommendationFeedback } from "@/components/recommendation-feedback";
import { ScrollRow } from "@/components/scroll-row";
import { getRecommendations, useMyPerfumes, type Recommendations } from "@/lib/my-perfumes";

// 나를 위한 추천. 로그인 안 했으면 아무것도 그리지 않는다. 하트나 ×를 누르면 다시 받는다.
// 메인의 가로 줄. 메인(서버)이 로그인했고 취향 테스트 결과가 있는 사람에게만 그린다.
// initial: 서버가 화면과 함께 받은 추천. 처음부터 그려서 아래 내용이 밀리지 않고, 바뀐 것이 없으면 다시 받지 않는다.
export function MyRecommendations({
  limit,
  initial = null,
}: {
  limit: number;
  initial?: Recommendations | null;
}) {
  const mine = useMyPerfumes();
  const version = mine.status === "ready" ? mine.version : -1;
  const [result, setResult] = useState<Recommendations | null | undefined>(initial ?? undefined);
  const [error, setError] = useState(false);
  const [hidden, setHidden] = useState<ReadonlySet<number>>(new Set()); // × 눌러서 바로 뺀 향수

  useEffect(() => {
    if (version < 0) return; // 로그인 여부를 아직 모르거나 로그인 안 함
    // 페이지를 연 뒤 바뀐 것이 없으면 서버가 준 추천과 같다. 있으면 뒤로 가기로 온 화면이 예전 추천일 수 있어 다시 받는다
    if (initial && version === 0) return;
    getRecommendations(limit).then(
      (r) => {
        setResult(r);
        setError(false);
      },
      () => setError(true),
    );
  }, [initial, limit, version]);

  if (mine.status === "anonymous" || result === null) return null;

  const cards = result?.perfumes.map((p, i) => (
    // 저장에 실패하면 안내창을 띄워야 해서, 뺀 카드도 지우지 않고 감추기만 한다
    <PerfumeCard
      key={p.id}
      perfume={p}
      from="recommend"
      position={i + 1}
      sizes={perfumeRowSizes}
      className={hidden.has(p.id) ? "hidden" : undefined}
    >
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
  ));

  // 바로 아래 메인 향수 줄과 같은 바탕이라 아래 여백 없이 이어 붙인다.
  // 설명은 결과(basis)를 기다리지 않도록 고정 문구: 메인에서는 늘 취향 테스트 결과가 있다.
  return (
    <ShelfFrame>
      {error || mine.status === "error" ? (
        <p role="alert" className="pr-[18px] text-center text-destructive sm:pr-11">추천을 불러오지 못했어요. 잠시 후 새로고침해 주세요.</p>
      ) : (
        <>
          <ScrollRow className={perfumeRow}>{cards}</ScrollRow>
          {result && result.perfumes.length > 0 && (
            <RecommendationFeedback className="mt-6 pr-[18px] sm:pr-11" shown={{ feature: "HOME", perfumeIds: result.perfumes.map((p) => p.id) }} />
          )}
        </>
      )}
    </ShelfFrame>
  );
}

function ShelfFrame({ children }: { children: ReactNode }) {
  return (
    <section aria-labelledby="recommend-title" className="overflow-hidden bg-muted pt-[56px] pl-[18px] sm:pt-[84px] sm:pl-11">
      <div className="pr-[18px] text-center sm:pr-11">
        <h2 id="recommend-title" className="text-[28px] sm:text-[38px]">나를 위한 추천</h2>
        <p className="mx-auto mt-3 mb-7 max-w-[32em] font-light text-muted-foreground sm:mb-11">
          취향 테스트 결과로 골랐어요. 하트를 누를수록 더 잘 맞춰 드려요.
        </p>
      </div>
      {children}
    </section>
  );
}

