import Link from "next/link";
import { notFound } from "next/navigation";
import { FamilySwatch } from "@/components/family-swatch";
import { LikeButton } from "@/components/my-perfume-buttons";
import { PerfumeCard } from "@/components/perfume-card";
import { Badge } from "@/components/ui/badge";
import { ViewRecorder } from "@/components/view-recorder";
import { getPerfume, getSimilar } from "@/lib/api";
import { characterLabel, seasonLabel, sortSeasons, timeLabel } from "@/lib/labels";

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex gap-4 py-2">
      <dt className="w-20 shrink-0 text-sm text-muted-foreground">{label}</dt>
      <dd className="flex flex-wrap gap-1.5 text-sm">{children}</dd>
    </div>
  );
}

function Tags({ values }: { values: string[] }) {
  if (values.length === 0) return <span className="text-muted-foreground">정보 없음</span>;
  return values.map((v) => (
    <Badge key={v} variant="secondary" className="bg-white">
      {v}
    </Badge>
  ));
}

export default async function PerfumeDetailPage({ params }: PageProps<"/perfumes/[id]">) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id < 1) notFound();
  const [perfume, similar] = await Promise.all([getPerfume(id), getSimilar(id, 10)]);
  if (!perfume) notFound();

  const { notes } = perfume;
  const tiers = [
    { label: "탑", values: notes.top },
    { label: "미들", values: notes.middle },
    { label: "베이스", values: notes.base },
    { label: "", values: notes.unstaged }, // 공식 정보가 탑/미들/베이스를 나누지 않은 노트는 그냥 "노트"
  ].filter((t) => t.values.length > 0);
  const family = [perfume.family, perfume.secondaryFamily].filter(Boolean).join(" · ");

  return (
    <div className="space-y-12">
      <ViewRecorder perfumeId={perfume.id} />
      <section className="grid gap-8 sm:grid-cols-[2fr_3fr]">
        <FamilySwatch familyCode={perfume.familyCode} family={perfume.family} className="aspect-square" />
        <div className="space-y-4">
          <div>
            <Link href={`/brands/${perfume.brandId}`} className="text-muted-foreground hover:text-foreground hover:underline">
              {perfume.brandKo ?? perfume.brand}
              {perfume.brandKo && <span className="ml-2 text-sm">{perfume.brand}</span>}
            </Link>
            <h1 className="text-3xl font-bold">{perfume.nameKo ?? perfume.name}</h1>
            {perfume.nameKo && <p className="text-lg text-muted-foreground">{perfume.name}</p>}
            <p className="mt-1 text-sm text-muted-foreground">
              {[perfume.concentration, perfume.releaseYear && `${perfume.releaseYear}년`].filter(Boolean).join(" · ")}
            </p>
          </div>
          <LikeButton perfumeId={perfume.id} />
          <dl className="divide-y">
            <Row label="계열">{family || <span className="text-muted-foreground">정보 없음</span>}</Row>
            <Row label="계절">
              <Tags values={sortSeasons(perfume.seasons).map(seasonLabel)} />
            </Row>
            <Row label="시간대">
              <Tags values={perfume.timesOfDay.map(timeLabel)} />
            </Row>
            <Row label="향 느낌">
              <Tags values={perfume.character.map(characterLabel)} />
            </Row>
            {tiers.map((t) => (
              <Row key={t.label} label={t.label ? `${t.label} 노트` : "노트"}>
                <Tags values={t.values} />
              </Row>
            ))}
          </dl>
          {perfume.description && (
            // 설명은 Scento 원문(영어)
            <p lang="en" className="text-sm leading-relaxed text-muted-foreground">
              {perfume.description}
            </p>
          )}
        </div>
      </section>

      <section className="space-y-4">
        <h2 className="text-xl font-semibold">비슷한 향수</h2>
        {!similar || similar.length === 0 ? (
          <p className="text-muted-foreground">아직 추천을 계산하지 않았어요.</p>
        ) : (
          <div className="grid grid-cols-2 gap-6 sm:grid-cols-5">
            {similar.map((s, i) => (
              <PerfumeCard key={s.id} perfume={s} from="similar" position={i + 1}>
                <p className="mt-1 text-xs leading-snug text-muted-foreground">{s.reason}</p>
              </PerfumeCard>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
