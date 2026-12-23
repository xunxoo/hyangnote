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

// 브랜드가 누구용으로 파는지 (백엔드 Perfume.Gender)
export const GENDERS: { code: string; label: string }[] = [
  { code: "FEMALE", label: "여성용" },
  { code: "MALE", label: "남성용" },
  { code: "UNISEX", label: "공용" },
];

export const TIMES: { code: string; label: string }[] = [
  { code: "day", label: "낮" },
  { code: "evening", label: "저녁" },
  { code: "night", label: "밤" },
];

// 모르는 값은 원래 영어 그대로 보여준다.
export const seasonLabel = (code: string) => SEASONS.find((s) => s.code === code)?.label ?? code;
// 데이터 순서와 상관없이 봄→겨울 순서로 (모르는 값은 뒤로)
export const sortSeasons = (codes: string[]) =>
  [...codes].sort((a, b) => rank(a) - rank(b));
const rank = (code: string) => {
  const i = SEASONS.findIndex((s) => s.code === code);
  return i < 0 ? SEASONS.length : i;
};
export const genderLabel = (code: string) => GENDERS.find((g) => g.code === code)?.label ?? code;
export const timeLabel = (code: string) => TIMES.find((t) => t.code === code)?.label ?? code;

// 향수 종류(농도). DB에 있는 값만 옮기고, 모르는 값은 그대로 보여준다.
const CONCENTRATIONS: Record<string, string> = {
  EDP: "오 드 퍼퓸",
  EDT: "오 드 뚜왈렛",
  Parfum: "퍼퓸",
  Extrait: "엑스트레 드 퍼퓸",
  Cologne: "오 드 코롱",
  Elixir: "엘릭서",
};
export const CONCENTRATION_CODES = Object.keys(CONCENTRATIONS);
export const concentrationLabel = (code: string) => CONCENTRATIONS[code] ?? code;
