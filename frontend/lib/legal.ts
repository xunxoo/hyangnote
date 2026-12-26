// 약관과 개인정보처리방침에 적을 운영자 이름, 문의 이메일, 시행일. 환경변수에서 읽는다 (저장소에 적지 않는다).
// 두 화면은 빌드할 때 그려지므로 빌드할 때 값이 있어야 한다.
// 셋 중 하나라도 없으면 초안으로 보고 셋 다 채울 자리만 보여준다.
export function legalInfo(env: Record<string, string | undefined> = process.env) {
  const name = env.OPERATOR_NAME?.trim();
  const email = env.CONTACT_EMAIL?.trim();
  const date = env.POLICY_DATE?.trim();
  return name && email && date
    ? { draft: false, name, email, date }
    : { draft: true, name: "[이름]", email: "[문의 이메일]", date: "[YYYY년 MM월 DD일]" };
}
