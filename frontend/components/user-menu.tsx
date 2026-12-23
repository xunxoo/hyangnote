"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { getMe, type Me } from "@/lib/auth";
import { refreshMyPerfumes } from "@/lib/my-perfumes";
import { movePreferredGender } from "@/lib/preferred-gender";
import { savePendingResult } from "@/lib/taste";
import { cn } from "@/lib/utils";

const icon = "size-[23px] fill-none stroke-current stroke-[1.3]";
const iconLink = "flex size-11 items-center justify-center";

// 위쪽 오른쪽의 찜(하트)과 로그인(사람). 로그인했으면 둘 다 내 향노트로, 안 했으면 로그인 화면으로 간다.
// 로그아웃은 내 향노트 화면에 있다.
export function HeaderIcons({ className }: { className?: string }) {
  const [me, setMe] = useState<Me | null | undefined>(undefined); // undefined: 아직 확인 중

  useEffect(() => {
    getMe().then(
      (m) => {
        setMe(m);
        // 로그인 안 하고 취향 테스트를 한 뒤 로그인했으면 그 결과를 저장한다
        if (m) savePendingResult();
        // 로그인 전에 고른 "찾는 향수"를 회원 정보로 옮기고, 이미 받은 추천이 있으면 다시 받는다
        if (m) movePreferredGender().then((moved) => (moved ? refreshMyPerfumes() : undefined)).catch(() => {});
      },
      () => setMe(null),
    );
  }, []);

  const loggedIn = !!me;
  return (
    <div className={cn("flex", className)}>
      <Link href={loggedIn ? "/me#liked" : "/login"} aria-label="찜한 향수" className={iconLink}>
        <svg viewBox="0 0 24 24" aria-hidden className={icon}>
          <path d="M12 20.3S4 15.4 4 9.5A4.3 4.3 0 0 1 12 7.3 4.3 4.3 0 0 1 20 9.5c0 5.9-8 10.8-8 10.8z" />
        </svg>
      </Link>
      <Link href={loggedIn ? "/me" : "/login"} aria-label={loggedIn ? "내 향노트" : "로그인"} className={iconLink}>
        <svg viewBox="0 0 24 24" aria-hidden className={icon}>
          <circle cx="12" cy="8" r="4" />
          <path d="M4.5 20.5c.6-4 3.6-6 7.5-6s6.9 2 7.5 6" />
        </svg>
      </Link>
    </div>
  );
}
