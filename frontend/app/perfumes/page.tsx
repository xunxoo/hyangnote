import Link from "next/link";
import { BrandSelect } from "@/components/brand-select";
import { PageNav } from "@/components/page-nav";
import { PerfumeCard } from "@/components/perfume-card";
import { SearchForm } from "@/components/search-form";
import { getBrands, getPerfumes } from "@/lib/api";
import { FAMILIES, SEASONS } from "@/lib/labels";
import { cn } from "@/lib/utils";

const PAGE_SIZE = 20;

type Filters = { q?: string; family?: string; season?: string; brand?: number; page?: number };

function first(value: string | string[] | undefined) {
  return Array.isArray(value) ? value[0] : value;
}

// 지금 조건에서 일부만 바꾼 주소. 필터를 바꾸면 1페이지로 돌아간다.
function hrefWith(current: Filters, change: Filters) {
  const next = { ...current, page: undefined, ...change };
  const params = new URLSearchParams();
  if (next.q) params.set("q", next.q);
  if (next.family) params.set("family", next.family);
  if (next.season) params.set("season", next.season);
  if (next.brand) params.set("brand", String(next.brand));
  if (next.page && next.page > 1) params.set("page", String(next.page));
  const query = params.toString();
  return query ? `/perfumes?${query}` : "/perfumes";
}

function Chip({ href, active, children }: { href: string; active: boolean; children: React.ReactNode }) {
  return (
    <Link
      href={href}
      aria-current={active ? "true" : undefined}
      className={cn(
        "rounded-full border px-3 py-1 text-sm",
        active ? "border-primary bg-primary text-primary-foreground" : "bg-white hover:border-primary",
      )}
    >
      {children}
    </Link>
  );
}

export default async function PerfumesPage({ searchParams }: PageProps<"/perfumes">) {
  const sp = await searchParams;
  const filters: Filters = {
    q: first(sp.q)?.trim() || undefined,
    family: first(sp.family) || undefined,
    season: first(sp.season) || undefined,
    brand: Number(first(sp.brand)) || undefined, // 숫자가 아니면 무시
    page: Math.max(1, Number(first(sp.page)) || 1), // 화면은 1페이지부터, API는 0부터
  };
  const [result, brands] = await Promise.all([
    getPerfumes({ ...filters, page: filters.page! - 1, size: PAGE_SIZE }),
    getBrands(),
  ]);

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">향수 찾기</h1>
      <SearchForm q={filters.q} keep={{ family: filters.family, season: filters.season, brand: filters.brand?.toString() }} />

      <div className="space-y-3">
        <div className="flex items-center gap-2">
          <span className="w-12 shrink-0 text-sm text-muted-foreground">브랜드</span>
          {/* key: 브랜드를 바꾸면 새로 그려서 펼친 상자를 닫는다 */}
          <BrandSelect
            key={filters.brand ?? "all"}
            options={brands.map((b) => ({ ...b, href: hrefWith(filters, { brand: b.id }) }))}
            selectedId={filters.brand}
            allHref={hrefWith(filters, { brand: undefined })}
          />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span className="w-12 text-sm text-muted-foreground">계열</span>
          <Chip href={hrefWith(filters, { family: undefined })} active={!filters.family}>
            전체
          </Chip>
          {FAMILIES.map((f) => (
            <Chip key={f.code} href={hrefWith(filters, { family: f.code })} active={filters.family === f.code}>
              {f.label}
            </Chip>
          ))}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span className="w-12 text-sm text-muted-foreground">계절</span>
          <Chip href={hrefWith(filters, { season: undefined })} active={!filters.season}>
            전체
          </Chip>
          {SEASONS.map((s) => (
            <Chip key={s.code} href={hrefWith(filters, { season: s.code })} active={filters.season === s.code}>
              {s.label}
            </Chip>
          ))}
        </div>
      </div>

      <p className="text-sm text-muted-foreground">{result.totalElements.toLocaleString()}개</p>

      {result.content.length === 0 ? (
        <p className="py-16 text-center text-muted-foreground">조건에 맞는 향수가 없어요.</p>
      ) : (
        <div className="grid grid-cols-2 gap-6 sm:grid-cols-4">
          {result.content.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="search" position={result.page * PAGE_SIZE + i + 1} />
          ))}
        </div>
      )}

      <PageNav current={result.page + 1} totalPages={result.totalPages} href={(n) => hrefWith(filters, { page: n })} />
    </div>
  );
}

