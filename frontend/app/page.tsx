import { cookies } from "next/headers";
import Image from "next/image";
import Link from "next/link";
import { HeroMedia } from "@/components/hero-video";
import { MyRecommendations } from "@/components/my-recommendations";
import { PerfumeCard, perfumeRow, perfumeRowSizes } from "@/components/perfume-card";
import { ScentTimeline } from "@/components/scent-timeline";
import { buttonVariants } from "@/components/ui/button";
import { getMyRecommendations, getPerfume, getPerfumes, getViewer, perfumeHref } from "@/lib/api";
import { FAMILIES } from "@/lib/labels";
import { cn } from "@/lib/utils";

const familyLabel = (code: string) => FAMILIES.find((f) => f.code === code)!.label;

// "지금 많이 찾는 향수"의 계열 탭과 "재료로 둘러보기"가 함께 쓰는 계열 6개와 그 사진 (public/images/notes)
const MAIN_FAMILIES = [
  { code: "Wood & Root", image: "wood" },
  { code: "Petal Garden", image: "rose" },
  { code: "Sunlit Citrus", image: "citrus" },
  { code: "Green Leaf", image: "green" },
  { code: "Spice Route", image: "spice" },
  { code: "Velvet Sweet", image: "vanilla" },
].map((f) => ({ ...f, label: familyLabel(f.code) }));

const SHELF_COUNT = 10;
const RECOMMEND_COUNT = 8;

// "향은 시간에 따라 변해요"의 예시: 디올 미스 디올 블루밍 부케 EDT (베르가못 → 로즈·작약 → 머스크). 노트는 DB의 실제 노트를 보여준다.
const TIMELINE_PERFUME_ID = 1049;
const TIMELINE = [
  { time: "뿌린 직후", photo: "/images/notes/dior-top.jpg", alt: "창가 대리석 테이블 위에 놓인 베르가못, 반으로 자른 것 하나", description: "상큼한 베르가못으로 산뜻하게 시작해요." },
  { time: "30분 뒤", photo: "/images/notes/dior-heart.jpg", alt: "창가 대리석 테이블 위에 놓인 분홍 장미와 작약", description: "장미와 작약이 꽃다발처럼 피어올라요." },
  { time: "몇 시간 뒤", photo: "/images/notes/dior-base.jpg", alt: "창가 대리석 테이블 위 리넨에 놓인 목화", description: "깨끗하고 포근한 머스크가 은은하게 남아요." },
];

const title = "text-[28px] sm:text-[38px]";
const lead = "mx-auto mt-4 max-w-[36em] text-base font-light text-muted-foreground sm:text-[17px]";

export default async function Home({ searchParams }: PageProps<"/">) {
  const shelf = (await searchParams).shelf;
  const family = MAIN_FAMILIES.find((f) => f.code === shelf)?.code; // 모르는 값이면 전체
  // Scento popularity_rank(1이 가장 유명) 순서
  const session = (await cookies()).get("JSESSIONID")?.value;
  // 추천은 화면과 함께 받아 처음부터 그린다 (늦게 떠서 아래 내용이 밀리지 않게). 테스트 전이면 쓰지 않는다.
  const [popular, example, viewer, recommendations] = await Promise.all([
    getPerfumes({ sort: "popular", family, size: SHELF_COUNT }),
    getPerfume(TIMELINE_PERFUME_ID),
    getViewer(session),
    session ? getMyRecommendations(session, RECOMMEND_COUNT) : null,
  ]);
  const stages = example
    ? [example.notes.top, example.notes.middle, example.notes.base].map((notes, i) => ({ ...TIMELINE[i], notes }))
    : null;
  const tabs = [{ code: undefined, label: "전체" }, ...MAIN_FAMILIES];

  return (
    <div data-bleed>
      {/* 모바일은 영상과 같은 375:540 비율, PC는 높이 720px. 사진과 영상 모두 가운데 기준 */}
      <section className="relative aspect-[375/540] bg-muted md:aspect-auto md:h-[720px]">
        <HeroMedia alt="무화과 잎과 라벤더 곁에 놓인 향수병" />
        {/* 취향 테스트 결과가 있으면 내 유형을 보러, 없으면 테스트하러 */}
        <Link
          href={viewer.tested ? "/me" : "/taste"}
          className={cn(buttonVariants(), "absolute bottom-[34px] left-1/2 -translate-x-1/2 md:bottom-[52px]")}
        >
          {viewer.tested ? "내 향 유형 보기" : "취향 테스트 시작하기"}
        </Link>
      </section>

      <section className="px-[22px] pt-[52px] pb-[60px] text-center sm:px-6 sm:pt-[72px] sm:pb-[84px]">
        <h1 className={title}>향을 몰라도, 나에게 맞는 향은 있어요</h1>
        <p className={cn(lead, "text-balance")}>
          평소 좋아하는 계절, 옷, 장소를 골라 보세요. 질문&nbsp;10개로 당신의 향 유형과 어울리는 향수를 찾아 드려요.
        </p>
      </section>

      {/* 나를 위한 추천: 로그인 안 했으면 없음, 테스트 전이면 테스트 권하기, 테스트 후면 추천 줄 */}
      {viewer.tested ? (
        <MyRecommendations limit={RECOMMEND_COUNT} shelf initial={recommendations} />
      ) : viewer.loggedIn ? (
        <section aria-labelledby="recommend-title" className="bg-muted px-[22px] pt-14 text-center sm:pt-[76px]">
          <h2 id="recommend-title" className={title}>나를 위한 추천</h2>
          <p className={cn(lead, "mb-7")}>질문 10개에 답하면 내 취향에 맞는 향수를 골라 드려요.</p>
          <Link href="/taste" className={buttonVariants()}>
            취향 테스트 시작하기
          </Link>
        </section>
      ) : null}

      <section id="shelf" aria-labelledby="shelf-title" className="scroll-mt-4 overflow-hidden bg-muted pt-14 pb-[60px] pl-[18px] sm:pt-[76px] sm:pb-[84px] sm:pl-11">
        <h2 id="shelf-title" className={cn(title, "pr-[18px] text-center sm:pr-11")}>
          지금 많이 찾는 향수
        </h2>
        <nav aria-label="계열" className="my-[18px] flex gap-6 overflow-x-auto whitespace-nowrap [scrollbar-width:none] sm:mt-[22px] sm:mr-11 sm:mb-11 sm:justify-center sm:gap-[34px]">
          {tabs.map((t) => (
            <Link
              key={t.label}
              href={t.code ? `/?shelf=${encodeURIComponent(t.code)}#shelf` : "/#shelf"}
              scroll={false}
              aria-current={t.code === family ? "true" : undefined}
              className="flex min-h-11 items-center border-b border-transparent text-muted-foreground aria-[current]:border-foreground aria-[current]:text-foreground"
            >
              {t.label}
            </Link>
          ))}
        </nav>
        <div className={perfumeRow}>
          {popular.content.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="home" position={i + 1} sizes={perfumeRowSizes} />
          ))}
        </div>
      </section>

      <div className="hidden h-24 md:block" />

      {example && stages && (
        <ScentTimeline stages={stages} perfumeHref={perfumeHref(example.id)} perfumeName={example.nameKo ?? example.name} />
      )}

      <section id="gift" aria-labelledby="gift-title" className="grid scroll-mt-4 md:h-[580px] md:grid-cols-2">
        <div className="flex flex-col items-center justify-center px-[22px] pt-11 pb-[60px] text-center md:px-16 md:py-12">
          <h2 id="gift-title" className={title}>선물할 향도 골라 드릴게요</h2>
          <p className={cn(lead, "mb-7 max-w-[24em] text-balance")}>받는 사람을 한 줄로 적으면 어울리는 향수를 찾아 주는 기능을 준비하고 있어요.</p>
          <p className="font-heading text-[17px] text-muted-foreground">곧 열려요</p>
        </div>
        <div className="relative order-first h-[290px] overflow-hidden bg-muted md:order-none md:h-full">
          <Image src="/images/notes/gift.jpg" alt="리본을 묶은 선물 상자" fill sizes="(min-width: 768px) 50vw, 100vw" className="object-cover" />
        </div>
      </section>

      <section aria-labelledby="family-title" className="px-[18px] pt-[60px] pb-[60px] text-center sm:px-11 sm:pt-[104px] sm:pb-[104px]">
        <h2 id="family-title" className={title}>재료로 둘러보기</h2>
        <div className="mt-8 grid grid-cols-2 gap-x-3 gap-y-8 sm:mt-12 md:grid-cols-6 md:gap-4">
          {MAIN_FAMILIES.map((f) => (
            <Link key={f.code} href={`/perfumes?family=${encodeURIComponent(f.code)}`} className="group">
              <div className="relative aspect-square overflow-hidden bg-muted">
                <Image src={`/images/notes/${f.image}.jpg`} alt="" fill sizes="(min-width: 768px) 16vw, 50vw" className="object-cover" />
              </div>
              <p className="mt-[18px]">
                <span className="border-b border-foreground pb-[3px] font-heading text-[17px] group-hover:border-b-2">{f.label}</span>
              </p>
            </Link>
          ))}
        </div>
      </section>
    </div>
  );
}
