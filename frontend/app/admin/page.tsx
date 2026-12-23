"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Button, buttonVariants } from "@/components/ui/button";
import type { PerfumeSummary } from "@/lib/api";
import { errorText, getAddedPerfumes, getRequests, rejectRequest, type AdminRequest } from "@/lib/admin";
import { concentrationLabel } from "@/lib/labels";

const row = "flex flex-wrap items-center justify-between gap-x-6 gap-y-3 py-5";
const list = "mt-6 divide-y divide-border border-y border-border";

// 관리자: 추가 요청 목록과 직접 추가한 향수
export default function AdminPage() {
  const [data, setData] = useState<{ requests: AdminRequest[]; perfumes: PerfumeSummary[] } | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([getRequests(), getAddedPerfumes()]).then(
      ([requests, perfumes]) => setData({ requests, perfumes }),
      (e) => setError(errorText(e)),
    );
  }, []);

  async function onReject(r: AdminRequest) {
    if (!window.confirm(`"${r.brand} ${r.name}" 요청을 거절할까요? 목록에서 사라지고 되돌릴 수 없어요.`)) return;
    setError(null);
    try {
      await rejectRequest(r.id);
      setData((d) => d && { ...d, requests: d.requests.filter((x) => x.id !== r.id) });
    } catch (e) {
      setError(errorText(e));
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-[60px] sm:space-y-[84px]">
      <section className="text-center">
        <h1 className="text-[28px] sm:text-[38px]">관리자</h1>
        <Link href="/admin/perfumes/new" className={`${buttonVariants()} mt-6`}>
          향수 추가하기
        </Link>
      </section>
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      {!data ? (
        !error && <p className="text-sm text-muted-foreground">불러오는 중…</p>
      ) : (
        <>
          <section aria-labelledby="requests-title">
            <h2 id="requests-title" className="text-[22px]">추가 요청</h2>
            {data.requests.length === 0 ? (
              <p className="mt-4 text-muted-foreground">들어온 요청이 없어요.</p>
            ) : (
              <ul className={list}>
                {data.requests.map((r) => (
                  <li key={r.id} className={row}>
                    <div className="min-w-0 flex-1 basis-56">
                      <p className="font-heading text-[19px] leading-[1.35] sm:text-[22px]">{r.name}</p>
                      <p className="mt-1 text-muted-foreground tabular-nums">
                        {r.brand}, {r.count}번 요청
                      </p>
                    </div>
                    <div className="flex items-center gap-4">
                      <Link
                        href={`/admin/perfumes/new?${new URLSearchParams({ request: String(r.id), brand: r.brand, name: r.name })}`}
                        aria-label={`${r.name} 추가하기`}
                        className={buttonVariants()}
                      >
                        추가하기
                      </Link>
                      <Button variant="link" onClick={() => onReject(r)} aria-label={`${r.name} 거절`}>
                        거절
                      </Button>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section aria-labelledby="added-title">
            <h2 id="added-title" className="text-[22px]">직접 추가한 향수</h2>
            {data.perfumes.length === 0 ? (
              <p className="mt-4 text-muted-foreground">아직 추가한 향수가 없어요.</p>
            ) : (
              <ul className={list}>
                {data.perfumes.map((p) => (
                  <li key={p.id} className={row}>
                    <div className="min-w-0 flex-1 basis-56">
                      <Link href={`/perfumes/${p.id}`} className="font-heading text-[19px] leading-[1.35] hover:underline hover:underline-offset-4 sm:text-[22px]">
                        {p.nameKo ?? p.name}
                      </Link>
                      <p className="mt-1 text-muted-foreground">
                        {p.brandKo ?? p.brand}
                        {p.concentration && `, ${concentrationLabel(p.concentration)}`}
                      </p>
                    </div>
                    <Link href={`/admin/perfumes/${p.id}`} aria-label={`${p.nameKo ?? p.name} 고치기`} className={buttonVariants({ variant: "link" })}>
                      고치기
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  );
}
