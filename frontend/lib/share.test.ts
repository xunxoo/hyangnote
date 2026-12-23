import { afterEach, describe, expect, it, vi } from "vitest";
import { shareLink } from "./share";

const URL = "http://localhost:3000/taste/types/spicy";
const error = (name: string) => Object.assign(new Error(name), { name });
const writeText = vi.fn();
const run = (share?: () => Promise<void>, coarse = true) => {
  vi.stubGlobal("window", { matchMedia: (query: string) => ({ matches: query === "(pointer: coarse)" && coarse }) });
  vi.stubGlobal("navigator", { share, clipboard: { writeText } });
  return shareLink("향신료 시장 산책형", URL);
};

afterEach(() => {
  vi.unstubAllGlobals();
  writeText.mockReset();
});

describe("공유하기", () => {
  it("휴대폰과 태블릿은 공유 창을 열고 복사하지 않는다", async () => {
    const share = vi.fn(async () => {});
    expect(await run(share)).toBe("shared");
    expect(share).toHaveBeenCalledWith({ title: "향신료 시장 산책형", url: URL });
    expect(writeText).not.toHaveBeenCalled();
  });

  it("PC는 공유 창이 있어도 열지 않고 바로 복사한다", async () => {
    const share = vi.fn(async () => {});
    expect(await run(share, false)).toBe("copied");
    expect(share).not.toHaveBeenCalled();
    expect(writeText).toHaveBeenCalledWith(URL);
  });

  it("취소는 오류도 복사도 아니다", async () => {
    expect(await run(() => Promise.reject(error("AbortError")))).toBe("canceled");
    expect(writeText).not.toHaveBeenCalled();
  });

  it("공유 창이 없거나 열지 못하면 복사하고, 복사도 못 하면 알린다", async () => {
    expect(await run()).toBe("copied");
    expect(await run(() => Promise.reject(error("NotAllowedError")))).toBe("copied");
    expect(writeText).toHaveBeenCalledWith(URL);
    writeText.mockRejectedValue(error("NotAllowedError"));
    expect(await run()).toBe("failed");
  });
});
