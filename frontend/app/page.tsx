import { cookies } from "next/headers";
import Link from "next/link";
import { HeroMedia } from "@/components/hero-video";
import { MyRecommendations } from "@/components/my-recommendations";
import { PerfumeCard, perfumeRow, perfumeRowSizes } from "@/components/perfume-card";
import { ScentTimeline } from "@/components/scent-timeline";
import { ScrollRow } from "@/components/scroll-row";
import { buttonVariants } from "@/components/ui/button";
import { findPerfume, getMyRecommendations, getPerfumes, getViewer, perfumeHref } from "@/lib/api";
import { FAMILIES } from "@/lib/labels";
import { cn } from "@/lib/utils";

const familyLabel = (code: string) => FAMILIES.find((f) => f.code === code)!.label;

// "지금 많이 찾는 향수"의 계열 탭 6개
const MAIN_FAMILIES = ["Wood & Root", "Petal Garden", "Sunlit Citrus", "Green Leaf", "Spice Route", "Velvet Sweet"].map((code) => ({
  code,
  label: familyLabel(code),
}));

const SHELF_COUNT = 10;
const RECOMMEND_COUNT = 8;

// "향은 시간에 따라 변해요"의 예시: 디올 미스 디올 블루밍 부케 EDT (베르가못 → 로즈·작약 → 머스크). 노트는 DB의 실제 노트를 보여준다.
const TIMELINE_PERFUME = { brand: "Dior", name: "Miss Dior Blooming Bouquet", concentration: "EDT" };
const TIMELINE = [
  { time: "뿌린 직후", photo: "/images/notes/dior-top.jpg", alt: "창가 대리석 테이블 위에 놓인 베르가못, 반으로 자른 것 하나", description: "상큼한 베르가못으로 산뜻하게 시작해요." },
  { time: "30분 뒤", photo: "/images/notes/dior-heart.jpg", alt: "창가 대리석 테이블 위에 놓인 분홍 장미와 작약", description: "장미와 작약이 꽃다발처럼 피어올라요." },
  { time: "몇 시간 뒤", photo: "/images/notes/dior-base.jpg", alt: "창가 대리석 테이블 위 리넨에 놓인 목화", description: "깨끗하고 포근한 머스크가 은은하게 남아요." },
];

const title = "text-[28px] sm:text-[38px]";
// 섹션 위아래 여백은 모두 같게
const sectionY = "py-[56px] sm:py-[84px]";
const lead = "mx-auto mt-4 max-w-[36em] text-base font-light text-muted-foreground sm:text-[17px]";

export default async function Home({ searchParams }: PageProps<"/">) {
  const shelf = (await searchParams).shelf;
  const family = MAIN_FAMILIES.find((f) => f.code === shelf)?.code; // 모르는 값이면 전체
  // Scento popularity_rank(1이 가장 유명) 순서
  const session = (await cookies()).get("JSESSIONID")?.value;
  // 추천은 화면과 함께 받아 처음부터 그린다 (늦게 떠서 아래 내용이 밀리지 않게). 테스트 전이면 쓰지 않는다.
  const [popular, example, viewer, recommendations] = await Promise.all([
    getPerfumes({ sort: "popular", family, size: SHELF_COUNT }),
    findPerfume(TIMELINE_PERFUME.brand, TIMELINE_PERFUME.name, TIMELINE_PERFUME.concentration),
    getViewer(session),
    session ? getMyRecommendations(session, RECOMMEND_COUNT) : null,
  ]);
  const stages = example
    ? [example.notes.top, example.notes.middle, example.notes.base].map((notes, i) => ({ ...TIMELINE[i], notes }))
    : null;
  const tabs = [{ code: undefined, label: "전체" }, ...MAIN_FAMILIES];

  return (
    <div data-bleed>
      {/* 모바일은 영상과 같은 375:540 비율, PC는 높이 720px(넓어지면 폭의 절반으로 커져 1440px와 같은 비율). 사진과 영상 모두 가운데 기준 */}
      <section className="relative aspect-[375/540] bg-muted md:aspect-auto md:h-[max(720px,calc(var(--page-w)/2))]">
        <HeroMedia alt="무화과 잎과 라벤더 곁에 놓인 향수병" />
        {/* 버튼 두 개를 같은 크기로 나란히 (휴대폰은 위아래로 같은 폭). 취향 테스트 결과가 있으면 내 유형을 보러, 없으면 테스트하러 */}
        <div className="absolute bottom-[34px] left-1/2 grid w-[240px] -translate-x-1/2 gap-3 sm:w-max sm:grid-cols-2 md:bottom-[52px]">
          <Link href={viewer.tested ? "/me" : "/taste"} className={buttonVariants()}>
            {viewer.tested ? "내 향 유형 보기" : "취향 테스트 시작하기"}
          </Link>
          <Link href="/consult" className={buttonVariants()}>
            향 상담하기
          </Link>
        </div>
      </section>

      <section className={cn(sectionY, "px-[22px] text-center sm:px-6")}>
        <h1 className={title}>향을 몰라도, 나에게 맞는 향은 있어요</h1>
        {/* PC는 두 줄 (첫 문장 / 둘째 문장), 휴대폰은 폭에 맞춰 고르게 */}
        <p className={cn(lead, "text-balance md:max-w-none")}>
          질문&nbsp;10개로 내 향 유형을 알아보거나, 떠오르는 느낌을 한 줄로 적어 보세요.
          <br className="hidden md:block" /> 어울리는 향수를 찾아 드려요.
        </p>
      </section>

      {/* 나를 위한 추천: 로그인 안 했으면 없음, 테스트 전이면 테스트 권하기, 테스트 후면 추천 줄 */}
      {viewer.tested ? (
        <MyRecommendations limit={RECOMMEND_COUNT} shelf initial={recommendations} />
      ) : viewer.loggedIn ? (
        <section aria-labelledby="recommend-title" className="bg-muted px-[22px] pt-[56px] text-center sm:pt-[84px]">
          <h2 id="recommend-title" className={title}>나를 위한 추천</h2>
          <p className={cn(lead, "mb-7")}>질문 10개에 답하면 내 취향에 맞는 향수를 골라 드려요.</p>
          <Link href="/taste" className={buttonVariants()}>
            취향 테스트 시작하기
          </Link>
        </section>
      ) : null}

      <section id="shelf" aria-labelledby="shelf-title" className={cn(sectionY, "scroll-mt-4 overflow-hidden bg-muted pl-[18px] sm:pl-11")}>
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
        {/* key: 계열 탭을 바꾸면 맨 앞부터 */}
        <ScrollRow key={family ?? "all"} className={perfumeRow}>
          {popular.content.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="home" position={i + 1} sizes={perfumeRowSizes} />
          ))}
        </ScrollRow>
      </section>

      <div className="hidden h-[84px] md:block" />

      {example && stages && (
        <ScentTimeline stages={stages} perfumeHref={perfumeHref(example.id)} perfumeName={example.nameKo ?? example.name} />
      )}

      {/* "향은 시간에 따라 변해요"가 마지막 섹션: 바닥글과의 여백을 위쪽(지금 많이 찾는 향수와의 여백)과 같게 */}
      <div className="hidden h-[84px] md:block" />
    </div>
  );
}
