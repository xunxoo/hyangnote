import Link from "next/link";
import { PerfumeCard } from "@/components/perfume-card";
import { SearchForm } from "@/components/search-form";
import {
  Pagination,
  PaginationContent,
  PaginationItem,
  PaginationLink,
  PaginationNext,
  PaginationPrevious,
} from "@/components/ui/pagination";
import { getPerfumes } from "@/lib/api";
import { FAMILIES, SEASONS } from "@/lib/labels";
import { cn } from "@/lib/utils";

const PAGE_SIZE = 20;

type Filters = { q?: string; family?: string; season?: string; page?: number };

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
    page: Math.max(1, Number(first(sp.page)) || 1), // 화면은 1페이지부터, API는 0부터
  };
  const result = await getPerfumes({ ...filters, page: filters.page! - 1, size: PAGE_SIZE });
  const current = result.page + 1;
  const pages = pageNumbers(current, result.totalPages);

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">향수 찾기</h1>
      <SearchForm q={filters.q} keep={{ family: filters.family, season: filters.season }} />

      <div className="space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          <span className="w-10 text-sm text-muted-foreground">계열</span>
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
          <span className="w-10 text-sm text-muted-foreground">계절</span>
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
          {result.content.map((p) => (
            <PerfumeCard key={p.id} perfume={p} />
          ))}
        </div>
      )}

      {result.totalPages > 1 && (
        <Pagination>
          <PaginationContent>
            {current > 1 && (
              <PaginationItem>
                <PaginationPrevious href={hrefWith(filters, { page: current - 1 })} text="이전" />
              </PaginationItem>
            )}
            {pages.map((n) => (
              <PaginationItem key={n}>
                <PaginationLink href={hrefWith(filters, { page: n })} isActive={n === current}>
                  {n}
                </PaginationLink>
              </PaginationItem>
            ))}
            {current < result.totalPages && (
              <PaginationItem>
                <PaginationNext href={hrefWith(filters, { page: current + 1 })} text="다음" />
              </PaginationItem>
            )}
          </PaginationContent>
        </Pagination>
      )}
    </div>
  );
}

// 현재 페이지 앞뒤로 2개씩 (최대 5개)
function pageNumbers(current: number, total: number) {
  const start = Math.max(1, Math.min(current - 2, total - 4));
  const end = Math.min(total, start + 4);
  return Array.from({ length: end - start + 1 }, (_, i) => start + i);
}
