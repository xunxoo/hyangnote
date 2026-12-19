import Link from "next/link";
import { MyRecommendations } from "@/components/my-recommendations";
import { PerfumeCard } from "@/components/perfume-card";
import { SearchForm } from "@/components/search-form";
import { buttonVariants } from "@/components/ui/button";
import { getPerfumes } from "@/lib/api";

const POPULAR_COUNT = 8;

export default async function Home() {
  // Scento popularity_rank(1이 가장 유명) 순서로 앞에서 몇 개
  const popular = await getPerfumes({ sort: "popular", size: POPULAR_COUNT });

  return (
    <div className="space-y-12">
      <section className="space-y-4 py-8 text-center">
        <h1 className="text-3xl font-bold text-primary">향노트</h1>
        <p className="text-muted-foreground">좋아하는 향수로 비슷한 향수를 찾아보세요</p>
        <div className="mx-auto max-w-xl">
          <SearchForm />
        </div>
        <p className="pt-4 text-sm text-muted-foreground">어떤 향을 좋아하는지 잘 모르겠다면</p>
        <Link href="/taste" className={buttonVariants({ size: "lg" })}>
          취향 테스트
        </Link>
      </section>

      {/* 로그인했을 때만 보인다 */}
      <MyRecommendations limit={10} />

      <section className="space-y-4">
        <div className="flex items-baseline justify-between">
          <h2 className="text-xl font-semibold">인기 향수</h2>
          <Link href="/perfumes" className="text-sm text-muted-foreground hover:text-foreground">
            전체 보기
          </Link>
        </div>
        <div className="grid grid-cols-2 gap-6 sm:grid-cols-4">
          {popular.content.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="home" position={i + 1} />
          ))}
        </div>
      </section>
    </div>
  );
}
