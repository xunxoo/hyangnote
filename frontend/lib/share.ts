/** 휴대폰과 태블릿은 공유 창을 열고, PC이거나 공유 창을 쓸 수 없으면 링크를 복사한다. 공유 창을 닫은 것(취소)은 오류가 아니다. */
export async function shareLink(title: string, url: string): Promise<"shared" | "canceled" | "copied" | "failed"> {
  try {
    if (navigator.share && window.matchMedia("(pointer: coarse)").matches) {
      await navigator.share({ title, url });
      return "shared";
    }
  } catch (e) {
    if (e instanceof Error && e.name === "AbortError") return "canceled";
    // 공유 창을 열지 못했으면 아래에서 복사한다
  }
  try {
    await navigator.clipboard.writeText(url);
    return "copied";
  } catch {
    return "failed";
  }
}
