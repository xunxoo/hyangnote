import Link from "next/link";
import { notFound } from "next/navigation";
import { PerfumeCard, perfumeGrid4 } from "@/components/perfume-card";
import { TypeHero } from "@/components/taste-test";
import { buttonVariants } from "@/components/ui/button";
import { getTasteType } from "@/lib/api";
import { pageBox } from "@/lib/utils";

// 공유용 유형 소개. 주소에는 유형 id만 있고, 누가 테스트했는지는 담지 않는다.
export default async function TasteTypePage({ params }: PageProps<"/taste/types/[id]">) {
  const type = await getTasteType((await params).id);
  if (!type) notFound();

  return (
    <div data-bleed>
      <TypeHero type={type} lead="향노트 취향 테스트">
        <Link href="/taste" className={buttonVariants()}>
          나도 테스트하기
        </Link>
      </TypeHero>

      <section className={`${pageBox} space-y-10`}>
        <h2 className="text-center text-[28px] sm:text-[38px]">이 유형의 대표 향수</h2>
        <div className={perfumeGrid4}>
          {type.representatives.slice(0, 4).map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="taste" position={i + 1} />
          ))}
        </div>
      </section>
    </div>
  );
}
