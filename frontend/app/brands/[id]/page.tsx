import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { PageNav } from "@/components/page-nav";
import { PerfumeCard, perfumeGrid } from "@/components/perfume-card";
import { getBrand, getPerfumes } from "@/lib/api";
import { NOT_FOUND } from "@/lib/metadata";

const PAGE_SIZE = 20;

export async function generateMetadata({ params }: PageProps<"/brands/[id]">): Promise<Metadata> {
  const id = Number((await params).id);
  const brand = Number.isInteger(id) && id > 0 ? await getBrand(id) : null;
  if (!brand) return NOT_FOUND;
  const name = brand.nameKo ?? brand.name;
  return { title: `${name} 향수`, description: `${name} 향수 ${brand.perfumeCount.toLocaleString()}개의 향과 재료를 볼 수 있어요.` };
}

export default async function BrandPage({ params, searchParams }: PageProps<"/brands/[id]">) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id < 1) notFound();
  const sp = await searchParams;
  const page = Math.max(1, Number(Array.isArray(sp.page) ? sp.page[0] : sp.page) || 1);
  const [brand, result] = await Promise.all([
    getBrand(id),
    getPerfumes({ brand: id, page: page - 1, size: PAGE_SIZE }),
  ]);
  if (!brand) notFound();

  return (
    <div className="space-y-10">
      <div className="text-center">
        <h1 className="text-[28px] sm:text-[38px]">{brand.nameKo ?? brand.name}</h1>
        {brand.nameKo && <p className="text-muted-foreground">{brand.name}</p>}
        <p className="mt-3 text-muted-foreground">향수 {brand.perfumeCount.toLocaleString()}개</p>
        <Link href={`/perfumes?brand=${id}`} className="mt-1 inline-flex min-h-11 items-center underline underline-offset-[6px]">
          계열과 계절로 더 찾기
        </Link>
      </div>

      <div className={perfumeGrid}>
        {result.content.map((p) => (
          <PerfumeCard key={p.id} perfume={p} />
        ))}
      </div>

      <PageNav
        current={result.page + 1}
        totalPages={result.totalPages}
        href={(n) => (n > 1 ? `/brands/${id}?page=${n}` : `/brands/${id}`)}
      />
    </div>
  );
}
