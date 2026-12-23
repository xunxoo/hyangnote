import { beforeEach, expect, it, vi } from "vitest";
import { isAnswered, sendFeedback, shownKey, type Shown } from "./feedback";
import { browserPreferredGender, movePreferredGender, savePreferredGender } from "./preferred-gender";

const send = vi.hoisted(() => vi.fn());
vi.mock("./auth", async (original) => ({ ...(await original<typeof import("./auth")>()), send }));

beforeEach(() => {
  const data = new Map<string, string>();
  vi.stubGlobal("localStorage", {
    getItem: (k: string) => data.get(k) ?? null,
    setItem: (k: string, v: string) => data.set(k, v),
    removeItem: (k: string) => data.delete(k),
  });
  send.mockReset().mockResolvedValue(undefined);
});

it("답한 결과만 기억하고, 보내지 못하면 다시 답할 수 있다", async () => {
  const shown: Shown = { feature: "TASTE", typeId: "woody", perfumeIds: [1, 2] };
  send.mockRejectedValueOnce(new Error("실패"));
  await expect(sendFeedback(shown, true)).rejects.toThrow();
  expect(isAnswered(shownKey(shown))).toBe(false);
  await sendFeedback(shown, false);
  expect(isAnswered(shownKey(shown))).toBe(true);
  expect(isAnswered(shownKey({ ...shown, perfumeIds: [1, 3] }))).toBe(false);
});

it("찾는 향수는 로그인 안 했으면 브라우저에만 두고, 로그인하면 옮긴 뒤 지운다", async () => {
  const { ApiError } = await import("./auth");
  send.mockRejectedValueOnce(new ApiError(401, "/api/me/preferred-gender"));
  await savePreferredGender("FEMALE");
  expect(browserPreferredGender()).toBe("FEMALE");

  send.mockRejectedValueOnce(new Error("실패"));
  expect(await movePreferredGender()).toBe(false);
  expect(browserPreferredGender()).toBe("FEMALE");
  expect(await movePreferredGender()).toBe(true);
  expect(send).toHaveBeenLastCalledWith("PUT", "/api/me/preferred-gender", { gender: "FEMALE", ifEmpty: true });
  expect(browserPreferredGender()).toBeUndefined();
  expect(await movePreferredGender()).toBe(false);
});
