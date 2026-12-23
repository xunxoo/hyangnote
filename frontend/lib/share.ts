/** 공유 창을 쓸 수 있으면 열고, 아니면 링크를 복사한다. 공유 창을 닫은 것(취소)은 오류가 아니다. */
export async function shareLink(title: string, url: string): Promise<"shared" | "canceled" | "copied" | "failed"> {
  try {
    if (navigator.share) {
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
