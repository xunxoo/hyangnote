import { expect, it } from "vitest";
import { legalInfo } from "./legal";

const full = { OPERATOR_NAME: "홍길동", CONTACT_EMAIL: "a@example.com", POLICY_DATE: "2027년 1월 1일" };

it("이름, 이메일, 시행일이 다 있으면 초안이 아니다", () => {
  expect(legalInfo(full)).toEqual({ draft: false, name: "홍길동", email: "a@example.com", date: "2027년 1월 1일" });
});

it.each(Object.keys(full))("%s가 없거나 비어 있으면 초안이고 채울 자리만 보여준다", (key) => {
  const draft = { draft: true, name: "[이름]", email: "[문의 이메일]", date: "[YYYY년 MM월 DD일]" };
  expect(legalInfo({ ...full, [key]: undefined })).toEqual(draft);
  expect(legalInfo({ ...full, [key]: " " })).toEqual(draft);
});
