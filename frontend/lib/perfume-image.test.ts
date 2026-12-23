import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { FAMILIES } from "./labels";
import NOTE_PHOTOS from "./note-photos.json";
import { INGREDIENT_FEELS, noteIngredient } from "./note-images";
import { FAMILY_SHAPES, breakable, perfumeImage } from "./perfume-image";

const file = (src: string) => join(__dirname, "..", "public", src);
const photo = (name: string, ingredient: string) => ({ name, src: `/images/ingredients/${ingredient}.jpg` });

describe("향수 사진 규칙", () => {
  it("병 모양은 계열로, 액체 색은 첫 번째 사진 재료로", () => {
    expect(perfumeImage("Petal Garden", ["감", "만다린", "라벤더"]).bottle).toBe("/images/perfumes/bottles/round-orange.jpg");
    expect(perfumeImage("Wood & Root", ["로즈", "시더우드"]).bottle).toBe("/images/perfumes/bottles/square-rose.jpg");
    expect(perfumeImage("Sunlit Citrus", ["레몬"]).bottle).toBe("/images/perfumes/bottles/slim-yellow.jpg");
  });

  it("첫 번째 재료가 bergamot이면 두 번째 재료의 색, bergamot뿐이면 green", () => {
    expect(perfumeImage("Petal Garden", ["베르가못", "로즈", "작약", "머스크"]).bottle).toBe("/images/perfumes/bottles/round-rose.jpg");
    expect(perfumeImage("Sunlit Citrus", ["베르가못", "생강", "레몬"]).bottle).toBe("/images/perfumes/bottles/slim-yellow.jpg");
    expect(perfumeImage("Sunlit Citrus", ["베르가못", "생강"]).bottle).toBe("/images/perfumes/bottles/slim-green.jpg");
    expect(perfumeImage("Sunlit Citrus", ["사과", "베르가못"]).bottle).toBe("/images/perfumes/bottles/slim-green.jpg");
  });

  it("색이 정해진 재료가 없으면 액체는 gold (새 재료는 색을 정하지 않는다), 모르는 계열과 계열 없음은 square", () => {
    expect(perfumeImage("Velvet Sweet", ["커피", "감"]).bottle).toBe("/images/perfumes/bottles/wide-gold.jpg");
    expect(perfumeImage(null, []).bottle).toBe("/images/perfumes/bottles/square-gold.jpg");
    expect(perfumeImage("Unknown", []).bottle).toBe("/images/perfumes/bottles/square-gold.jpg");
  });

  it("카드 재료는 사진 있는 재료를 앞에서부터 세 개까지, 같은 재료의 다른 이름은 한 번만", () => {
    expect(perfumeImage("Spice Route", ["감", "핑크 페퍼", "카다멈", "터키쉬 로즈", "로즈", "바닐라"]).notes).toEqual([
      photo("핑크 페퍼", "pink-pepper"),
      photo("카다멈", "cardamom"),
      photo("터키쉬 로즈", "rose"),
    ]);
  });

  it("익숙한 재료를 먼저 고르고, 세 개가 안 될 때만 낯선 재료로 채운다", () => {
    expect(perfumeImage(null, ["부쿠", "생강", "레더", "오크모스"]).notes).toEqual([
      photo("생강", "ginger"),
      photo("레더", "leather"),
      photo("오크모스", "oakmoss"),
    ]);
    expect(perfumeImage(null, ["부쿠", "생강"]).notes).toEqual([photo("생강", "ginger"), photo("부쿠", "buchu")]);
  });

  it("사진 있는 재료가 세 개보다 적으면 있는 만큼만, 하나도 없으면 앞의 노트 세 개를 이름만", () => {
    expect(perfumeImage(null, ["감", "바닐라", "히아신스"]).notes).toEqual([photo("바닐라", "vanilla")]);
    expect(perfumeImage(null, ["감", "히아신스"]).notes).toEqual([
      { name: "감", src: null },
      { name: "히아신스", src: null },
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

describe("새 재료 사진", () => {
  it("note-photos.json의 노트 299개가 모두 사진 파일과 향 느낌에 이어져 있다", () => {
    const names = Object.keys(NOTE_PHOTOS);
    expect(names).toHaveLength(299);
    for (const n of names) {
      const ingredient = noteIngredient(n)!;
      expect(existsSync(file(`/images/ingredients/${ingredient}.jpg`)), n).toBe(true);
      expect(INGREDIENT_FEELS[ingredient]?.length, n).toBeGreaterThan(0);
    }
    expect(readdirSync(file("/images/ingredients"))).toHaveLength(217);
  });

  it("480개 모두 병 모양과 색이 새 재료를 더하기 전과 같다", () => {
    const expected: Record<string, string> = JSON.parse(readFileSync(join(__dirname, "fixtures/bottles.json"), "utf-8"));
    const [head, ...rows] = parseCsv(readFileSync(join(__dirname, "../../backend/src/main/resources/data/perfumes.csv"), "utf-8"));
    const col = (n: string) => head.indexOf(n);
    const actual: Record<string, string> = {};
    for (const r of rows) {
      const notes = ["top_notes", "middle_notes", "base_notes", "unstaged_notes"].flatMap((c) => r[col(c)].split(";").filter(Boolean));
      actual[`${r[col("brand")]} / ${r[col("name")]}`] = perfumeImage(r[col("family")], notes).bottle;
    }
    expect(Object.keys(actual)).toHaveLength(480);
    expect(actual).toEqual(expected);
  });
});

// 따옴표 안의 쉼표·줄바꿈까지 읽는 작은 CSV 읽기 (테스트에서만)
function parseCsv(text: string) {
  const rows: string[][] = [];
  let row: string[] = [];
  let field = "";
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted && c === '"' && text[i + 1] === '"') {
      field += '"';
      i++;
    } else if (c === '"') {
      quoted = !quoted;
    } else if (quoted || (c !== "," && c !== "\n")) {
      field += c;
    } else {
      row.push(field.replace(/\r$/, ""));
      field = "";
      if (c === "\n") {
        rows.push(row);
        row = [];
      }
    }
  }
  if (field || row.length) rows.push([...row, field]);
  return rows.filter((r) => r.length > 1);
}

describe("비슷한 향수: 겹치는 재료 먼저", () => {
  it("겹치는 노트를 주어진 순서와 이름 그대로 먼저, 모자라면 지금 규칙으로 채운다", () => {
    const notes = ["베르가못", "로즈", "부쿠", "터키쉬 로즈", "머스크", "바닐라"];
    expect(perfumeImage(null, notes, [], ["부쿠", "터키쉬 로즈"]).notes.map((n) => n.name)).toEqual(["부쿠", "터키쉬 로즈", "베르가못"]);
    expect(perfumeImage(null, notes, [], ["감", "머스크"]).notes.map((n) => n.name)).toEqual(["머스크", "베르가못", "로즈"]);
    expect(perfumeImage(null, notes, [], ["부쿠"]).bottle).toBe(perfumeImage(null, notes).bottle);
  });
});

describe("재료 이름 줄바꿈", () => {
  it("한 글자만 떨어지는 곳에서는 나누지 않고, 네 글자까지는 나누지 않는다", () => {
    expect(breakable("사이프러스")).toEqual(["사이", "프", "러스"]);
    expect(breakable("아키갈라우드")).toEqual(["아키", "갈", "라", "우드"]);
    expect(breakable("베르가못")).toEqual(["베르가못"]);
    expect(breakable("재스민 삼박")).toEqual(["재스민 삼박"]);
  });
});

describe("찾는 향과 맞는 재료 먼저", () => {
  const notes = ["로즈", "샌달우드", "베르가못", "시더우드"]; // 탐다오처럼 로즈가 앞
  it("겹치는 재료가 앞에 오고, 병 사진은 바뀌지 않는다", () => {
    const plain = perfumeImage("Wood & Root", notes);
    const forest = perfumeImage("Wood & Root", notes, ["earthy", "woody", "green"]);
    expect(plain.notes.map((n) => n.name)).toEqual(["로즈", "샌달우드", "베르가못"]);
    expect(forest.notes.map((n) => n.name)).toEqual(["샌달우드", "시더우드", "로즈"]);
    expect(forest.bottle).toBe(plain.bottle);
  });
});
