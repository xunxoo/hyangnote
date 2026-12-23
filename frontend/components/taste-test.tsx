"use client";

import Image from "next/image";
import Link from "next/link";
import { type ReactNode, useEffect, useState } from "react";
import { HeroMedia } from "@/components/hero-video";
import { PerfumeCard, perfumeGrid, perfumeGrid4 } from "@/components/perfume-card";
import { RecommendationFeedback } from "@/components/recommendation-feedback";
import { Button, buttonVariants } from "@/components/ui/button";
import { cn, pageBox } from "@/lib/utils";
import type { TasteQuestion, TasteType } from "@/lib/api";
import { getPreferredGender, PREFERRED_GENDERS, savePreferredGender, type PreferredGender } from "@/lib/preferred-gender";
import { postTasteResult, rememberAnswers, type TasteResult } from "@/lib/taste";
import { shareLink } from "@/lib/share";
import { typeLook } from "@/lib/type-look";

// 결과 화면의 대표 향수 수 (한 줄 4칸에 맞춘다)
const REPRESENTATIVE_COUNT = 4;
const RECOMMEND_COUNT = 8; // 나를 위한 추천 향수 (두 줄)

// 0부터는 취향 질문 번호
const START = -2;
const GENDER = -1; // "어떤 향수를 찾으세요?" 유형 계산에는 넣지 않고 대표 향수와 추천 향수에만 쓴다
const GENDER_QUESTION = { text: "어떤 향수를 찾으세요?", answers: PREFERRED_GENDERS.map((g) => ({ id: g.code as string, text: g.label })) };

// 취향 테스트: 시작 화면 → 찾는 향수 → 질문 하나씩(진행 막대, 이전으로) → 결과.
export function TasteTest({ questions }: { questions: TasteQuestion[] }) {
  const [step, setStep] = useState(START);
  const [back, setBack] = useState(false); // 이전으로 넘겼는지 (카드가 들어오는 방향)
  const [gender, setGender] = useState<PreferredGender>(); // 전에 고른 값이 있으면 표시해 둔다
  const [answers, setAnswers] = useState<string[]>([]);
  const [result, setResult] = useState<TasteResult | null>(null);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // 질문이 바뀌거나 결과가 나오면 맨 위부터 보이게 (휴대폰에서 "질문 시작하기"를 누른 자리에 스크롤이 남지 않게)
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [step, result]);

  useEffect(() => {
    getPreferredGender().then((g) => setGender((now) => now ?? g));
  }, []);

  function chooseGender(code: string) {
    const next = code as PreferredGender;
    setGender(next);
    savePreferredGender(next).catch(() => {}); // 저장하지 못해도 이번 결과에는 쓴다
    setBack(false);
    setStep(0);
  }

  async function choose(answerId: string) {
    const next = [...answers.slice(0, step), answerId];
    setAnswers(next);
    if (step < questions.length - 1) {
      setBack(false);
      setStep(step + 1);
      return;
    }
    setSending(true);
    setError(null);
    try {
      const r = await postTasteResult(next, gender);
      if (!r.saved) rememberAnswers(r.answers);
      setResult(r);
    } catch {
      setError("결과를 불러오지 못했어요. 다시 시도해 주세요.");
    } finally {
      setSending(false);
    }
  }

  function restart() {
    setResult(null);
    setAnswers([]);
    setStep(START);
  }

  if (result) return <TasteResultView result={result} onRestart={restart} />;

  if (step === START) {
    return (
      // 메인과 같은 영상과 사진을 화면 끝까지. PC(1024px 이상)는 왼쪽 벽 위에 글을 왼쪽 정렬로, 그보다 좁으면 영상 아래에 가운데 정렬로.
      // PC 높이는 780px. 화면이 아주 넓으면(1950px 넘게) 폭의 40%로 늘려 병뚜껑과 오렌지 껍질이 잘리지 않게 한다 (폭은 --page-w, 2560px까지).
      <section data-bleed className="relative lg:h-[max(780px,calc(var(--page-w)*0.4))]">
        <div className="relative aspect-[375/540] bg-muted md:aspect-video lg:absolute lg:inset-0 lg:aspect-auto">
          <HeroMedia alt="무화과 잎과 라벤더 곁에 놓인 향수병" position="lg:object-[center_48%]" />
        </div>
        <div className="px-[22px] pt-11 pb-[60px] text-center lg:absolute lg:top-1/2 lg:left-[9%] lg:w-[min(640px,40%)] lg:-translate-y-1/2 lg:p-0 lg:text-left">
          <h1 className="text-[28px] sm:text-[38px] lg:text-[clamp(44px,3.2vw,60px)]">나에게 맞는 향 찾기</h1>
          <p className="mx-auto mt-4 max-w-[24em] font-light text-muted-foreground sm:text-[17px] lg:mx-0 lg:text-[19px] lg:text-foreground">
            향수를 몰라도 괜찮아요. 질문 {questions.length}개에 답하면 나에게 맞는 향 유형과 향수를 알려 드려요.
          </p>
          <Button className="mt-7" onClick={() => setStep(GENDER)}>
            질문 시작하기
          </Button>
        </div>
      </section>
    );
  }

  const asking = step === GENDER; // 찾는 향수를 묻는 중
  const q = asking ? GENDER_QUESTION : questions[step];
  const chosen = asking ? gender : answers[step];
  // 사진 없이 질문만: 어떤 답도 미리 떠올리게 하지 않는다. 진행은 검은 가는 선이 늘어나는 것으로.
  return (
    // 넘어 들어오는 질문이 화면 밖으로 나간 만큼은 잘라 가로로 넘치지 않게 한다 (여백까지 넓혀 키보드 테두리는 잘리지 않게)
    <div className="-mx-[18px] overflow-x-clip px-[18px]">
      <div className="mx-auto max-w-xl">
        <div
          role="progressbar"
          aria-label="답한 질문"
          aria-valuemin={0}
          aria-valuemax={questions.length}
          aria-valuenow={Math.max(step, 0)}
          className="h-px bg-border"
        >
          <div
            className="h-px origin-left bg-foreground transition-[scale] duration-300 ease-(--ease-out) motion-reduce:transition-none"
            style={{ scale: `${Math.max(step, 0) / questions.length} 1` }}
          />
        </div>
        <p className="mt-3 text-center text-sm text-muted-foreground tabular-nums">
          {asking ? "추천 향수를 고를 때만 써요" : `질문 ${step + 1} / ${questions.length}`}
        </p>

        {/* 질문이 바뀔 때마다 새 질문이 넘어 들어온다 (이전으로는 반대 방향) */}
        <div
          key={step}
          className={cn("mt-10 space-y-8 motion-reduce:animate-none", back ? "animate-card-prev" : "animate-card-next")}
        >
          <h2 className="text-center text-[28px] sm:text-[38px]">{q.text}</h2>

          <div className="space-y-3">
            {q.answers.map((a) => (
              <button
                key={a.id}
                type="button"
                disabled={sending}
                aria-pressed={chosen === a.id}
                onClick={() => (asking ? chooseGender : choose)(a.id)}
                className="min-h-14 w-full border border-border bg-white px-5 py-4 text-left transition-colors duration-200 hover:border-foreground active:bg-foreground active:text-white aria-pressed:border-foreground disabled:opacity-50 motion-reduce:transition-none sm:text-[17px]"
              >
                {a.text}
              </button>
            ))}
          </div>

          {error && (
            <p role="alert" className="text-sm text-destructive">
              {error}
            </p>
          )}
          {sending && <p className="text-sm text-muted-foreground">결과를 계산하는 중…</p>}

          <Button
            variant="link"
            disabled={sending}
            onClick={() => {
              setBack(true);
              setStep(step - 1);
            }}
          >
            {asking ? "처음으로" : "이전으로"}
          </Button>
        </div>
      </div>
    </div>
  );
}

function TasteResultView({ result, onRestart }: { result: TasteResult; onRestart: () => void }) {
  const [notice, setNotice] = useState("");
  const { type } = result;
  const recommended = result.recommendations.slice(0, RECOMMEND_COUNT);

  async function share() {
    setNotice("");
    // 공유 주소에는 유형 id만 넣는다 (답이나 회원 정보는 넣지 않는다)
    const done = await shareLink(`${type.name} | 향노트`, `${window.location.origin}/taste/types/${type.id}`);
    if (done === "copied") setNotice("링크를 복사했어요");
    if (done === "failed") setNotice("공유하지 못했어요. 잠시 뒤 다시 눌러 주세요.");
  }

  return (
    <div data-bleed>
      <TypeHero type={type} lead="나의 향 취향은">
        {result.saved ? (
          <p className="text-white/85">내 결과로 저장했어요</p>
        ) : (
          <Link href="/login" className={buttonVariants()}>
            로그인하고 결과 저장하기
          </Link>
        )}
        <div className="flex gap-4">
          <Button variant="link" onClick={share}>
            공유하기
          </Button>
          <Button variant="link" onClick={onRestart}>
            다시 하기
          </Button>
          <Link href="/consult" className={buttonVariants({ variant: "link" })}>
            말로 더 찾아보기
          </Link>
        </div>
        <p aria-live="polite" className="basis-full text-sm text-white/85 empty:hidden">
          {notice}
        </p>
      </TypeHero>

      <div className={cn(pageBox, "space-y-[60px] sm:space-y-[104px]")}>
        <section className="space-y-10">
          <h2 className="text-center text-[28px] sm:text-[38px]">이 유형의 대표 향수</h2>
          <div className={perfumeGrid4}>
            {type.representatives.slice(0, REPRESENTATIVE_COUNT).map((p, i) => (
              <PerfumeCard key={p.id} perfume={p} from="taste" position={i + 1} />
            ))}
          </div>
        </section>

        <section className="space-y-10">
          <div className="text-center">
            <h2 className="text-[28px] sm:text-[38px]">나를 위한 추천 향수</h2>
            <p className="mt-3 font-light text-muted-foreground">유형이 아니라 내 답 전체와 가장 가까운 향수예요.</p>
          </div>
          <div className={perfumeGrid}>
            {recommended.map((p, i) => (
              <PerfumeCard key={p.id} perfume={p} from="taste" position={Math.min(REPRESENTATIVE_COUNT, type.representatives.length) + i + 1} />
            ))}
          </div>
          {recommended.length > 0 && (
            <RecommendationFeedback shown={{ feature: "TASTE", typeId: type.id, perfumeIds: recommended.map((p) => p.id) }} />
          )}
        </section>
      </div>
    </div>
  );
}

// 유형 소개 머리 (결과 화면과 공유용 유형 페이지가 함께 쓴다). 바탕은 사진 아래 어두운 색(#24201D), 글은 흰색.
// PC(1024px 이상): 유형 사진을 전체에 깔고 글은 왼쪽. 글 뒤쪽만 살짝 어둡게. 높이 680px, 넓어지면 1440px 때 비율 그대로 커진다 (납작해지지 않게).
// 그보다 좁으면 위에 사진, 아래 어두운 바탕에 가운데 정렬. 사진 아래쪽이 바탕색으로 이어진다.
// 처음 뜰 때 한 번만 사진이 1.05배에서 제자리로(1.2초), 글이 나타난다(0.6초). 움직임 줄이기에서는 바로 보인다.
export function TypeHero({ type, lead, children }: { type: TasteType; lead: string; children?: ReactNode }) {
  const look = typeLook(type.id);
  return (
    <section className="relative overflow-hidden bg-[#24201D] text-white lg:h-[max(680px,calc(var(--page-w)*17/36))]">
      <div className="relative aspect-[5/4] overflow-hidden sm:aspect-[16/9] lg:absolute lg:inset-0 lg:aspect-auto">
        <Image
          src={look.image}
          alt=""
          fill
          priority
          quality={85}
          sizes="(min-width: 2560px) 2560px, 100vw"
          className="animate-photo-settle object-cover object-[78%_60%] motion-reduce:animate-none sm:object-[60%_65%] lg:object-[50%_70%]"
        />
        <div className="absolute inset-0 bg-[linear-gradient(180deg,transparent_60%,#24201D)] lg:bg-[linear-gradient(90deg,rgb(26_22_19/.55),rgb(26_22_19/.66)_22%,rgb(26_22_19/.5)_40%,transparent_64%)]" />
      </div>
      {/* 어두운 바탕 위라 밑줄 글씨와 키보드 테두리도 흰색. 흰 버튼은 그대로 (글씨는 버튼이 정한 검정) */}
      <div className="relative animate-fade-in px-[22px] pt-2 pb-[60px] text-center motion-reduce:animate-none lg:absolute lg:top-1/2 lg:left-[9%] lg:w-[min(600px,36%)] lg:-translate-y-1/2 lg:p-0 lg:text-left [&_:focus-visible]:outline-white">
        <p className="text-white/85">{lead}</p>
        <h1 className="mt-2 text-[clamp(28px,3.2vw,60px)] leading-[1.3]">{type.name}</h1>
        <p className="mx-auto mt-4 max-w-[24em] font-light text-balance text-white/85 sm:text-[17px] lg:mx-0 lg:text-[19px]">{type.description}</p>
        {look.notes.length > 0 && <p className="mt-6 font-heading text-[17px]">{look.notes.join(", ")}</p>}
        {children && <div className="mt-9 flex flex-wrap items-center justify-center gap-x-6 gap-y-3 lg:justify-start">{children}</div>}
      </div>
    </section>
  );
}
