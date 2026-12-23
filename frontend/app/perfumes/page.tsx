import type { Metadata } from "next";
import Link from "next/link";
import { BrandSelect } from "@/components/brand-select";
import { EmptyState } from "@/components/empty-state";
import { MoreChips } from "@/components/more-chips";
import { PageNav } from "@/components/page-nav";
import { PerfumeCard, perfumeGrid } from "@/components/perfume-card";
import { SearchForm } from "@/components/search-form";
import { buttonVariants } from "@/components/ui/button";
import { getBrands, getPerfumes } from "@/lib/api";
import { FAMILIES, GENDERS, SEASONS } from "@/lib/labels";
import { cn } from "@/lib/utils";

const PAGE_SIZE = 20;

// 계열은 자주 찾는 것만 펼쳐 두고 나머지는 "더 보기"
const MAIN_FAMILIES = ["Wood & Root", "Petal Garden", "Sunlit Citrus", "Green Leaf", "Spice Route", "Velvet Sweet"];
const mainFamilies = MAIN_FAMILIES.map((code) => FAMILIES.find((f) => f.code === code)!);
const moreFamilies = FAMILIES.filter((f) => !MAIN_FAMILIES.includes(f.code));

export const metadata: Metadata = { title: "향수 찾기" };

type Filters = { q?: string; family?: string; season?: string; gender?: string; brand?: number; page?: number };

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
  if (next.gender) params.set("gender", next.gender);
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
        "flex min-h-11 items-center border-b border-transparent",
        active ? "border-foreground text-foreground" : "text-muted-foreground hover:text-foreground",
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
    gender: GENDERS.find((g) => g.code === first(sp.gender))?.code, // 모르는 값이면 전체
    brand: Number(first(sp.brand)) || undefined, // 숫자가 아니면 무시
    page: Math.max(1, Number(first(sp.page)) || 1), // 화면은 1페이지부터, API는 0부터
  };
  const [result, brands] = await Promise.all([
    getPerfumes({ ...filters, page: filters.page! - 1, size: PAGE_SIZE }),
    getBrands(),
  ]);

  return (
    <div className="space-y-8">
      <h1 className="text-center text-[28px] sm:text-[38px]">향수 찾기</h1>
      <SearchForm q={filters.q} keep={{ family: filters.family, season: filters.season, gender: filters.gender, brand: filters.brand?.toString() }} />

      <div className="space-y-2 border-y border-border py-4">
        <div className="flex items-center gap-2">
          <span className="w-12 shrink-0 text-muted-foreground">브랜드</span>
          {/* key: 브랜드를 바꾸면 새로 그려서 펼친 상자를 닫는다 */}
          <BrandSelect
            key={filters.brand ?? "all"}
            options={brands.map((b) => ({ ...b, href: hrefWith(filters, { brand: b.id }) }))}
            selectedId={filters.brand}
            allHref={hrefWith(filters, { brand: undefined })}
          />
        </div>
        <div className="flex items-start gap-2">
          <span className="w-12 shrink-0 pt-2.5 text-muted-foreground">계열</span>
          <div className="flex flex-wrap gap-x-6">
            <Chip href={hrefWith(filters, { family: undefined })} active={!filters.family}>
              전체
            </Chip>
            {mainFamilies.map((f) => (
              <Chip key={f.code} href={hrefWith(filters, { family: f.code })} active={filters.family === f.code}>
                {f.label}
              </Chip>
            ))}
            <MoreChips defaultOpen={moreFamilies.some((f) => f.code === filters.family)}>
              {moreFamilies.map((f) => (
                <Chip key={f.code} href={hrefWith(filters, { family: f.code })} active={filters.family === f.code}>
                  {f.label}
                </Chip>
              ))}
            </MoreChips>
          </div>
        </div>
        <div className="flex items-start gap-2">
          <span className="w-12 shrink-0 pt-2.5 text-muted-foreground">계절</span>
          <div className="flex flex-wrap gap-x-6">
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
        <div className="flex items-start gap-2">
          <span className="w-12 shrink-0 pt-2.5 text-muted-foreground">성별</span>
          <div className="flex flex-wrap gap-x-6">
            <Chip href={hrefWith(filters, { gender: undefined })} active={!filters.gender}>
              전체
            </Chip>
            {GENDERS.map((g) => (
              <Chip key={g.code} href={hrefWith(filters, { gender: g.code })} active={filters.gender === g.code}>
                {g.label}
              </Chip>
            ))}
          </div>
        </div>
      </div>

      <p className="text-sm text-muted-foreground tabular-nums">{result.totalElements.toLocaleString()}개</p>

      {result.content.length === 0 ? (
        <EmptyState
          title="조건에 맞는 향수가 없어요"
          description="검색어를 줄이거나 계열·계절·성별·브랜드 조건을 풀면 더 많이 볼 수 있어요."
          action={
            <Link href="/perfumes" className={buttonVariants()}>
              조건 모두 지우기
            </Link>
          }
        />
      ) : (
        <div className={perfumeGrid}>
          {result.content.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="search" position={result.page * PAGE_SIZE + i + 1} />
          ))}
        </div>
      )}

      <PageNav current={result.page + 1} totalPages={result.totalPages} href={(n) => hrefWith(filters, { page: n })} />

      <section aria-labelledby="request-title" className="border-t border-border pt-[52px] text-center sm:pt-[76px]">
        <h2 id="request-title" className="text-[22px]">찾는 향수가 없나요?</h2>
        <Link
          href={filters.q ? `/perfumes/request?${new URLSearchParams({ name: filters.q })}` : "/perfumes/request"}
          className={`${buttonVariants()} mt-5`}
        >
          추가 요청하기
        </Link>
      </section>
    </div>
  );
}

