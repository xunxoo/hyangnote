import type { Metadata } from "next";
import { DraftNotice } from "@/components/draft-notice";

export const metadata: Metadata = { title: "개인정보처리방침 (초안) | 향노트" };

// 초안: 서비스 운영자가 검토하고 고칠 것. [ ]로 표시한 곳은 채워야 하는 값.
export default function PrivacyPage() {
  return (
    <article className="mx-auto max-w-2xl space-y-6 text-sm leading-relaxed [&_h2]:mt-8 [&_h2]:text-base [&_h2]:font-semibold [&_li]:ml-5 [&_li]:list-disc">
      <h1 className="text-2xl font-bold">개인정보처리방침</h1>
      <DraftNotice />

      <p>향노트(이하 &quot;서비스&quot;)는 회원의 개인정보를 아래와 같이 처리합니다.</p>

      <h2>1. 받는 정보</h2>
      <p>카카오 또는 구글 간편 로그인을 할 때 아래 정보만 받습니다. 이메일, 전화번호, 프로필 사진 등은 받지 않습니다.</p>
      <ul>
        <li>로그인 서비스 이름 (카카오 또는 구글)</li>
        <li>로그인 서비스의 회원 번호</li>
        <li>닉네임 (카카오 닉네임 또는 구글 계정 이름)</li>
      </ul>
      <p>
        로그인한 상태로 취향 테스트를 하면 고른 답과 결과 유형을 저장합니다. 로그인하지 않고 테스트한 뒤 같은 창에서
        로그인하면 그 결과도 저장합니다.
      </p>
      <p>이 밖에 로그인 상태를 유지하기 위한 세션 쿠키와, 위조 요청을 막기 위한 보안 쿠키를 사용합니다.</p>

      <h2>2. 이용 목적</h2>
      <ul>
        <li>회원 식별과 로그인 상태 유지</li>
        <li>화면에 닉네임 표시</li>
        <li>내 취향 테스트 결과 보관</li>
      </ul>

      <h2>3. 보관 기간</h2>
      <p>회원 탈퇴 시 즉시 삭제합니다. 탈퇴할 때 카카오·구글 계정과 서비스의 연결도 함께 끊습니다.</p>

      <h2>4. 제3자 제공</h2>
      <p>회원의 개인정보를 제3자에게 제공하지 않습니다.</p>

      <h2>5. 회원의 권리</h2>
      <p>회원은 언제든지 &quot;내 정보&quot; 화면에서 자신의 정보를 확인하고 회원 탈퇴를 할 수 있습니다.</p>

      <h2>6. 문의처</h2>
      <ul>
        <li>개인정보 보호 책임자: [이름]</li>
        <li>이메일: [문의 이메일]</li>
      </ul>

      <p className="text-muted-foreground">시행일: [YYYY년 MM월 DD일]</p>
    </article>
  );
}
