"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { getMe, logout, type Me } from "@/lib/auth";

// 위쪽 메뉴의 로그인 영역. 로그인 안 했으면 "로그인", 했으면 닉네임(내 정보로 이동)과 로그아웃.
export function UserMenu() {
  const [me, setMe] = useState<Me | null | undefined>(undefined); // undefined: 아직 확인 중

  useEffect(() => {
    getMe().then(setMe, () => setMe(null));
  }, []);

  if (me === undefined) return <span className="w-16" aria-hidden />;

  if (me === null) {
    return (
      <Link href="/login" className="text-sm text-muted-foreground hover:text-foreground">
        로그인
      </Link>
    );
  }

  return (
    <div className="flex items-center gap-3 text-sm">
      <Link href="/me" className="font-medium hover:underline">
        {me.nickname}
      </Link>
      <button
        type="button"
        className="text-muted-foreground hover:text-foreground"
        onClick={async () => {
          await logout();
          // 라우터 이동은 위쪽 메뉴의 로그인 상태를 그대로 두므로, 페이지를 새로 불러서 모두 지운다
          // eslint-disable-next-line @next/next/no-location-assign-relative-destination
          window.location.href = "/";
        }}
      >
        로그아웃
      </button>
    </div>
  );
}
