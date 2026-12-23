"use client";

import { type ReactNode, useEffect, useRef, useState } from "react";
import { NotInterestedButton } from "@/components/my-perfume-buttons";
import { PerfumeCard, perfumeGrid, perfumeRow, perfumeRowSizes } from "@/components/perfume-card";
import { RecommendationFeedback } from "@/components/recommendation-feedback";
import { ScrollRow } from "@/components/scroll-row";
import { getRecommendations, useMyPerfumes, type Recommendations } from "@/lib/my-perfumes";

const BASIS_TEXT: Record<Recommendations["basis"], string> = {
  NONE: "아직 취향 정보가 없어 여러 향수를 보여드려요. 취향 테스트를 하거나 마음에 드는 향수에 하트를 눌러 보세요.",
  TASTE_TEST: "취향 테스트 결과로 골랐어요. 하트를 누르거나 관심 없는 향수에 ×를 누를수록 더 정확해져요.",
  PERSONAL: "좋아요한 향수와 취향 테스트로 골랐어요. 관심 없는 향수는 ×를 눌러 주세요.",
};

// 나를 위한 추천. 로그인 안 했으면 아무것도 그리지 않는다. 하트나 ×를 누르면 다시 받는다.
// shelf: 메인용 가로 줄. 메인(서버)이 로그인했고 취향 테스트 결과가 있는 사람에게만 그린다.
// initial: 서버가 화면과 함께 받은 추천. 처음부터 그려서 아래 내용이 밀리지 않고, 첫 요청은 건너뛴다.
export function MyRecommendations({
  limit,
  shelf = false,
  initial = null,
}: {
  limit: number;
  shelf?: boolean;
  initial?: Recommendations | null;
}) {
  const mine = useMyPerfumes();
  const version = mine.status === "ready" ? mine.version : -1;
  const [result, setResult] = useState<Recommendations | null | undefined>(initial ?? undefined);
  const skipFirst = useRef(initial !== null); // 서버가 준 추천이 있으면 첫 요청은 같은 결과라 건너뛴다
  const [error, setError] = useState(false);
  const [hidden, setHidden] = useState<ReadonlySet<number>>(new Set()); // × 눌러서 바로 뺀 향수

  useEffect(() => {
    if (version < 0) return; // 로그인 여부를 아직 모르거나 로그인 안 함
    if (skipFirst.current) {
      skipFirst.current = false;
      return;
    }
    getRecommendations(limit).then(
      (r) => {
        setResult(r);
        setError(false);
      },
      () => setError(true),
    );
  }, [limit, version]);

  if (mine.status === "anonymous" || result === null) return null;

  const cards = result?.perfumes.map((p, i) =>
    hidden.has(p.id) ? null : (
      <PerfumeCard key={p.id} perfume={p} from="recommend" position={i + 1} sizes={shelf ? perfumeRowSizes : undefined}>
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
  );

  if (shelf) {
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

  return (
    <section aria-labelledby="recommend-title" className="space-y-10">
      <div className="text-center">
        <h2 id="recommend-title" className="text-[28px] sm:text-[38px]">나를 위한 추천</h2>
        {result && <p className="mx-auto mt-3 max-w-[32em] font-light text-muted-foreground">{BASIS_TEXT[result.basis]}</p>}
      </div>
      {error || mine.status === "error" ? (
        <p role="alert" className="text-sm text-destructive">추천을 불러오지 못했어요. 잠시 후 새로고침해 주세요.</p>
      ) : !result ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : (
        <div className={perfumeGrid}>{cards}</div>
      )}
    </section>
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

