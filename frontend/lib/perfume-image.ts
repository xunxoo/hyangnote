// 향수 사진 규칙. 규칙은 이 파일에만 두고, 화면은 모두 PerfumeImage 컴포넌트로 그린다.
// 같은 향수는 어디서나 같은 사진이 되도록 계열과 노트만으로 정한다 (랜덤 없음).
import { INGREDIENT_FEELS, isFamiliarNote, noteIngredient, originalIngredient } from "./note-images";

export type BottleShape = "square" | "round" | "slim" | "drop" | "fluted" | "wide";

// 우리 데이터의 향 계열(Scento 계열 이름) 14개 → 병 모양. 표에 없는 계열과 계열 없음은 square.
export const FAMILY_SHAPES: Record<string, BottleShape> = {
  "Wood & Root": "square", // 우디
  "Smoke & Leather": "square", // 레더 = 가죽
  "Oud Court": "square", // 오우드: 나무에서 나는 향이라 우디에 가장 가깝다
  "White Bloom": "round", // 화이트 플로럴
  "Petal Garden": "round", // 플로럴
  "Powder Veil": "round", // 파우더리
  "Sunlit Citrus": "slim", // 시트러스
  "Salt & Mineral": "slim", // 미네랄: 바다·물 향이라 아쿠아틱에 가장 가깝다
  "Green Leaf": "drop", // 그린
  "Orchard Fruit": "drop", // 프루티
  "Spice Route": "fluted", // 스파이시
  "Amber & Resin": "fluted", // 앰버
  "Velvet Sweet": "wide", // 구르망
  "Skin Musk": "wide", // 머스크
};

// 첫 번째 사진 재료 → 액체 색. 처음부터 표에 있던 노트(originalIngredient)만 보고, 새로 사진이 생긴 노트는 건너뛴다
// (새 노트가 장미·오렌지 같은 기존 사진을 써도 색은 바뀌지 않게). 없으면 gold.
// 단 첫 번째가 bergamot이면(시트러스 향수에 아주 흔해 green이 너무 많아진다) 두 번째 사진 재료의 색. bergamot뿐일 때만 green.
const LIQUID_COLORS: Record<string, string> = {
  cedar: "wood", sandalwood: "wood", vetiver: "wood", patchouli: "wood", tonka: "wood",
  amber: "amber", oud: "amber",
  vanilla: "gold",
  bergamot: "green", apple: "green", cardamom: "green",
  lemon: "yellow",
  mandarin: "orange", orange: "orange", cinnamon: "orange",
  saffron: "coral", grapefruit: "coral", "pink-pepper": "coral",
  rose: "rose",
  lavender: "violet", iris: "violet", blackcurrant: "violet",
  juniper: "clear", jasmine: "clear", "orange-blossom": "clear", musk: "clear", "black-pepper": "clear",
};

type CardNote = { name: string; src: string | null }; // src: 재료 사진 (images/ingredients), 없으면 null

export type PerfumeLook = {
  bottle: string; // 병 사진 (모양은 계열, 액체 색은 첫 번째 재료)
  notes: CardNote[]; // 카드 아래 재료 세 개까지
};

/**
 * notes: 그 향수의 노트 이름 (탑 → 미들 → 베이스 순).
 * 카드 재료: 사진이 있는 재료 세 개까지 (같은 재료의 다른 이름은 한 번만: 로즈와 터키쉬 로즈).
 * 익숙한 재료(isFamiliarNote)를 노트 순서대로 먼저 고르고, 세 개가 안 될 때만 나머지로 채운다 (부쿠 같은 낯선 재료가 앞에 오지 않게).
 * 세 개가 안 되면 있는 만큼만. 사진 있는 재료가 하나도 없으면 앞의 노트 세 개를 이름만(src null).
 * 병의 액체 색은 색이 정해진 첫 번째 재료로 정하고(그게 bergamot이면 두 번째), 없으면 gold.
 * prefer: 향 상담의 찾는 향 느낌. 주면 그 느낌이 많이 겹치는 재료가 가장 먼저 (같으면 익숙한 것, 그다음 노트 순서). 병 사진은 그대로.
 * first: 비슷한 향수의 겹치는 노트. 이 노트들을 주어진 순서대로 가장 먼저 (이유 문장에 나온 이름 그대로), 나머지는 위 규칙으로 채운다.
 */
export function perfumeImage(
  familyCode: string | null | undefined,
  notes: string[],
  prefer: string[] = [],
  first: string[] = [],
): PerfumeLook {
  const all: (CardNote & { score: number; familiar: boolean; first: boolean })[] = [];
  const seen = new Set<string>();
  const firstHere = first.filter((n) => notes.includes(n));
  for (const name of [...firstHere, ...notes]) {
    const ingredient = noteIngredient(name);
    if (!ingredient || seen.has(ingredient)) continue;
    seen.add(ingredient);
    const score = (INGREDIENT_FEELS[ingredient] ?? []).filter((f) => prefer.includes(f)).length;
    all.push({ name, src: `/images/ingredients/${ingredient}.jpg`, score, familiar: isFamiliarNote(name), first: firstHere.includes(name) });
  }
  const photos = all
    // 안정 정렬이라 같으면 넣은 순서 그대로 (겹치는 노트 순서, 그다음 노트 순서)
    .sort((a, b) =>
      a.first || b.first ? Number(b.first) - Number(a.first) : b.score - a.score || Number(b.familiar) - Number(a.familiar),
    )
    .slice(0, 3)
    .map(({ name, src }) => ({ name, src }));
  const ingredients = [...new Set(notes.map(originalIngredient).filter((i) => i !== null))];
  const colorBy = ingredients[0] === "bergamot" && ingredients[1] ? ingredients[1] : ingredients[0];
  const shape = (familyCode && FAMILY_SHAPES[familyCode]) || "square";
  const color = (colorBy && LIQUID_COLORS[colorBy]) || "gold";
  return {
    bottle: `/images/perfumes/bottles/${shape}-${color}.jpg`,
    notes: photos.length > 0 ? photos : notes.slice(0, 3).map((name) => ({ name, src: null })),
  };
}

/** 재료 이름을 줄을 바꿔도 되는 곳에서 나눈다. 다섯 글자부터, 앞뒤로 두 글자 이상 남는 곳만 ("사이프러/스"가 되지 않게). */
export const breakable = (name: string) => name.split(/(?<=[^\s]{2})(?=[^\s]{2})(?:(?<=[^\s]{3})|(?=[^\s]{3}))/);
