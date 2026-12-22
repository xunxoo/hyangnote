import { describe, expect, it } from "vitest";
import { initialTimeline, timelineReducer, timelineRunning } from "./timeline";

const run = { paused: false, focus: false, visible: true, hidden: false, reduced: false };

describe("향은 시간에 따라 변해요: 저절로 넘기기", () => {
  it("뿌린 직후부터 시작해 다음으로, 끝나면 처음으로 돌아간다", () => {
    let s = initialTimeline;
    expect(s.active).toBe(0);
    s = timelineReducer(s, { type: "tick", count: 3 });
    expect([s.active, s.prev]).toEqual([1, 0]);
    s = timelineReducer(timelineReducer(s, { type: "tick", count: 3 }), { type: "tick", count: 3 });
    expect(s.active).toBe(0);
    expect(s.manual).toBe(false); // 자동으로 바뀔 때는 읽지 않는다
  });

  it("탭을 누르면 그 단계를 보이고 자동은 멈춘다", () => {
    const s = timelineReducer(initialTimeline, { type: "select", index: 2 });
    expect(s).toMatchObject({ active: 2, prev: 0, auto: false, manual: true });
    expect(timelineReducer(s, { type: "tick", count: 3 })).toBe(s); // 더 넘어가지 않는다
    expect(timelineRunning(s, run)).toBe(false);
    const played = timelineReducer(s, { type: "play" });
    expect(played).toMatchObject({ active: 2, auto: true });
    expect(played.cycle).toBeGreaterThan(s.cycle); // 선을 처음부터 다시 채운다
  });

  it("키보드로 안에 있거나, 안 보이거나, 다른 탭이거나, 멈춤이나 움직임 줄이기면 멈춘다 (마우스는 상관없다)", () => {
    expect(timelineRunning(initialTimeline, run)).toBe(true);
    for (const k of ["paused", "focus", "hidden", "reduced"] as const) {
      expect(timelineRunning(initialTimeline, { ...run, [k]: true })).toBe(false);
    }
    expect(timelineRunning(initialTimeline, { ...run, visible: false })).toBe(false);
  });
});
