import Image from "next/image";
import Link from "next/link";
import { Fragment, type ReactNode } from "react";
import { LikeButton } from "@/components/my-perfume-buttons";
import { PerfumeImage } from "@/components/perfume-image";
import { perfumeHref, type ViewSource } from "@/lib/api";
import { breakable, perfumeImage } from "@/lib/perfume-image";
import { cn } from "@/lib/utils";

// 카드의 사진, 이름, 브랜드, 향 느낌, 재료, 덧붙인 글은 같은 가로줄에서 시작 높이가 같다: 카드가 목록의 줄 6개를 같이 쓴다(subgrid).
// 이 줄들 사이에 틈이 생기지 않게 세로 간격은 gap 대신 카드 위 여백으로 두고, 첫 줄의 여백은 틀의 -mt로 없앤다.
const rowGap = "-mt-10 gap-y-0 [&>*]:mt-10";
// 향수 목록 틀 (향수 찾기, 내 향노트, 결과 등). 향수가 한 줄보다 적을 때만(:has로 셈) 칸 폭을 정해 auto-fit으로 채워
// 빈 칸이 접히고 가운데에 모인다. 한 줄 이상이면 예전 그대로 (마지막 줄은 왼쪽부터). 0.1px는 반올림으로 한 칸이 밀려나지 않게.
export const perfumeGrid =
  `${rowGap} grid grid-cols-2 justify-center gap-x-3 sm:grid-cols-3 sm:gap-x-[22px] lg:grid-cols-4 max-sm:[&:not(:has(>:nth-child(2)))]:grid-cols-[repeat(auto-fit,calc((100%_-_0.75rem)/2_-_0.1px))] sm:max-lg:[&:not(:has(>:nth-child(3)))]:grid-cols-[repeat(auto-fit,calc((100%_-_44px)/3_-_0.1px))] lg:[&:not(:has(>:nth-child(4)))]:grid-cols-[repeat(auto-fit,calc((100%_-_66px)/4_-_0.1px))]`;
// 대표 향수 4개: 640~1023px에서 3개 + 1개로 나뉘지 않게 2개씩 두 줄, 1024px부터 한 줄
export const perfumeGrid4 = `${rowGap} grid grid-cols-2 gap-x-3 sm:gap-x-[22px] lg:grid-cols-4`;
// 메인의 가로로 넘기는 한 줄과 그 카드 사진 폭.
// 카드가 적어 줄이 다 안 차면 가운데에 (넘치면 safe라서 왼쪽부터)
export const perfumeRow =
  "grid auto-cols-[214px] grid-flow-col gap-x-3 overflow-x-auto [justify-content:safe_center] pr-[18px] [scrollbar-width:none] sm:auto-cols-[292px] sm:gap-x-[22px] sm:pr-11";
export const perfumeRowSizes = "(min-width: 640px) 292px, 214px";

// 사진 위 오른쪽에 하트, 아래 가운데에 이름(명조), 브랜드, 재료 세 개.
// 재료는 작은 정사각형 사진과 이름. 폭(@container)이 좁으면 44px, 세 개가 58px로 들어가면 58px. 이름은 사진보다 조금 넓게 쓴다.
export function PerfumeCard({
  perfume,
  children,
  from,
  position,
  sizes = "(min-width: 1024px) 270px, (min-width: 640px) 33vw, 50vw",
  preferFeels,
  firstNotes,
  className,
}: {
  perfume: {
    id: number;
    brand: string;
    name: string;
    brandKo?: string | null;
    nameKo?: string | null;
    familyCode: string | null;
    brandId?: number;
    notes: string[]; // 향수 사진과 재료 글을 정하는 전체 노트
    feel?: string | null; // 향 느낌 한 줄 (목록 API). 키가 없으면(상담, 비슷한 향수) 줄을 두지 않는다
  };
  children?: ReactNode; // 카드 아래에 붙일 내용 (예: 추천 이유)
  from?: ViewSource; // 본 향수 기록용: 어디 목록에서 눌렀는지
  position?: number; // 그 목록에서 몇 번째인지 (1부터)
  sizes?: string; // 사진이 그려지는 실제 폭
  preferFeels?: string[]; // 향 상담: 이 향 느낌과 맞는 재료를 먼저 보인다
  firstNotes?: string[]; // 비슷한 향수: 두 향수에 겹치는 노트를 먼저 보인다 (이유 문장과 같은 재료)
  className?: string;
}) {
  const name = perfume.nameKo ?? perfume.name;
  const brand = perfume.brandKo ?? perfume.brand;
  const { notes } = perfumeImage(perfume.familyCode, perfume.notes, preferFeels, firstNotes); // 사진 있는 재료부터 세 개까지
  // 링크 안에 링크를 넣을 수 없어서, 향수 링크를 카드 전체에 덮고(after:inset-0) 브랜드 링크와 하트만 그 위로 올린다.
  return (
    <article className={cn("group relative row-span-6 grid grid-cols-1 grid-rows-subgrid text-center", className)}>
      <div className="relative">
        <PerfumeImage name={name} familyCode={perfume.familyCode} notes={perfume.notes} sizes={sizes} />
        <LikeButton perfumeId={perfume.id} name={name} className="absolute top-1 right-1" />
      </div>
      <h3 className="mt-2 text-[19px] sm:text-[22px]">
        <Link
          href={perfumeHref(perfume.id, from, position)}
          className="after:absolute after:inset-0 group-hover:underline group-hover:underline-offset-4"
        >
          {name}
        </Link>
      </h3>
      {perfume.brandId ? (
        <Link href={`/brands/${perfume.brandId}`} className="relative z-10 mt-2 justify-self-center text-sm hover:underline hover:underline-offset-4">
          {brand}
        </Link>
      ) : (
        <p className="mt-2 text-sm">{brand}</p>
      )}
      {/* 브랜드 아래 향 느낌 (좁으면 두 줄). 없어도 자리는 두어 옆 카드와 줄 순서를 맞춘다 */}
      {perfume.feel !== undefined && (
        <p className="mt-1 text-[13px] text-balance break-keep text-muted-foreground">{perfume.feel?.replace(/\.$/, "")}</p>
      )}
      {notes[0]?.src ? (
        <div data-notes className="@container mt-4">
          <ul className="flex justify-center">
            {notes.map((n) => (
              <li key={n.name} className="max-w-[66px] flex-1">
                <div className="relative mx-auto aspect-square w-11 bg-muted @min-[192px]:w-[58px]">
                  <Image src={n.src!} alt="" fill sizes="58px" quality={85} className="object-cover" />
                </div>
                <p className="mt-1 text-xs break-keep text-muted-foreground">
                  {breakable(n.name).map((part, i) => (
                    <Fragment key={i}>
                      {i > 0 && <wbr />}
                      {part}
                    </Fragment>
                  ))}
                </p>
              </li>
            ))}
          </ul>
        </div>
      ) : (
        notes.length > 0 && <p data-notes className="mt-3 text-sm text-muted-foreground">{notes.map((n) => n.name).join(", ")}</p>
      )}
      {children}
    </article>
  );
}
