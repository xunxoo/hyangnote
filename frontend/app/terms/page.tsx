import type { Metadata } from "next";
import Link from "next/link";
import { DraftNotice } from "@/components/draft-notice";
import { legalInfo } from "@/lib/legal";

const legal = legalInfo();

export const metadata: Metadata = { title: legal.draft ? "이용약관 (초안)" : "이용약관" };

export default function TermsPage() {
  return (
    <article className="mx-auto max-w-[36em] space-y-5 text-base font-light sm:text-[17px] [&_h2]:mt-12 [&_h2]:text-[22px] [&_li]:ml-5 [&_li]:list-disc [&_li+li]:mt-1.5 [&_ul]:space-y-0">
      <h1 className="pb-2 text-center text-[28px] sm:text-[38px]">이용약관</h1>
      {legal.draft && <DraftNotice />}

      <h2>1. 목적</h2>
      <p>이 약관은 향노트(이하 &quot;서비스&quot;)를 이용하는 조건과 절차를 정합니다.</p>

      <h2>2. 회원 가입과 로그인</h2>
      <ul>
        <li>회원 가입은 카카오 또는 구글 간편 로그인으로만 할 수 있습니다.</li>
        <li>처음 로그인하면 이 약관과 <Link href="/privacy" className="underline underline-offset-4">개인정보처리방침</Link>에 동의한 것으로 봅니다.</li>
      </ul>

      <h2>3. 서비스 내용</h2>
      <p>서비스는 향수 정보 검색과 비슷한 향수 추천을 제공합니다. 향수 정보는 공개 데이터(Scento, CC BY 4.0)를 바탕으로 하며, 정확성을 보장하지 않습니다.</p>

      <h2>4. 회원 탈퇴</h2>
      <p>회원은 언제든지 &quot;내 향노트&quot; 화면에서 탈퇴할 수 있고, 탈퇴하면 회원 정보는 즉시 삭제됩니다.</p>

      <h2>5. 서비스 변경과 중단</h2>
      <p>서비스는 운영상 필요에 따라 내용을 바꾸거나 중단할 수 있습니다.</p>

      <h2>6. 문의처</h2>
      <p>이메일: {legal.email}</p>

      <p className="text-muted-foreground">시행일: {legal.date}</p>
    </article>
  );
}
