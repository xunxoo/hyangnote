import { describe, expect, it } from "vitest";
import { addSeen, addWant, allowAgain, removeSeason, removeWant, type ConsultResult } from "./consult";

const c = { want: ["clean", "fresh"], avoid: ["sweet"], seasons: ["summer"] };

it("느낌 버튼은 원하는 향을 앞에 넣고 4개까지, 뺀 향은 다시 허용한다", () => {
  expect(addWant(c, ["citrusy"]).want).toEqual(["citrusy", "clean", "fresh"]);
  const cozy = addWant({ want: ["clean", "fresh", "woody", "green"], avoid: ["warm"], seasons: [] }, ["creamy", "warm"]);
  expect(cozy.want).toEqual(["creamy", "warm", "clean", "fresh"]);
  expect(cozy.avoid).toEqual([]);
});

describe("조건 표시", () => {
  it("원하는 향이 하나 남으면 빼지 않는다", () => {
    expect(removeWant(c, "clean").want).toEqual(["fresh"]);
    expect(removeWant({ ...c, want: ["fresh"] }, "fresh").want).toEqual(["fresh"]);
  });

  it("계절을 빼고, 뺀 향을 다시 허용한다", () => {
    expect(removeSeason(c, "summer").seasons).toEqual([]);
    expect(allowAgain(c, "sweet").avoid).toEqual([]);
  });
});

it("본 향수는 30개까지 남긴다", () => {
  const result = (ids: number[]) => ({ perfumes: ids.map((id) => ({ perfume: { id } })) }) as unknown as ConsultResult;
  const seen = Array.from({ length: 29 }, (_, i) => i);
  expect(addSeen(seen, result([28, 100, 101]))).toEqual([...seen.slice(1), 100, 101]);
});
