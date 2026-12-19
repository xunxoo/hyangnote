import Link from "next/link";
import type { ReactNode } from "react";
import { FamilySwatch } from "@/components/family-swatch";

export function PerfumeCard({
  perfume,
  children,
}: {
  perfume: { id: number; brand: string; name: string; family: string | null; familyCode: string | null };
  children?: ReactNode; // 카드 아래에 붙일 내용 (예: 추천 이유)
}) {
  return (
    <Link href={`/perfumes/${perfume.id}`} className="group block">
      <FamilySwatch familyCode={perfume.familyCode} family={perfume.family} className="aspect-[4/3]" />
      <p className="mt-2 text-xs text-muted-foreground">{perfume.brand}</p>
      <p className="font-medium group-hover:underline">{perfume.name}</p>
      {children}
    </Link>
  );
}
