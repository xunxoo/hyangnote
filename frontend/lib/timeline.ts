// "향은 시간에 따라 변해요"가 저절로 넘어가는 상태. 화면(components/scent-timeline.tsx)과 따로 두어 테스트한다.
export const STAGE_MS = 5000; // 한 단계를 보여 주는 시간 (탭 위 선이 차오르는 시간)

export type TimelineState = {
  active: number; // 지금 단계
  prev: number; // 바로 전 단계 (새 사진이 그 위에서 나타나야 바탕이 비치지 않는다)
  auto: boolean; // 저절로 넘어가는지. 탭을 직접 누르면 꺼진다
  cycle: number; // 선 애니메이션을 처음부터 다시 그릴 때 바꾸는 값
  manual: boolean; // 직접 눌러 바꿨는지 (이때만 화면 읽기 프로그램이 읽는다)
};

export type TimelineAction = { type: "tick"; count: number } | { type: "select"; index: number } | { type: "play" };

export const initialTimeline: TimelineState = { active: 0, prev: 0, auto: true, cycle: 0, manual: false };

export function timelineReducer(s: TimelineState, a: TimelineAction): TimelineState {
  switch (a.type) {
    case "tick": // 선이 다 차면 다음으로, 끝이면 처음으로
      return s.auto ? { ...s, prev: s.active, active: (s.active + 1) % a.count, cycle: s.cycle + 1, manual: false } : s;
    case "select": // 직접 누르면 그 단계를 보이고 자동은 멈춘다 (선은 꽉 찬 채로)
      return { ...s, prev: s.active === a.index ? s.prev : s.active, active: a.index, auto: false, manual: true };
    case "play": // 재생 버튼: 지금 단계부터 선을 다시 채운다
      return { ...s, auto: true, cycle: s.cycle + 1, manual: false };
  }
}

/** 선이 차오르는 중인지: 자동이고, 멈춤을 누르지 않았고, 키보드로 안에 들어와 있지 않고, 화면과 브라우저 탭에 보이고, 움직임 줄이기가 아닐 때.
 *  마우스를 올려도 멈추지 않는다. */
export const timelineRunning = (s: TimelineState, f: { paused: boolean; focus: boolean; visible: boolean; hidden: boolean; reduced: boolean }) =>
  s.auto && !f.paused && !f.focus && f.visible && !f.hidden && !f.reduced;
