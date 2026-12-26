// 취향 유형마다 보이는 모습 (사진, 어울리는 재료). 결과, 유형 소개, 내 향노트가 쓴다.
// 사진은 public/images/types, 재료는 맨 위에 이름만 한 줄로 쓰는 노트 세 개.
type TypeLook = { image: string; notes: [string, string, string] };
const TYPE_LOOKS: Record<string, TypeLook> = {
  citrusy: { image: "citrus", notes: ["레몬", "베르가못", "만다린"] },
  herbal: { image: "herb", notes: ["주니퍼", "라벤더", "베티버"] },
  woody: { image: "wood", notes: ["샌달우드", "시더우드", "베티버"] },
  fruity: { image: "fruit", notes: ["사과", "블랙커런트", "로즈"] },
  floral: { image: "rose", notes: ["로즈", "아이리스", "재스민"] },
  creamy: { image: "flower", notes: ["재스민", "네롤리", "머스크"] },
  sweet: { image: "vanilla", notes: ["바닐라", "통카빈", "시나몬"] },
  spicy: { image: "spice", notes: ["카다멈", "후추", "시나몬"] },
  resinous: { image: "candle", notes: ["앰버", "오우드", "샌달우드"] },
};
export const TYPE_IDS = Object.keys(TYPE_LOOKS);
// 모르는 유형은 감귤 사진 대신 중립적인 기본값: 메인 맨 위 사진, 재료 없음.
export function typeLook(typeId: string) {
  const look = TYPE_LOOKS[typeId];
  return {
    image: look ? `/images/types/${look.image}.jpg` : "/images/notes/hero-pc.jpg",
    notes: look?.notes ?? [],
  };
}
export const typeImage = (typeId: string) => typeLook(typeId).image;
/** 공유 그림 (1200x630, 유형 사진과 이름). 모르는 유형은 향노트 기본 그림. */
export const typeShareImage = (typeId: string) => `/images/og/${TYPE_LOOKS[typeId]?.image ?? "default"}.jpg`;
