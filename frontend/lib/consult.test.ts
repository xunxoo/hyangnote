import { afterEach, describe, expect, it, vi } from "vitest";
import { addSeen, addWant, allowAgain, removeSeason, removeWant, requestConsult, type ConsultResult } from "./consult";

const c = { want: ["clean", "fresh"], avoid: ["sweet"], seasons: ["summer"] };

afterEach(() => vi.unstubAllGlobals());

it("한도(429)는 서버가 준 문장, 없으면 기본 문장, 다른 실패는 실패 문장을 돌려준다", async () => {
  const ask = (status: number, body: string) => {
    vi.stubGlobal("document", { cookie: "XSRF-TOKEN=t" });
    vi.stubGlobal("fetch", vi.fn(async () => new Response(body, { status })));
    return requestConsult({ message: "숲 향" });
  };
  expect(await ask(429, '{"text": "내일 다시 와 주세요."}')).toEqual({ ok: false, text: "내일 다시 와 주세요." });
  expect(await ask(429, "")).toEqual({ ok: false, text: "오늘은 여기까지 도와드릴 수 있어요. 내일 다시 찾아 주세요." });
  expect(await ask(500, "")).toEqual({ ok: false, text: "지금은 향을 고를 수 없어요. 잠시 뒤 다시 해 주세요." });
});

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
