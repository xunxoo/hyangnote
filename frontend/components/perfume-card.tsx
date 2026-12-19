import Link from "next/link";
import type { ReactNode } from "react";
import { FamilySwatch } from "@/components/family-swatch";

export function PerfumeCard({
  perfume,
  children,
}: {
  perfume: {
    id: number;
    brand: string;
    name: string;
    brandKo: string | null;
    nameKo: string | null;
    family: string | null;
    familyCode: string | null;
  };
  children?: ReactNode; // 카드 아래에 붙일 내용 (예: 추천 이유)
}) {
  // 한글 이름을 크게, 영어 이름을 작게. 한글 이름이 없으면 영어 이름만 크게.
  return (
    <Link href={`/perfumes/${perfume.id}`} className="group block">
      <FamilySwatch familyCode={perfume.familyCode} family={perfume.family} className="aspect-[4/3]" />
      <p className="mt-2 text-xs text-muted-foreground">{perfume.brandKo ?? perfume.brand}</p>
      <p className="font-medium group-hover:underline">{perfume.nameKo ?? perfume.name}</p>
      {perfume.nameKo && (
        <p className="text-xs text-muted-foreground">
          {perfume.brand} · {perfume.name}
        </p>
      )}
      {children}
    </Link>
  );
}
