import Image from "next/image";
import { perfumeImage } from "@/lib/perfume-image";
import { cn } from "@/lib/utils";

// 향수 사진: 병 사진 한 장을 가운데 기준 1.12배로 보인다 (병이 틀에 알맞게 차도록). 규칙은 lib/perfume-image.ts에만 있다.
// 실제 제품 사진이 아니라서 alt에 그렇게 적는다.
// 카드(group)에 마우스를 올리면 사진만 1.03배로 0.4초 동안 더 커진다. 틀(overflow-hidden)과 글자는 그대로.
export function PerfumeImage({
  name,
  familyCode,
  notes,
  sizes,
  priority,
  className,
}: {
  name: string;
  familyCode: string | null | undefined;
  notes: string[];
  sizes: string; // 화면에 그려지는 실제 폭
  priority?: boolean;
  className?: string;
}) {
  const { bottle } = perfumeImage(familyCode, notes);
  return (
    <div className={cn("relative aspect-[5/6] overflow-hidden bg-muted", className)}>
      <div className="absolute inset-0 transition-[scale] duration-400 ease-(--ease-out) group-hover:scale-[1.03] motion-reduce:transition-none motion-reduce:group-hover:scale-100">
        <Image
          src={bottle}
          alt={`${name}의 향을 표현한 이미지`}
          fill
          sizes={sizes}
          quality={85}
          priority={priority}
          className="scale-[1.12] object-cover"
        />
      </div>
    </div>
  );
}
