import { cn } from "@/lib/utils";
import { familyColor } from "@/lib/labels";

// 향수 사진 자리. 사진을 붙이기 전까지 향 계열 색으로 채운다.
export function FamilySwatch({
  familyCode,
  family,
  className,
}: {
  familyCode: string | null;
  family: string | null;
  className?: string;
}) {
  return (
    <div
      className={cn("flex items-end rounded-lg p-3", className)}
      style={{ backgroundColor: familyColor(familyCode) }}
    >
      <span className="text-xs font-medium text-black/60">{family ?? "계열 정보 없음"}</span>
    </div>
  );
}
