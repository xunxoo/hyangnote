import Link from "next/link";
import type { ReactNode } from "react";
import { FamilySwatch } from "@/components/family-swatch";
import { LikeButton } from "@/components/my-perfume-buttons";
import { perfumeHref, type ViewSource } from "@/lib/api";

export function PerfumeCard({
  perfume,
  children,
  from,
  position,
}: {
  perfume: {
    id: number;
    brand: string;
    name: string;
    brandKo: string | null;
    nameKo: string | null;
    family: string | null;
    familyCode: string | null;
    brandId: number;
  };
  children?: ReactNode; // 카드 아래에 붙일 내용 (예: 추천 이유)
  from?: ViewSource; // 본 향수 기록용: 어디 목록에서 눌렀는지
  position?: number; // 그 목록에서 몇 번째인지 (1부터)
}) {
  // 한글 이름을 크게, 영어 이름을 작게. 한글 이름이 없으면 영어 이름만 크게.
  // 링크 안에 링크를 넣을 수 없어서, 향수 링크를 카드 전체에 덮고(after:inset-0) 브랜드 링크와 버튼만 그 위로 올린다.
  return (
    <div className="group relative">
      <FamilySwatch familyCode={perfume.familyCode} family={perfume.family} className="aspect-[4/3]" />
      <Link
        href={`/brands/${perfume.brandId}`}
        className="relative z-10 mt-2 inline-block text-xs text-muted-foreground hover:text-foreground hover:underline"
      >
        {perfume.brandKo ?? perfume.brand}
      </Link>
      <p className="font-medium group-hover:underline">
        <Link href={perfumeHref(perfume.id, from, position)} className="after:absolute after:inset-0">
          {perfume.nameKo ?? perfume.name}
        </Link>
      </p>
      {perfume.nameKo && (
        <p className="text-xs text-muted-foreground">
          {perfume.brand} · {perfume.name}
        </p>
      )}
      {children}
      <LikeButton perfumeId={perfume.id} className="mt-1" />
    </div>
  );
}
