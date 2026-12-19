import Link from "next/link";
import { notFound } from "next/navigation";
import { PerfumeCard } from "@/components/perfume-card";
import { buttonVariants } from "@/components/ui/button";
import { getTasteType } from "@/lib/api";

// 공유용 유형 소개. 주소에는 유형 id만 있고, 누가 테스트했는지는 담지 않는다.
export default async function TasteTypePage({ params }: PageProps<"/taste/types/[id]">) {
  const type = await getTasteType((await params).id);
  if (!type) notFound();

  return (
    <div className="space-y-10">
      <section className="space-y-3 text-center">
        <p className="text-sm text-muted-foreground">향노트 취향 테스트</p>
        <h1 className="text-3xl font-bold text-primary">{type.name}</h1>
        <p className="text-muted-foreground">{type.description}</p>
        <Link href="/taste" className={buttonVariants({ size: "lg" })}>
          나도 테스트하기
        </Link>
      </section>

      <section className="space-y-4">
        <h2 className="text-xl font-semibold">이 유형의 대표 향수</h2>
        <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
          {type.representatives.map((p, i) => (
            <PerfumeCard key={p.id} perfume={p} from="taste" position={i + 1} />
          ))}
        </div>
      </section>
    </div>
  );
}
