// 취향 유형마다 보이는 모습 (사진, 배경색, 어울리는 재료). 결과, 유형 소개, 내 향노트가 쓴다.
// 유형마다 결과·유형 소개 맨 위에 쓰는 사진(public/images/notes), 그 사진의 배경색, 어울리는 재료 세 개(노트 이름).
type TypeLook = { image: string; background: string; notes: [string, string, string] };
const TYPE_LOOKS: Record<string, TypeLook> = {
  citrusy: { image: "citrus", background: "#F3E9DC", notes: ["레몬", "베르가못", "만다린"] },
  herbal: { image: "herb", background: "#F3ECE1", notes: ["주니퍼", "라벤더", "베티버"] },
  woody: { image: "wood", background: "#F5ECE1", notes: ["샌달우드", "시더우드", "베티버"] },
  fruity: { image: "fruit", background: "#F0E8DD", notes: ["사과", "블랙커런트", "로즈"] },
  floral: { image: "rose", background: "#F4ECE0", notes: ["로즈", "아이리스", "재스민"] },
  creamy: { image: "flower", background: "#F0E8DE", notes: ["재스민", "네롤리", "머스크"] },
  sweet: { image: "vanilla", background: "#F2E9DD", notes: ["바닐라", "통카빈", "시나몬"] },
  spicy: { image: "spice", background: "#F7EEE4", notes: ["카다멈", "후추", "시나몬"] },
  resinous: { image: "candle", background: "#F0E9DE", notes: ["앰버", "오우드", "샌달우드"] },
};
// 모르는 유형은 감귤 사진 대신 중립적인 기본값: 메인 맨 위 사진과 mist 배경, 재료 없음.
export function typeLook(typeId: string) {
  const look = TYPE_LOOKS[typeId];
  return {
    image: `/images/notes/${look?.image ?? "hero-pc"}.jpg`,
    background: look?.background ?? "#F5F5F2",
    notes: look?.notes ?? [],
  };
}
export const typeImage = (typeId: string) => typeLook(typeId).image;
