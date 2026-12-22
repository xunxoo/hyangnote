import INGREDIENT_FEELS_MORE from "./ingredient-feels.json";
import NOTE_PHOTOS from "./note-photos.json";

// 노트 이름(DB) → 재료 이름(사진 파일 이름). images/ingredients/{재료}.jpg가 이 이름을 쓴다.
// 처음 27장은 아래 표, 나머지는 note-photos.json(노트 299개 → 사진, common: 흔히 아는 재료인지). 감과 히아신스는 사진이 없다.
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

// 재료(사진) → 향 느낌. analysis/retag/note_feel_rules.csv에서 그 노트의 값을 옮겼다 (오렌지 꽃은 floral).
// 향 상담 카드에서 찾는 향과 맞는 재료를 먼저 보일 때 쓴다. 나머지 사진은 ingredient-feels.json
// (같은 파일을 쓰는 노트 중 우리 데이터에 가장 많이 나오는 노트의 값).
export const INGREDIENT_FEELS: Record<string, string[]> = {
  ...INGREDIENT_FEELS_MORE,
  amber: ["amber", "warm"], apple: ["fruity"], bergamot: ["citrusy", "fresh"], blackcurrant: ["fruity"],
  "black-pepper": ["spicy"], cardamom: ["spicy", "fresh"], cedar: ["woody"], cinnamon: ["spicy", "warm"],
  grapefruit: ["citrusy", "fresh"], iris: ["powdery"], jasmine: ["floral"], juniper: ["herbal", "green"],
  lavender: ["herbal"], lemon: ["citrusy", "fresh"], mandarin: ["citrusy", "fresh"], musk: ["musky"],
  orange: ["citrusy", "fresh"], "orange-blossom": ["floral"], oud: ["woody", "resinous"], patchouli: ["earthy", "woody"],
  "pink-pepper": ["spicy", "fresh"], rose: ["floral"], saffron: ["spicy", "warm"], sandalwood: ["woody", "creamy"],
  tonka: ["sweet", "warm"], vanilla: ["sweet", "warm"], vetiver: ["earthy", "woody"],
};

const PHOTOS: Record<string, { file: string; common: boolean }> = NOTE_PHOTOS;

/** 노트의 재료 이름. 사진이 없는 노트면 null. */
export function noteIngredient(note: string): string | null {
  return NOTE_INGREDIENTS[note] ?? PHOTOS[note]?.file ?? null;
}

/** 처음 27장 표에 있는 노트의 재료 (병 액체 색은 이것만 본다). 없으면 null. */
export const originalIngredient = (note: string): string | null => NOTE_INGREDIENTS[note] ?? null;

/** 카드에 먼저 고를 만한 익숙한 재료인지: 처음부터 사진이 있던 노트이거나 note-photos.json에서 common. */
export const isFamiliarNote = (note: string) => note in NOTE_INGREDIENTS || PHOTOS[note]?.common === true;

/** 상세 화면 등에서 재료 하나를 보여줄 때 쓰는 정사각형 사진. */
export function noteImage(note: string): string | null {
  const ingredient = noteIngredient(note);
  return ingredient ? `/images/ingredients/${ingredient}.jpg` : null;
}
