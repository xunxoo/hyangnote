"use client";

import { useEffect, useRef } from "react";
import { recordView } from "@/lib/my-perfumes";

// 향수 상세 화면을 열면 본 향수로 기록한다. 주소의 ?from=&pos=는 기록한 뒤 지워서,
// 이 주소를 공유하거나 새로 고쳐도 같은 출처로 다시 세지 않게 한다.
export function ViewRecorder({ perfumeId }: { perfumeId: number }) {
  const done = useRef(false); // 개발 모드에서 effect가 두 번 돌아도 한 번만

  useEffect(() => {
    if (done.current) return;
    done.current = true;
    const params = new URLSearchParams(window.location.search);
    recordView(perfumeId, params.get("from"), params.get("pos"));
    if (params.has("from") || params.has("pos")) {
      window.history.replaceState(window.history.state, "", window.location.pathname);
    }
  }, [perfumeId]);

  return null;
}
