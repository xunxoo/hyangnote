import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { PerfumeCard, perfumeGrid4 } from "@/components/perfume-card";
import { TypeHero } from "@/components/taste-test";
import { buttonVariants } from "@/components/ui/button";
import { getTasteType } from "@/lib/api";
import { NOT_FOUND } from "@/lib/metadata";
import { typeShareImage } from "@/lib/type-look";
import { pageBox } from "@/lib/utils";

// 카톡 같은 곳에 링크를 보냈을 때 보이는 제목, 설명, 그림. openGraph는 layout의 것과 합쳐지지 않고 통째로 바뀐다.
export async function generateMetadata({ params }: PageProps<"/taste/types/[id]">): Promise<Metadata> {
  const type = await getTasteType((await params).id);
  if (!type) return NOT_FOUND;
  const title = `${type.name} | 향노트`;
  return {
    title: type.name,
    description: type.description,
    openGraph: {
      type: "website",
      siteName: "향노트",
      locale: "ko_KR",
      title,
      description: type.description,
      url: `/taste/types/${type.id}`,
      images: [{ url: typeShareImage(type.id), width: 1200, height: 630, alt: type.name }],
    },
  };
}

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
