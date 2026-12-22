"use client";

import { EmptyState } from "@/components/empty-state";
import { Button } from "@/components/ui/button";

// 서버(백엔드)가 응답하지 않거나 화면을 그리다 오류가 나면 보인다. retry: 이 화면의 데이터를 다시 받아 그린다.
export default function Error({ retry }: { error: unknown; retry: () => void }) {
  return (
    <EmptyState
      heading="h1"
      title="잠시 문제가 생겼어요"
      description="향수 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요."
      action={
        <Button size="lg" onClick={() => retry()}>
          다시 시도
        </Button>
      }
    />
  );
}
