"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { PerfumeCard } from "@/components/perfume-card";
import { Button, buttonVariants } from "@/components/ui/button";
import type { PerfumeSummary } from "@/lib/api";
import { getMe, PROVIDER_LABELS, withdraw, type Me } from "@/lib/auth";
import { useMyPerfumes } from "@/lib/my-perfumes";
import { getMyTasteResult, type TasteResult } from "@/lib/taste";

// 내 정보, 나의 향(취향 유형), 찜한 향수, 맨 아래 회원 탈퇴. 로그인 안 했으면 로그인 화면으로 보낸다.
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
    if (
      !window.confirm(
        "정말 탈퇴할까요? 회원 정보가 바로 삭제되고 되돌릴 수 없습니다.",
      )
    )
      return;
    try {
      await withdraw();
      // 라우터 이동은 위쪽 메뉴의 로그인 상태를 그대로 두므로, 페이지를 새로 불러서 모두 지운다
      // eslint-disable-next-line @next/next/no-location-assign-relative-destination
      window.location.href = "/";
    } catch {
      setError("탈퇴하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }
  }

  if (error)
    return (
      <p role="alert" className="text-sm text-destructive">
        {error}
      </p>
    );
  if (!me) return <p className="text-sm text-muted-foreground">불러오는 중…</p>;

  return (
    <div className="space-y-12">
      <section className="max-w-md space-y-3">
        <h2 className="text-xl font-semibold">내 정보</h2>
        <dl className="grid grid-cols-[6rem_1fr] gap-y-3 text-sm">
          <dt className="text-muted-foreground">닉네임</dt>
          <dd className="font-medium">{me.nickname}</dd>
          <dt className="text-muted-foreground">로그인</dt>
          <dd>{PROVIDER_LABELS[me.provider]}</dd>
          <dt className="text-muted-foreground">가입일</dt>
          <dd>{new Date(me.createdAt).toLocaleDateString("ko-KR")}</dd>
        </dl>
      </section>

      <MyTaste />
      <LikedPerfumes />

      {/* 회원 탈퇴는 맨 아래에 작게 */}
      <section className="space-y-2 border-t pt-6 text-xs text-muted-foreground">
        <p>
          탈퇴하면 회원 정보와 찜한 향수·본 향수 기록·취향 테스트 결과가 바로
          삭제되고, {PROVIDER_LABELS[me.provider]} 계정과의 연결도 끊습니다.
        </p>
        <Button
          variant="link"
          size="sm"
          onClick={onWithdraw}
          className="h-auto p-0 text-xs text-muted-foreground hover:text-destructive"
        >
          회원 탈퇴
        </Button>
      </section>
    </div>
  );
}

function Grid({ perfumes }: { perfumes: PerfumeSummary[] }) {
  return (
    <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
      {perfumes.map((p) => (
        <PerfumeCard key={p.id} perfume={p} />
      ))}
    </div>
  );
}

// 하트를 누른 향수. 하트를 누르면 바로 바뀐다 (같은 목록을 쓰므로).
function LikedPerfumes() {
  const mine = useMyPerfumes();
  return (
    <section className="space-y-4">
      <h2 className="text-xl font-semibold">찜한 향수</h2>
      {mine.status === "error" ? (
        <p role="alert" className="text-sm text-destructive">
          불러오지 못했어요.
        </p>
      ) : mine.status !== "ready" ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : mine.data.liked.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          마음에 드는 향수에 하트를 눌러 찜해 보세요.
        </p>
      ) : (
        <Grid perfumes={mine.data.liked} />
      )}
    </section>
  );
}

// 나의 향: 저장된 내 취향 유형. 없으면 테스트하러 가기.
function MyTaste() {
  const [result, setResult] = useState<TasteResult | null | undefined>(
    undefined,
  ); // undefined: 불러오는 중
  const [error, setError] = useState(false);

  useEffect(() => {
    getMyTasteResult().then(setResult, () => setError(true));
  }, []);

  return (
    <section className="space-y-3">
      <h2 className="text-xl font-semibold">나의 향</h2>
      <div className="rounded-lg bg-muted/50 px-4 py-3 text-sm">
        {error ? (
          <span role="alert" className="text-destructive">
            취향 테스트 결과를 불러오지 못했습니다.
          </span>
        ) : result === undefined ? (
          <span className="text-muted-foreground">불러오는 중…</span>
        ) : result === null ? (
          <span className="flex flex-wrap items-center gap-3">
            <span className="text-muted-foreground">
              아직 내 취향 유형이 없어요.
            </span>
            <Link href="/taste" className={buttonVariants({ size: "sm" })}>
              취향 테스트 하러 가기
            </Link>
          </span>
        ) : (
          <span className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
            <span>
              내 취향 유형:{" "}
              <strong className="text-primary">{result.type.name}</strong>
            </span>
            <span className="text-muted-foreground">
              {result.type.description}
            </span>
            {result.createdAt && (
              <span className="text-xs text-muted-foreground">
                ({new Date(result.createdAt).toLocaleDateString("ko-KR")}{" "}
                테스트)
              </span>
            )}
            <Link href={`/taste/types/${result.type.id}`} className="underline">
              유형 페이지
            </Link>
            <Link
              href="/taste"
              className="text-muted-foreground underline hover:text-foreground"
            >
              다시 테스트
            </Link>
          </span>
        )}
      </div>
    </section>
  );
}
