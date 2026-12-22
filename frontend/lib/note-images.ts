// 노트 이름(DB) → 재료 이름(사진 파일 이름). images/ingredients/{재료}.jpg가 이 이름을 쓴다.
// 확실히 같은 재료만 잇는다: 앰버그리스·앰버우드, 사과꽃, 블랙커런트 잎, 라반딘, 레몬그라스, 만다린 잎, 로즈우드·포마로즈,
// 비터 오렌지·블러드 오렌지, 쓰촨 페퍼·레드 페퍼 같은 이웃 재료는 잇지 않는다.
// 네롤리는 오렌지 꽃에서 얻으므로 오렌지 꽃, 후추(Scento의 Pepper)는 향수에서 흔히 쓰는 흑후추로 본다.
const NOTE_INGREDIENTS: Record<string, string> = {
  앰버: "amber",
  사과: "apple",
  베르가못: "bergamot",
  블랙커런트: "blackcurrant",
  후추: "black-pepper",
  카다멈: "cardamom",
  시더우드: "cedar",
  시나몬: "cinnamon",
  자몽: "grapefruit",
  아이리스: "iris",
  재스민: "jasmine",
  "재스민 삼박": "jasmine",
  주니퍼: "juniper",
  라벤더: "lavender",
  레몬: "lemon",
  만다린: "mandarin",
  머스크: "musk",
  오렌지: "orange",
  "오렌지 플라워": "orange-blossom",
  네롤리: "orange-blossom",
  오우드: "oud",
  패출리: "patchouli",
  "핑크 페퍼": "pink-pepper",
  로즈: "rose",
  "터키쉬 로즈": "rose",
  "티 로즈": "rose",
  사프란: "saffron",
  샌달우드: "sandalwood",
  통카빈: "tonka",
  바닐라: "vanilla",
  베티버: "vetiver",
};

/** 노트의 재료 이름. 사진이 없는 노트면 null. */
export function noteIngredient(note: string): string | null {
  return NOTE_INGREDIENTS[note] ?? null;
}

/** 상세 화면 등에서 재료 하나를 보여줄 때 쓰는 정사각형 사진. */
export function noteImage(note: string): string | null {
  const ingredient = noteIngredient(note);
  return ingredient ? `/images/ingredients/${ingredient}.jpg` : null;
}
