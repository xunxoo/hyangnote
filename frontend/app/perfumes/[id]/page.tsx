import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Fragment } from "react";
import { LikeButton, OwnedButton } from "@/components/my-perfume-buttons";
import { NoteColumns, type NoteItem } from "@/components/note-columns";
import { PerfumeCard, perfumeGrid } from "@/components/perfume-card";
import { PerfumeImage } from "@/components/perfume-image";
import { buttonVariants } from "@/components/ui/button";
import { ViewRecorder } from "@/components/view-recorder";
import { getPerfume, getSimilar } from "@/lib/api";
import { NOT_FOUND } from "@/lib/metadata";
import { concentrationLabel, genderLabel, seasonLabel, sortSeasons, timeLabel } from "@/lib/labels";
import { noteImage } from "@/lib/note-images";
import { NOTE_STORIES } from "@/lib/note-stories";
import { feelWord, scentSummary } from "@/lib/scent-summary";

function Row({ label, values }: { label: string; values: string[] }) {
  return (
    <div className="flex gap-4 py-3.5">
      <dt className="w-20 shrink-0 text-muted-foreground">{label}</dt>
      <dd>
        {/* 줄은 쉼표 뒤에서만 바꾼다 ("허브 향이 / 나는"처럼 끊기지 않게) */}
        {values.map((v, i) => (
          <Fragment key={v}>
            {i > 0 && " "}
            <span className="whitespace-nowrap">{i < values.length - 1 ? `${v},` : v}</span>
          </Fragment>
        ))}
      </dd>
    </div>
  );
}

// 재료 사진은 lib/note-images.ts에서만 정한다 (화면 컴포넌트는 받은 src만 쓴다).
const noteItem = (name: string): NoteItem => ({ name, src: noteImage(name), story: NOTE_STORIES[name] });

// 카톡 같은 곳에 링크를 보냈을 때의 제목과 설명도 이 값이다 (그림은 layout의 기본 그림).
export async function generateMetadata({ params }: PageProps<"/perfumes/[id]">): Promise<Metadata> {
  const id = Number((await params).id);
  const perfume = Number.isInteger(id) && id > 0 ? await getPerfume(id) : null;
  if (!perfume) return NOT_FOUND;
  return {
    title: `${perfume.nameKo ?? perfume.name}, ${perfume.brandKo ?? perfume.brand}`,
    description: scentSummary(perfume).join(" ") || undefined,
  };
}

export default async function PerfumeDetailPage({ params }: PageProps<"/perfumes/[id]">) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id < 1) notFound();
  const [perfume, similar] = await Promise.all([getPerfume(id), getSimilar(id, 8)]);
  if (!perfume) notFound();

  const { notes } = perfume;
  const name = perfume.nameKo ?? perfume.name;
  // 시간 흐름: 뿌리자마자 → 중심 → 오래 남는 향. 단계 구분이 없는 노트는 따로 재료 줄로.
  const stages = [
    { label: "뿌린 직후", hint: "탑 노트", values: notes.top },
    { label: "30분 뒤", hint: "미들 노트", values: notes.middle },
    { label: "몇 시간 뒤", hint: "베이스 노트", values: notes.base },
  ].filter((s) => s.values.length > 0);
  // 재료, 느낌, 계절, 시간대로만 만든 소개 문장 (영어 원문 설명은 화면에 쓰지 않는다)
  const summary = scentSummary({ notes, character: perfume.character, seasons: perfume.seasons, timesOfDay: perfume.timesOfDay });
  // 정보 표: 계열, 종류, 성별, 계절, 시간대, 향 느낌. 값이 없는 줄은 뺀다.
  const facts = [
    { label: "계열", values: [...new Set([perfume.family, perfume.secondaryFamily])].filter((v): v is string => !!v) },
    { label: "종류", values: perfume.concentration ? [concentrationLabel(perfume.concentration)] : [] },
    { label: "성별", values: [genderLabel(perfume.gender)] },
    { label: "계절", values: sortSeasons(perfume.seasons).map(seasonLabel) },
    { label: "시간대", values: perfume.timesOfDay.map(timeLabel) },
    { label: "향 느낌", values: perfume.character.map(feelWord) }, // 향 상담 조건 칩과 같은 말 (예: 꽃향기가 나는)
  ].filter((f) => f.values.length > 0);

  return (
    <div className="space-y-[60px] sm:space-y-[104px]">
      <ViewRecorder perfumeId={perfume.id} />

      {/* 왼쪽 향수 사진, 오른쪽 이름과 정보 */}
      <section className="grid items-center gap-8 md:grid-cols-2 md:gap-16">
        <div className="relative -mx-[18px] sm:mx-0">
          <PerfumeImage
            name={name}
            familyCode={perfume.familyCode}
            notes={[...notes.top, ...notes.middle, ...notes.base, ...notes.unstaged]}
            sizes="(min-width: 1152px) 540px, (min-width: 768px) 50vw, 100vw"
            priority
          />
          <div className="absolute top-2 right-2 z-10 flex gap-1">
            <OwnedButton perfumeId={perfume.id} name={name} />
            <LikeButton perfumeId={perfume.id} name={name} className="relative" />
          </div>
        </div>
        <div className="text-center">
          <Link href={`/brands/${perfume.brandId}`} className="text-[17px] hover:underline hover:underline-offset-4">
            {perfume.brandKo ?? perfume.brand}
          </Link>
          <h1 className="mt-2 text-[28px] sm:text-[38px]">{name}</h1>
          {perfume.nameKo && <p className="mt-1 text-muted-foreground">{perfume.name}</p>}
          {summary.length > 0 && <p className="mx-auto mt-5 max-w-[26em] text-[17px] leading-[1.8] text-balance">{summary.join(" ")}</p>}
          {/* 출시 연도는 표 순서에 없어 이름 아래 작은 글로 남긴다 (있는 향수만) */}
          {perfume.releaseYear && <p className="mt-5 text-muted-foreground">{perfume.releaseYear}년 출시</p>}
          {facts.length > 0 && (
            <dl className="mx-auto mt-8 max-w-sm divide-y divide-border border-y border-border text-left">
              {facts.map((f) => (
                <Row key={f.label} label={f.label} values={f.values} />
              ))}
            </dl>
          )}
          {perfume.officialUrl && (
            <a href={perfume.officialUrl} target="_blank" rel="noopener noreferrer" className={`${buttonVariants()} mt-8`}>
              공식 사이트 보기<span className="sr-only"> (새 창)</span>
            </a>
          )}
        </div>
      </section>

      {(stages.length > 0 || notes.unstaged.length > 0) && (
        <section aria-labelledby="notes-title" className="text-center">
          <h2 id="notes-title" className="text-[28px] sm:text-[38px]">
            {stages.length > 0 ? "향은 이렇게 변해요" : "이런 재료가 들어 있어요"}
          </h2>
          <NoteColumns stages={stages.map((s) => ({ label: s.label, hint: s.hint, notes: s.values.map(noteItem) }))} unstaged={notes.unstaged.map(noteItem)} />
        </section>
      )}

      <section aria-labelledby="similar-title">
        <h2 id="similar-title" className="mb-10 text-center text-[28px] sm:text-[38px]">비슷한 향수</h2>
        {!similar || similar.length === 0 ? (
          <p className="text-center text-muted-foreground">비슷한 향수를 찾고 있어요. 잠시 뒤 다시 봐 주세요.</p>
        ) : (
          <div className={perfumeGrid}>
            {similar.map((s, i) => (
              <PerfumeCard key={s.id} perfume={s} from="similar" position={i + 1} firstNotes={s.overlapNotes}>
                <p className="mt-2 text-sm text-muted-foreground">{s.reason}</p>
              </PerfumeCard>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
