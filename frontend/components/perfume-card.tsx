import Image from "next/image";
import Link from "next/link";
import type { ReactNode } from "react";
import { LikeButton } from "@/components/my-perfume-buttons";
import { PerfumeImage } from "@/components/perfume-image";
import { perfumeHref, type ViewSource } from "@/lib/api";
import { perfumeImage } from "@/lib/perfume-image";
import { cn } from "@/lib/utils";

// 향수 목록 틀 (향수 찾기, 내 향노트, 결과 등)
export const perfumeGrid = "grid grid-cols-2 gap-x-3 gap-y-10 sm:grid-cols-3 sm:gap-x-[22px] lg:grid-cols-4";
// 메인의 가로로 넘기는 한 줄과 그 카드 사진 폭. 그리드 칸이라 같은 줄 카드는 가장 긴 카드 높이로 맞춰진다.
export const perfumeRow =
  "grid auto-cols-[214px] grid-flow-col gap-3 overflow-x-auto pr-[18px] [scrollbar-width:none] sm:auto-cols-[292px] sm:gap-[22px] sm:pr-11";
export const perfumeRowSizes = "(min-width: 640px) 292px, 214px";

// 사진 위 오른쪽에 하트, 아래 가운데에 이름(명조), 브랜드, 재료 세 개.
// 재료는 작은 정사각형 사진과 이름. 카드 폭(@container)이 좁으면 44px, 세 개가 58px로 들어가면 58px.
export function PerfumeCard({
  perfume,
  children,
  from,
  position,
  sizes = "(min-width: 1024px) 270px, (min-width: 640px) 33vw, 50vw",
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
  };
  children?: ReactNode; // 카드 아래에 붙일 내용 (예: 추천 이유)
  from?: ViewSource; // 본 향수 기록용: 어디 목록에서 눌렀는지
  position?: number; // 그 목록에서 몇 번째인지 (1부터)
  sizes?: string; // 사진이 그려지는 실제 폭
  className?: string;
}) {
  const name = perfume.nameKo ?? perfume.name;
  const brand = perfume.brandKo ?? perfume.brand;
  const { notes } = perfumeImage(perfume.familyCode, perfume.notes); // 사진 있는 재료부터 세 개까지
  // 링크 안에 링크를 넣을 수 없어서, 향수 링크를 카드 전체에 덮고(after:inset-0) 브랜드 링크와 하트만 그 위로 올린다.
  return (
    <article className={cn("group @container relative text-center", className)}>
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
        <Link href={`/brands/${perfume.brandId}`} className="relative z-10 mt-2 inline-block text-sm hover:underline hover:underline-offset-4">
          {brand}
        </Link>
      ) : (
        <p className="mt-2 text-sm">{brand}</p>
      )}
      {notes[0]?.src ? (
        <ul className="mt-4 flex justify-center gap-2">
          {notes.map((n) => (
            <li key={n.name} className="w-11 @min-[192px]:w-[58px]">
              <div className="relative aspect-square bg-muted">
                <Image src={n.src!} alt="" fill sizes="58px" quality={85} className="object-cover" />
              </div>
              <p className="mt-1 text-xs break-keep text-muted-foreground">{n.name}</p>
            </li>
          ))}
        </ul>
      ) : (
        notes.length > 0 && <p className="mt-3 text-sm text-muted-foreground">{notes.map((n) => n.name).join(", ")}</p>
      )}
      {children}
    </article>
  );
}
