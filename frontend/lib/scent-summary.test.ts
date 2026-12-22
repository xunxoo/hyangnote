import { describe, expect, it } from "vitest";
import { pickNoteStories } from "./note-stories";
import { ingredientSentence, scentSummary } from "./scent-summary";

const notes = { top: ["베르가못"], middle: ["로즈", "작약"], base: ["머스크"], unstaged: [] };

describe("scentSummary", () => {
  it("재료 순서대로 문장을 만든다", () => {
    expect(scentSummary({ notes, character: ["floral", "citrusy"], seasons: ["autumn", "spring"], timesOfDay: ["day"] })).toEqual([
      "베르가못으로 시작해 로즈와 작약으로 이어지고, 마지막에는 머스크가 남아요.",
      "꽃향기가 나고 상큼한 향수예요.",
      "봄과 가을의 낮에 잘 어울려요.",
    ]);
  });
  it("받침 ㄹ 뒤에는 '로'를 쓴다", () => {
    const [first] = scentSummary({ notes: { ...notes, top: ["바질"] }, character: [], seasons: [], timesOfDay: [] });
    expect(first.startsWith("바질로 시작해")).toBe(true);
  });
  it("데이터가 없으면 아무 말도 만들지 않는다", () => {
    const empty = { top: [], middle: [], base: [], unstaged: [] };
    expect(scentSummary({ notes: empty, character: [], seasons: [], timesOfDay: [] })).toEqual([]);
    expect(pickNoteStories(empty)).toEqual([]);
  });
  it("재료 이야기는 최대 6개, 향이 나는 순서로 준다", () => {
    expect(pickNoteStories(notes).map((n) => n.name)).toEqual(["베르가못", "로즈", "작약", "머스크"]);
  });
});

describe("ingredientSentence", () => {
  it("카드 재료를 받침에 맞게 잇는다", () => {
    expect(ingredientSentence(["베르가못", "블랙커런트", "재스민"])).toBe("베르가못, 블랙커런트, 재스민이 들어 있어요.");
    expect(ingredientSentence(["레몬", "로즈"])).toBe("레몬과 로즈가 들어 있어요.");
    expect(ingredientSentence(["바닐라"])).toBe("바닐라가 들어 있어요.");
    expect(ingredientSentence([])).toBe("");
  });
});
