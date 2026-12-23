import { existsSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { typeLook, typeShareImage } from "./type-look";

const TYPES = ["citrusy", "herbal", "woody", "fruity", "floral", "creamy", "sweet", "spicy", "resinous"];
const file = (src: string) => join(__dirname, "..", "public", src);

describe("유형 맨 위 모습", () => {
  it("유형 9개 모두 서로 다른 사진 파일이 있고, 재료 이름이 세 개", () => {
    const images = TYPES.map((id) => typeLook(id).image);
    for (const [i, id] of TYPES.entries()) {
      expect(existsSync(file(images[i])), images[i]).toBe(true);
      expect(typeLook(id).notes, id).toHaveLength(3);
      expect(existsSync(file(typeShareImage(id))), id).toBe(true);
    }
    expect(new Set(images).size).toBe(9);
    expect(new Set(TYPES.map(typeShareImage)).size).toBe(9);
    expect(existsSync(file(typeShareImage("unknown")))).toBe(true);
  });

  it("정해 둔 사진과 재료", () => {
    expect(typeLook("citrusy")).toEqual({ image: "/images/types/citrus.jpg", notes: ["레몬", "베르가못", "만다린"] });
    expect(typeLook("resinous").image).toBe("/images/types/candle.jpg");
  });

  it("모르는 유형은 기본 사진, 재료 없음", () => {
    expect(typeLook("unknown")).toEqual({ image: "/images/notes/hero-pc.jpg", notes: [] });
  });
});
