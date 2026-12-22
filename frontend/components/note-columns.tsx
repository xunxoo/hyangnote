"use client";

import Image from "next/image";
import { useState } from "react";
import { Button } from "@/components/ui/button";

// 재료 하나. src(재료 사진)는 서버에서 lib/note-images.ts로만 정해서 넘긴다. 없으면 null.
export type NoteItem = { name: string; src: string | null; story?: string };
export type NoteStage = { label: string; hint: string; notes: NoteItem[] };

const STAGE_LIMIT = 3; // 처음에 칸마다 보이는 재료 수
const UNSTAGED_LIMIT = 6; // 단계가 없는 향수는 한 목록에서

// 사진 있는 재료 먼저, 사진 없는 재료는 그 아래 (각각 원래 순서 그대로). 처음 보이는 재료는 이 순서의 앞쪽이라 펼쳐도 자리가 그대로다.
const photoFirst = (notes: NoteItem[]) => [...notes.filter((n) => n.src), ...notes.filter((n) => !n.src)];

// 상세의 재료: 칸마다 앞의 몇 개만 보이고, 숨긴 재료가 있으면 버튼 하나로 모든 칸을 한꺼번에 펼친다 (애니메이션 없음).
// 숨긴 재료도 HTML에는 들어 있고 hidden으로만 가린다 (검색엔진이 읽을 수 있게).
export function NoteColumns({ stages, unstaged }: { stages: NoteStage[]; unstaged: NoteItem[] }) {
  const [open, setOpen] = useState(false);
  const total = stages.reduce((sum, s) => sum + s.notes.length, 0) + unstaged.length;
  const hidden =
    stages.reduce((sum, s) => sum + Math.max(0, s.notes.length - STAGE_LIMIT), 0) + Math.max(0, unstaged.length - UNSTAGED_LIMIT);

  return (
    <>
      {stages.length > 0 && (
        <ol id="note-list" className="mt-10 grid gap-12 text-left md:grid-cols-3 md:gap-8">
          {stages.map((s) => (
            <li key={s.label} className="border-t border-foreground pt-4">
              <p className="font-heading text-[19px]">{s.label}</p>
              <p className="text-sm text-muted-foreground">{s.hint}</p>
              <ul className="mt-5 space-y-4">
                {photoFirst(s.notes).map((n, i) => (
                  <NoteRow key={n.name} note={n} hidden={!open && i >= STAGE_LIMIT} />
                ))}
              </ul>
            </li>
          ))}
        </ol>
      )}
      {unstaged.length > 0 && (
        <ul id={stages.length > 0 ? undefined : "note-list"} className="mt-10 grid gap-4 text-left md:grid-cols-3 md:gap-x-8 md:gap-y-6">
          {photoFirst(unstaged).map((n, i) => (
            <NoteRow key={n.name} note={n} hidden={!open && i >= UNSTAGED_LIMIT} />
          ))}
        </ul>
      )}
      {hidden > 0 && (
        <div className="mt-10 flex justify-center">
          <Button aria-expanded={open} aria-controls="note-list" onClick={() => setOpen(!open)}>
            {open ? "접기" : `재료 ${total}개 모두 보기`}
          </Button>
        </div>
      )}
    </>
  );
}

// 재료 한 줄. 사진이 있으면 왼쪽에 사진(PC 88px, 휴대폰 72px), 없으면 이름과 설명만 조금 작게.
// 설명은 낱말 단위로 끊고(keep-all) 줄 길이를 고르게 해서 "향" 한 글자만 다음 줄로 떨어지지 않게 한다.
function NoteRow({ note, hidden }: { note: NoteItem; hidden: boolean }) {
  const story = note.story && <span className="mt-1 block break-keep text-balance text-muted-foreground">{note.story}</span>;
  if (!note.src) {
    return (
      <li hidden={hidden} className="text-[14px] leading-normal">
        <span className="block font-heading text-[16px] leading-snug">{note.name}</span>
        {story}
      </li>
    );
  }
  return (
    <li hidden={hidden} className="flex items-center gap-4 text-[15px] leading-normal">
      <span className="relative size-[72px] shrink-0 overflow-hidden md:size-[88px]">
        <Image src={note.src} alt="" fill quality={85} sizes="(min-width: 768px) 88px, 72px" className="object-cover" />
      </span>
      <span>
        <span className="block font-heading text-[18px] leading-snug">{note.name}</span>
        {story}
      </span>
    </li>
  );
}
