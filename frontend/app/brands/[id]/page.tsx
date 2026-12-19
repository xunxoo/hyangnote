import Link from "next/link";
import { notFound } from "next/navigation";
import { PageNav } from "@/components/page-nav";
import { PerfumeCard } from "@/components/perfume-card";
import { getBrand, getPerfumes } from "@/lib/api";

const PAGE_SIZE = 20;

export default async function BrandPage({ params, searchParams }: PageProps<"/brands/[id]">) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id < 1) notFound();
  const sp = await searchParams;
  const page = Math.max(1, Number(Array.isArray(sp.page) ? sp.page[0] : sp.page) || 1);
  const [brand, result] = await Promise.all([
    getBrand(id),
    getPerfumes({ brand: id, sort: "popular", page: page - 1, size: PAGE_SIZE }),
  ]);
  if (!brand) notFound();

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">{brand.nameKo ?? brand.name}</h1>
        {brand.nameKo && <p className="text-muted-foreground">{brand.name}</p>}
        <p className="mt-1 text-sm text-muted-foreground">
          향수 {brand.perfumeCount.toLocaleString()}개 ·{" "}
          <Link href={`/perfumes?brand=${id}`} className="underline hover:text-foreground">
            계열·계절로 더 찾기
          </Link>
        </p>
      </div>

      <div className="grid grid-cols-2 gap-6 sm:grid-cols-4">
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
