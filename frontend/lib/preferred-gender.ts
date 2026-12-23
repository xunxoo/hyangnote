// 찾는 향수(여성용, 남성용, 상관없어요). 사람의 성별이 아니라 추천에서 어떤 향수를 볼지다. 브라우저에서만 쓴다.
// 로그인했으면 회원 정보에, 안 했으면 이 브라우저(localStorage)에만 둔다.
import { ApiError, getMe, send } from "./auth";

export type PreferredGender = "FEMALE" | "MALE" | "ANY";

export const PREFERRED_GENDERS: { code: PreferredGender; label: string }[] = [
  { code: "FEMALE", label: "여성용" },
  { code: "MALE", label: "남성용" },
  { code: "ANY", label: "상관없어요" },
];

const KEY = "hyangnote:preferred-gender";

/** 이 브라우저에 저장한 값. 없거나 저장 공간이 막혀 있으면 undefined */
export function browserPreferredGender(): PreferredGender | undefined {
  try {
    return PREFERRED_GENDERS.find((g) => g.code === localStorage.getItem(KEY))?.code;
  } catch {
    return undefined;
  }
}

/** 회원이 저장한 값, 없으면 이 브라우저의 값 */
export async function getPreferredGender(): Promise<PreferredGender | undefined> {
  const me = await getMe().catch(() => null);
  return me?.preferredGender ?? browserPreferredGender();
}

/** 로그인했으면 회원 정보에, 안 했으면 브라우저에 저장한다. */
export async function savePreferredGender(gender: PreferredGender) {
  try {
    await send("PUT", "/api/me/preferred-gender", { gender });
  } catch (e) {
    if (!(e instanceof ApiError && e.status === 401)) throw e;
    try {
      localStorage.setItem(KEY, gender);
    } catch {
      // 저장 공간이 막혀 있으면 이번 결과에만 쓴다
    }
  }
}

/** 로그인한 뒤 브라우저의 값을 회원 정보로 옮긴다. 회원 정보에 이미 값이 있으면 서버가 그대로 둔다. 옮겼으면 true */
export async function movePreferredGender(): Promise<boolean> {
  const gender = browserPreferredGender();
  if (!gender) return false;
  try {
    await send("PUT", "/api/me/preferred-gender", { gender, ifEmpty: true });
    localStorage.removeItem(KEY);
    return true;
  } catch {
    return false; // 다음에 화면을 열 때 다시 옮긴다
  }
}
