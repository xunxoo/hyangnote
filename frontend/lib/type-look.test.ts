import { existsSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { noteImage } from "./note-images";
import { typeLook } from "./type-look";

const TYPES = ["citrusy", "herbal", "woody", "fruity", "floral", "creamy", "sweet", "spicy", "resinous"];
const file = (src: string) => join(__dirname, "..", "public", src);

describe("유형 맨 위 모습", () => {
  it("유형 9개 모두 사진 파일이 있고, 재료 세 개 모두 재료 사진이 있다", () => {
    for (const id of TYPES) {
      const look = typeLook(id);
      expect(existsSync(file(look.image)), look.image).toBe(true);
      expect(look.background, id).toMatch(/^#[0-9A-F]{6}$/);
      expect(look.notes, id).toHaveLength(3);
      for (const n of look.notes) expect(existsSync(file(noteImage(n) ?? "없음")), `${id} ${n}`).toBe(true);
    }
  });

  it("정해 둔 사진과 배경색", () => {
    expect(typeLook("citrusy")).toEqual({ image: "/images/notes/citrus.jpg", background: "#F3E9DC", notes: ["레몬", "베르가못", "만다린"] });
    expect(typeLook("resinous").image).toBe("/images/notes/candle.jpg");
  });

  it("모르는 유형은 기본 사진과 mist 배경, 재료 없음", () => {
    expect(typeLook("unknown")).toEqual({ image: "/images/notes/hero-pc.jpg", background: "#F5F5F2", notes: [] });
  });
});
