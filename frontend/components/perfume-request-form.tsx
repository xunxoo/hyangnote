"use client";

import Link from "next/link";
import { useState } from "react";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { PerfumeSummary } from "@/lib/api";
import { ApiError, send } from "@/lib/auth";
import { concentrationLabel } from "@/lib/labels";

// 백엔드 PerfumeRequestController의 한도와 같다
const MAX_BRAND = 50;
const MAX_NAME = 100;

const FAILED: Record<number, string> = {
  400: "브랜드와 향수 이름을 다시 확인해 주세요.",
  429: "오늘은 더 요청할 수 없어요. 내일 다시 보내 주세요.",
};

/** 브랜드와 이름을 적어 보낸다. 이미 있는 향수면 저장하지 않고 그 향수로 가는 링크를 보여준다. */
export function PerfumeRequestForm({ name }: { name: string }) {
  const [sent, setSent] = useState(false);
  const [existing, setExisting] = useState<PerfumeSummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(form: FormData) {
    setBusy(true);
    setError(null);
    setExisting([]);
    try {
      const res = await send("POST", "/api/perfume-requests", { brand: form.get("brand"), name: form.get("name") });
      const data = (await res.json()) as { existing: PerfumeSummary[] };
      setExisting(data.existing);
      setSent(data.existing.length === 0);
    } catch (e) {
      setError((e instanceof ApiError && (e.text ?? FAILED[e.status])) || "요청을 보내지 못했어요. 잠시 뒤 다시 해 주세요.");
    }
    setBusy(false);
  }

  if (sent)
    return (
      <div role="status" className="mt-10 text-center">
        <p className="font-heading text-[22px]">요청을 받았어요</p>
        <p className="mt-3 text-muted-foreground">요청이 많은 향수부터 살펴볼게요.</p>
        <Link href="/perfumes" className={`${buttonVariants()} mt-7`}>
          향수 더 둘러보기
        </Link>
      </div>
    );

  return (
    <>
      <p className="mt-4 text-center font-light text-muted-foreground">찾는 향수의 브랜드와 이름을 적어 주세요.</p>
      <form
        className="mt-10 space-y-6"
        onSubmit={(e) => {
          e.preventDefault(); // action={}으로 보내면 끝난 뒤 적은 값이 지워진다
          void submit(new FormData(e.currentTarget));
        }}
      >
        <label className="block space-y-2">
          <span>브랜드</span>
          <Input name="brand" required maxLength={MAX_BRAND} autoComplete="off" placeholder="예: 르라보" />
        </label>
        <label className="block space-y-2">
          <span>향수 이름</span>
          <Input name="name" required maxLength={MAX_NAME} defaultValue={name.slice(0, MAX_NAME)} autoComplete="off" placeholder="예: 상탈 33" />
        </label>
        <div aria-live="polite">
          {error && <p className="text-sm text-destructive">{error}</p>}
          {existing.length > 0 && (
            <div className="border border-foreground px-5 py-4">
              <p>이미 있는 향수예요. 바로 볼 수 있어요.</p>
              <ul>
                {existing.map((p) => (
                  <li key={p.id}>
                    <Link href={`/perfumes/${p.id}`} className={buttonVariants({ variant: "link", className: "text-left whitespace-normal" })}>
                      {p.brandKo ?? p.brand} {p.nameKo ?? p.name}
                      {p.concentration && ` ${concentrationLabel(p.concentration)}`}
                    </Link>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
        <div className="text-center">
          <Button type="submit" disabled={busy}>
            요청 보내기
          </Button>
        </div>
      </form>
    </>
  );
}
