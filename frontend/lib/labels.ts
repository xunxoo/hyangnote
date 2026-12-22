// 화면에 보여줄 한글 이름과 계열 색.
// 계열 한글 이름은 백엔드 SimilarPerfumeService.FAMILY_KO와 같게 맞춘다 (필터 목록을 만들 때 필요).

export const FAMILIES: { code: string; label: string; color: string }[] = [
  { code: "White Bloom", label: "화이트 플로럴", color: "#EFE6D8" },
  { code: "Petal Garden", label: "플로럴", color: "#E9C9CC" },
  { code: "Spice Route", label: "스파이시", color: "#D9A47F" },
  { code: "Orchard Fruit", label: "프루티", color: "#E8B9A0" },
  { code: "Wood & Root", label: "우디", color: "#B59A7A" },
  { code: "Green Leaf", label: "그린", color: "#B5C4A1" },
  { code: "Velvet Sweet", label: "구르망", color: "#D8B89A" },
  { code: "Sunlit Citrus", label: "시트러스", color: "#EAD58C" },
  { code: "Powder Veil", label: "파우더리", color: "#DCCFE0" },
  { code: "Skin Musk", label: "머스크", color: "#E3D6CC" },
  { code: "Salt & Mineral", label: "미네랄", color: "#B9CBD3" },
  { code: "Amber & Resin", label: "앰버", color: "#C98F5A" },
  { code: "Smoke & Leather", label: "레더", color: "#8C7B6E" },
  { code: "Oud Court", label: "오우드", color: "#7E6450" },
];

export const SEASONS: { code: string; label: string }[] = [
  { code: "spring", label: "봄" },
  { code: "summer", label: "여름" },
  { code: "autumn", label: "가을" },
  { code: "winter", label: "겨울" },
];

const TIMES: Record<string, string> = { day: "낮", evening: "저녁", night: "밤" };

const CHARACTERS: Record<string, string> = {
  floral: "플로럴", creamy: "크리미", fresh: "프레시", citrusy: "시트러스", sweet: "달콤한",
  warm: "따뜻한", powdery: "파우더리", spicy: "스파이시", earthy: "흙내음", fruity: "프루티",
  woody: "우디", green: "그린", herbal: "허브", resinous: "레진", rich: "풍부한",
  musky: "머스키", amber: "앰버", salty: "짭짤한", smoky: "스모키", leathery: "레더", clean: "깨끗한",
};

// 모르는 값은 원래 영어 그대로 보여준다.
export const seasonLabel = (code: string) => SEASONS.find((s) => s.code === code)?.label ?? code;
// 데이터 순서와 상관없이 봄→겨울 순서로 (모르는 값은 뒤로)
export const sortSeasons = (codes: string[]) =>
  [...codes].sort((a, b) => rank(a) - rank(b));
const rank = (code: string) => {
  const i = SEASONS.findIndex((s) => s.code === code);
  return i < 0 ? SEASONS.length : i;
};
export const timeLabel = (code: string) => TIMES[code] ?? code;
export const characterLabel = (code: string) => CHARACTERS[code] ?? code;

// 향수 종류(농도). DB에 있는 값만 옮기고, 모르는 값은 그대로 보여준다.
const CONCENTRATIONS: Record<string, string> = {
  EDP: "오 드 퍼퓸",
  EDT: "오 드 뚜왈렛",
  Parfum: "퍼퓸",
  Extrait: "엑스트레 드 퍼퓸",
  Cologne: "오 드 코롱",
  Elixir: "엘릭서",
};
export const concentrationLabel = (code: string) => CONCENTRATIONS[code] ?? code;
