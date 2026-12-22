import { existsSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { FAMILIES } from "./labels";
import { FAMILY_SHAPES, perfumeImage } from "./perfume-image";

const file = (src: string) => join(__dirname, "..", "public", src);
const photo = (name: string, ingredient: string) => ({ name, src: `/images/ingredients/${ingredient}.jpg` });

describe("향수 사진 규칙", () => {
  it("병 모양은 계열로, 액체 색은 첫 번째 사진 재료로", () => {
    expect(perfumeImage("Petal Garden", ["커피", "만다린", "라벤더"]).bottle).toBe("/images/perfumes/bottles/round-orange.jpg");
    expect(perfumeImage("Wood & Root", ["로즈", "시더우드"]).bottle).toBe("/images/perfumes/bottles/square-rose.jpg");
    expect(perfumeImage("Sunlit Citrus", ["레몬"]).bottle).toBe("/images/perfumes/bottles/slim-yellow.jpg");
  });

  it("첫 번째 재료가 bergamot이면 두 번째 재료의 색, bergamot뿐이면 green", () => {
    expect(perfumeImage("Petal Garden", ["베르가못", "로즈", "작약", "머스크"]).bottle).toBe("/images/perfumes/bottles/round-rose.jpg");
    expect(perfumeImage("Sunlit Citrus", ["베르가못", "생강", "레몬"]).bottle).toBe("/images/perfumes/bottles/slim-yellow.jpg");
    expect(perfumeImage("Sunlit Citrus", ["베르가못", "생강"]).bottle).toBe("/images/perfumes/bottles/slim-green.jpg");
    expect(perfumeImage("Sunlit Citrus", ["사과", "베르가못"]).bottle).toBe("/images/perfumes/bottles/slim-green.jpg");
  });

  it("재료 사진이 없으면 액체는 gold, 모르는 계열과 계열 없음은 square", () => {
    expect(perfumeImage("Velvet Sweet", ["커피"]).bottle).toBe("/images/perfumes/bottles/wide-gold.jpg");
    expect(perfumeImage(null, []).bottle).toBe("/images/perfumes/bottles/square-gold.jpg");
    expect(perfumeImage("Unknown", []).bottle).toBe("/images/perfumes/bottles/square-gold.jpg");
  });

  it("카드 재료는 사진 있는 재료를 앞에서부터 세 개까지, 같은 재료의 다른 이름은 한 번만", () => {
    expect(perfumeImage("Spice Route", ["생강", "핑크 페퍼", "레더", "카다멈", "터키쉬 로즈", "로즈", "바닐라"]).notes).toEqual([
      photo("핑크 페퍼", "pink-pepper"),
      photo("카다멈", "cardamom"),
      photo("터키쉬 로즈", "rose"),
    ]);
  });

  it("사진 있는 재료가 세 개보다 적으면 있는 만큼만, 하나도 없으면 앞의 노트 세 개를 이름만", () => {
    expect(perfumeImage(null, ["생강", "바닐라", "레더", "오크모스"]).notes).toEqual([photo("바닐라", "vanilla")]);
    expect(perfumeImage(null, ["생강", "레더", "오크모스", "넛멕"]).notes).toEqual([
      { name: "생강", src: null },
      { name: "레더", src: null },
      { name: "오크모스", src: null },
    ]);
    expect(perfumeImage(null, []).notes).toEqual([]);
  });

  it("우리 데이터의 계열 14개가 모두 병 모양에 이어져 있다", () => {
    expect(FAMILIES.map((f) => f.code).filter((c) => !FAMILY_SHAPES[c])).toEqual([]);
  });

  it("규칙이 고르는 모든 사진 파일이 실제로 있다", () => {
    const notes = ["앰버", "사과", "베르가못", "블랙커런트", "후추", "카다멈", "시더우드", "시나몬", "자몽", "아이리스", "재스민",
      "주니퍼", "라벤더", "레몬", "만다린", "머스크", "오렌지", "오렌지 플라워", "오우드", "패출리", "핑크 페퍼", "로즈", "사프란",
      "샌달우드", "통카빈", "바닐라", "베티버"];
    for (const family of [...Object.keys(FAMILY_SHAPES), null]) {
      for (const note of notes) {
        const look = perfumeImage(family, [note]);
        for (const src of [look.bottle, ...look.notes.map((n) => n.src)]) if (src) expect(existsSync(file(src)), src).toBe(true);
      }
    }
  });
});
