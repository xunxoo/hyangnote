"use client";

import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { EmptyState } from "@/components/empty-state";
import { PerfumeCard, perfumeGrid } from "@/components/perfume-card";
import { Button, buttonVariants } from "@/components/ui/button";
import { getMe, logout, PROVIDER_LABELS, withdraw, type Me } from "@/lib/auth";
import { refreshMyPerfumes, useMyPerfumes } from "@/lib/my-perfumes";
import { PREFERRED_GENDERS, savePreferredGender, type PreferredGender } from "@/lib/preferred-gender";
import { getMyTasteResult, type TasteResult } from "@/lib/taste";
import { typeImage } from "@/lib/type-look";

// 내 정보와 로그아웃(관리자면 관리자 화면 링크도), 추천받을 향수, 나의 향(취향 유형), 찜한 향수, 가지고 있는 향수, 맨 아래 회원 탈퇴. 로그인 안 했으면 로그인 화면으로 보낸다.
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

  async function onLogout() {
    await logout();
    // 라우터 이동은 위쪽 아이콘의 로그인 상태를 그대로 두므로, 페이지를 새로 불러서 모두 지운다
    // eslint-disable-next-line @next/next/no-location-assign-relative-destination
    window.location.href = "/";
  }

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
    <div className="space-y-[60px] sm:space-y-[104px]">
      <section className="text-center">
        <h1 className="text-[28px] sm:text-[38px]">{me.nickname}님의 향노트</h1>
        <p className="mt-3 text-muted-foreground">
          {PROVIDER_LABELS[me.provider]}로 로그인했어요. {new Date(me.createdAt).toLocaleDateString("ko-KR")} 가입
        </p>
        <div className="mt-1 flex justify-center gap-6">
          {me.role === "ADMIN" && (
            <Link href="/admin" className={buttonVariants({ variant: "link" })}>
              관리자 화면
            </Link>
          )}
          <Button variant="link" onClick={onLogout}>
            로그아웃
          </Button>
        </div>
        <PreferredGenderPicker initial={me.preferredGender} />
      </section>

      <MyTaste />
      <PerfumeList
        id="liked"
        title="찜한 향수"
        empty={{ title: "아직 찜한 향수가 없어요", description: "향수 카드의 하트를 누르면 여기에 모이고, 추천도 더 정확해져요." }}
      />
      <PerfumeList
        id="owned"
        title="가지고 있는 향수"
        empty={{ title: "아직 가지고 있는 향수가 없어요", description: "향수 화면에서 \"가지고 있어요\"를 누르면 여기에 모이고, 추천도 더 정확해져요." }}
      />

      {/* 회원 탈퇴는 맨 아래에 작게 */}
      <section className="space-y-1 border-t border-border pt-6 text-sm text-muted-foreground">
        <p>
          탈퇴하면 회원 정보와 찜한 향수·가지고 있는 향수·본 향수 기록·취향
          테스트 결과가 바로 삭제되고, {PROVIDER_LABELS[me.provider]} 계정과의 연결도 끊습니다.
          끊지 못한 경우 {PROVIDER_LABELS[me.provider]} 계정 설정에서 직접 끊을 수 있습니다.
        </p>
        <Button
          variant="link"
          onClick={onWithdraw}
          className="font-sans text-sm text-muted-foreground hover:text-destructive"
        >
          회원 탈퇴
        </Button>
      </section>
    </div>
  );
}

const FIRST_COUNT = 8; // 먼저 보여주는 향수 수 (두 줄)

// 찜한 향수와 가지고 있는 향수. 버튼을 누르면 바로 바뀐다 (같은 목록을 쓰므로).
function PerfumeList({ id, title, empty }: { id: "liked" | "owned"; title: string; empty: { title: string; description: string } }) {
  const mine = useMyPerfumes();
  const [all, setAll] = useState(false);
  const perfumes = mine.status === "ready" ? mine.data[id] : [];
  return (
    <section id={id} aria-labelledby={`${id}-title`} className="scroll-mt-4 space-y-10">
      <h2 id={`${id}-title`} className="text-center text-[28px] sm:text-[38px]">{title}</h2>
      {mine.status === "error" ? (
        <p role="alert" className="text-sm text-destructive">
          불러오지 못했어요. 잠시 후 새로고침해 주세요.
        </p>
      ) : mine.status !== "ready" ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : perfumes.length === 0 ? (
        <EmptyState
          {...empty}
          action={
            <Link href="/perfumes" className={buttonVariants()}>
              향수 둘러보기
            </Link>
          }
        />
      ) : (
        <>
          <div className={perfumeGrid}>
            {(all ? perfumes : perfumes.slice(0, FIRST_COUNT)).map((p) => (
              <PerfumeCard key={p.id} perfume={p} />
            ))}
          </div>
          {!all && perfumes.length > FIRST_COUNT && (
            <div className="text-center">
              <Button aria-label={`${title} 더 보기`} onClick={() => setAll(true)}>
                더 보기
              </Button>
            </div>
          )}
        </>
      )}
    </section>
  );
}

// 찾는 향수 바꾸기
function PreferredGenderPicker({ initial }: { initial: PreferredGender | null }) {
  const [gender, setGender] = useState(initial);
  const [saving, setSaving] = useState(false);
  const [changed, setChanged] = useState(false);
  const [failed, setFailed] = useState(false);

  async function choose(next: PreferredGender) {
    if (next === gender || saving) return;
    setSaving(true);
    setChanged(false);
    setFailed(false);
    try {
      await savePreferredGender(next);
      setGender(next);
      setChanged(true);
      void refreshMyPerfumes().catch(() => {}); // 뒤로 가기로 메인에 가도 추천을 다시 받게
    } catch {
      setFailed(true);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div role="group" aria-labelledby="preferred-gender" className="mt-5">
      <p id="preferred-gender" className="text-sm text-muted-foreground">추천받을 향수</p>
      <div className="flex justify-center gap-6">
        {PREFERRED_GENDERS.map((g) => (
          <button
            key={g.code}
            type="button"
            aria-pressed={gender === g.code}
            onClick={() => choose(g.code)}
            className="min-h-11 min-w-11 text-muted-foreground underline-offset-[6px] hover:text-foreground aria-pressed:text-foreground aria-pressed:underline"
          >
            {g.label}
          </button>
        ))}
      </div>
      <p aria-live="polite" className="text-sm text-muted-foreground">
        {changed ? "바꿨어요. 메인 추천과 향 상담에 반영돼요" : "메인 추천과 향 상담에 반영돼요"}
      </p>
      {failed && <p role="alert" className="text-sm text-destructive">바꾸지 못했어요. 잠시 뒤 다시 눌러 주세요.</p>}
    </div>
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
    <section aria-labelledby="taste-title" className="space-y-10">
      <h2 id="taste-title" className="text-center text-[28px] sm:text-[38px]">나의 향</h2>
      {error ? (
        <p role="alert" className="text-sm text-destructive">
          취향 테스트 결과를 불러오지 못했어요. 잠시 후 새로고침해 주세요.
        </p>
      ) : result === undefined ? (
        <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : result === null ? (
        <EmptyState
          title="아직 내 취향 유형이 없어요"
          description="질문 몇 개에 답하면 나에게 맞는 향 유형과 향수를 알려드려요."
          action={
            <Link href="/taste" className={buttonVariants()}>
              취향 테스트 하기
            </Link>
          }
        />
      ) : (
        <div className="-mx-[18px] grid sm:mx-0 md:grid-cols-2">
          <div className="relative aspect-[4/3] bg-muted md:aspect-auto md:min-h-[420px]">
            <Image src={typeImage(result.type.id)} alt="" fill sizes="(min-width: 768px) 50vw, 100vw" className="object-cover" />
          </div>
          <div className="flex flex-col items-center justify-center bg-muted px-[22px] py-11 text-center md:px-12">
            <p className="font-heading text-[28px] sm:text-[38px]">{result.type.name}</p>
            <p className="mt-3 max-w-[24em] font-light text-muted-foreground">{result.type.description}</p>
            {result.createdAt && (
              <p className="mt-2 text-sm text-muted-foreground">{new Date(result.createdAt).toLocaleDateString("ko-KR")}에 테스트했어요</p>
            )}
            <Link href={`/taste/types/${result.type.id}`} className={`${buttonVariants()} mt-7`}>
              유형 자세히 보기
            </Link>
            <Link href="/taste" className={buttonVariants({ variant: "link" })}>
              다시 테스트하기
            </Link>
          </div>
        </div>
      )}
    </section>
  );
}
