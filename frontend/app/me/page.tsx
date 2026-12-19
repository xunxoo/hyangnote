"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { getMe, PROVIDER_LABELS, withdraw, type Me } from "@/lib/auth";

// 내 정보와 회원 탈퇴. 로그인 안 했으면 로그인 화면으로 보낸다.
export default function MePage() {
  const router = useRouter();
  const [me, setMe] = useState<Me | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getMe().then(
      (m) => (m ? setMe(m) : router.replace("/login")),
      () => setError("내 정보를 불러오지 못했습니다."),
    );
  }, [router]);

  async function onWithdraw() {
    if (!window.confirm("정말 탈퇴할까요? 회원 정보가 바로 삭제되고 되돌릴 수 없습니다.")) return;
    try {
      await withdraw();
      // 라우터 이동은 위쪽 메뉴의 로그인 상태를 그대로 두므로, 페이지를 새로 불러서 모두 지운다
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.href = "/";
    } catch {
      setError("탈퇴하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }
  }

  if (error) return <p role="alert" className="text-sm text-destructive">{error}</p>;
  if (!me) return <p className="text-sm text-muted-foreground">불러오는 중…</p>;

  return (
    <div className="mx-auto max-w-md space-y-8">
      <h1 className="text-2xl font-bold">내 정보</h1>
      <dl className="grid grid-cols-[6rem_1fr] gap-y-3 text-sm">
        <dt className="text-muted-foreground">닉네임</dt>
        <dd className="font-medium">{me.nickname}</dd>
        <dt className="text-muted-foreground">로그인</dt>
        <dd>{PROVIDER_LABELS[me.provider]}</dd>
        <dt className="text-muted-foreground">가입일</dt>
        <dd>{new Date(me.createdAt).toLocaleDateString("ko-KR")}</dd>
      </dl>
      <section className="space-y-2 border-t pt-6">
        <h2 className="text-sm font-semibold">회원 탈퇴</h2>
        <p className="text-xs text-muted-foreground">
          탈퇴하면 회원 정보가 바로 삭제되고, {PROVIDER_LABELS[me.provider]} 계정과의 연결도 끊습니다.
        </p>
        <Button variant="destructive" onClick={onWithdraw}>
          회원 탈퇴
        </Button>
      </section>
    </div>
  );
}
