"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState } from "react";
import { PageNav } from "@/components/page-nav";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  deletePerfume,
  errorText,
  getAdminPerfumes,
  getRequests,
  rejectRequest,
  restoreRequest,
  type AdminPerfume,
  type AdminRequest,
} from "@/lib/admin";
import type { Page } from "@/lib/api";
import { concentrationLabel } from "@/lib/labels";

const row = "flex flex-wrap items-center justify-between gap-x-6 gap-y-3 py-5";
const list = "mt-6 divide-y divide-border border-y border-border";
const itemName = "font-heading text-[19px] leading-[1.35] sm:text-[22px]";

// 관리자: 추가 요청과 모든 향수
export default function AdminPage() {
  return (
    <div className="mx-auto max-w-3xl space-y-[60px] sm:space-y-[84px]">
      <section className="text-center">
        <h1 className="text-[28px] sm:text-[38px]">관리자</h1>
        <div className="mt-6 flex flex-col items-center gap-2">
          <Link href="/admin/perfumes/new" className={buttonVariants()}>
            향수 추가하기
          </Link>
          <Link href="/admin/feedback" className={buttonVariants({ variant: "link" })}>
            추천 만족도 보기
          </Link>
        </div>
      </section>
      <Requests />
      <Suspense>
        <Perfumes />
      </Suspense>
    </div>
  );
}

function ErrorLine({ text }: { text: string | null }) {
  return (
    text && (
      <p role="alert" className="mt-4 text-sm text-destructive">
        {text}
      </p>
    )
  );
}

function Requests() {
  const [rejected, setRejected] = useState(false); // 거절한 요청을 보는 중인지
  const [requests, setRequests] = useState<AdminRequest[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let stale = false; // 그사이 탭을 또 바꿨다
    getRequests(rejected).then(
      (r) => !stale && setRequests(r),
      (e) => !stale && setError(errorText(e)),
    );
    return () => {
      stale = true;
    };
  }, [rejected]);

  async function move(r: AdminRequest) {
    if (!rejected && !window.confirm(`"${r.brand} ${r.name}" 요청을 거절할까요? 거절한 요청에서 되돌릴 수 있어요.`)) return;
    setError(null);
    try {
      await (rejected ? restoreRequest(r.id) : rejectRequest(r.id));
      setRequests((all) => all && all.filter((x) => x.id !== r.id));
    } catch (e) {
      setError(errorText(e));
    }
  }

  return (
    <section aria-labelledby="requests-title">
      <h2 id="requests-title" className="text-[22px]">추가 요청</h2>
      <div className="mt-2 flex gap-6">
        {[false, true].map((v) => (
          <button
            key={String(v)}
            type="button"
            aria-pressed={rejected === v}
            onClick={() => {
              if (rejected === v) return;
              setRequests(null);
              setError(null);
              setRejected(v);
            }}
            className="min-h-11 cursor-pointer border-b border-transparent text-muted-foreground hover:text-foreground aria-pressed:border-foreground aria-pressed:text-foreground"
          >
            {v ? "거절한 요청" : "들어온 요청"}
          </button>
        ))}
      </div>
      <ErrorLine text={error} />
      {!requests ? (
        !error && <p className="mt-4 text-sm text-muted-foreground">불러오는 중…</p>
      ) : requests.length === 0 ? (
        <p className="mt-4 text-muted-foreground">{rejected ? "거절한 요청이 없어요." : "들어온 요청이 없어요."}</p>
      ) : (
        <ul className={list}>
          {requests.map((r) => (
            <li key={r.id} className={row}>
              <div className="min-w-0 flex-1 basis-56">
                <p className={itemName}>{r.name}</p>
                <p className="mt-1 text-muted-foreground tabular-nums">
                  {r.brand}, {r.count}번 요청
                </p>
              </div>
              <div className="flex items-center gap-4">
                {!rejected && (
                  <Link
                    href={`/admin/perfumes/new?${new URLSearchParams({ request: String(r.id), brand: r.brand, name: r.name })}`}
                    aria-label={`${r.name} 추가하기`}
                    className={buttonVariants()}
                  >
                    추가하기
                  </Link>
                )}
                <Button variant="link" onClick={() => move(r)} aria-label={`${r.name} ${rejected ? "되돌리기" : "거절"}`}>
                  {rejected ? "되돌리기" : "거절"}
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

const hrefOf = (q: string, page: number) => {
  const params = new URLSearchParams({ ...(q && { q }), ...(page > 1 && { page: String(page) }) }).toString();
  return `/admin${params && `?${params}`}#perfumes`;
};

// 검색어와 페이지는 주소에 둔다: 뒤로 가거나 새로고침해도 같은 자리
function Perfumes() {
  const router = useRouter();
  const params = useSearchParams();
  const q = params.get("q") ?? "";
  const page = Math.max(1, Math.floor(Number(params.get("page"))) || 1);
  const [result, setResult] = useState<Page<AdminPerfume> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [version, setVersion] = useState(0); // 지운 뒤 다시 받기

  useEffect(() => {
    let stale = false;
    getAdminPerfumes(q, page - 1).then(
      (r) => {
        if (stale) return;
        setResult(r);
        setError(null);
      },
      (e) => !stale && setError(errorText(e)),
    );
    return () => {
      stale = true;
    };
  }, [q, page, version]);

  async function onDelete({ perfume: p }: AdminPerfume) {
    if (!window.confirm(`"${p.brandKo ?? p.brand} ${p.nameKo ?? p.name}" 향수를 삭제할까요? 찜과 본 기록도 지워지고 되돌릴 수 없어요.`)) return;
    setError(null);
    try {
      await deletePerfume(p.id);
      // 마지막 페이지의 하나 남은 향수를 지웠으면 앞 페이지로
      if (result?.content.length === 1 && page > 1) router.replace(hrefOf(q, page - 1));
      else setVersion((v) => v + 1);
    } catch (e) {
      setError(errorText(e));
    }
  }

  return (
    <section id="perfumes" aria-labelledby="perfumes-title" className="scroll-mt-6">
      <h2 id="perfumes-title" className="text-[22px]">향수</h2>
      <form
        role="search"
        className="mt-4 flex gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          router.push(hrefOf(String(new FormData(e.currentTarget).get("q")).trim(), 1));
        }}
      >
        <Input key={q} type="search" name="q" defaultValue={q} placeholder="브랜드나 이름" autoComplete="off" aria-label="향수 검색" />
        <Button type="submit">검색</Button>
      </form>
      <ErrorLine text={error} />
      {!result ? (
        !error && <p className="mt-4 text-sm text-muted-foreground">불러오는 중…</p>
      ) : (
        <>
          <p className="mt-4 text-sm text-muted-foreground tabular-nums">{result.totalElements.toLocaleString()}개</p>
          {result.content.length === 0 ? (
            <p className="mt-4 text-muted-foreground">찾는 향수가 없어요.</p>
          ) : (
            <ul className={list}>
              {result.content.map((item) => {
                const p = item.perfume;
                const name = p.nameKo ?? p.name;
                return (
                  <li key={p.id} className={row}>
                    <div className="min-w-0 flex-1 basis-56">
                      <Link href={`/perfumes/${p.id}`} className={`${itemName} hover:underline hover:underline-offset-4`}>
                        {name}
                      </Link>
                      <p className="mt-1 text-muted-foreground">
                        {p.brandKo ?? p.brand}
                        {p.concentration && `, ${concentrationLabel(p.concentration)}`}
                      </p>
                      <p className="mt-1 text-sm text-muted-foreground tabular-nums">
                        찜 {item.likes.toLocaleString()}개{item.priority && ", 먼저 추천"}
                      </p>
                    </div>
                    <div className="flex items-center gap-4">
                      <Link href={`/admin/perfumes/${p.id}`} aria-label={`${name} 고치기`} className={buttonVariants({ variant: "link" })}>
                        고치기
                      </Link>
                      <Button variant="link" onClick={() => onDelete(item)} aria-label={`${name} 삭제`}>
                        삭제
                      </Button>
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
          <PageNav current={page} totalPages={result.totalPages} href={(n) => hrefOf(q, n)} />
        </>
      )}
    </section>
  );
}
