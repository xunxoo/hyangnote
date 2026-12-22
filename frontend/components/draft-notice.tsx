// 아직 확정되지 않은 문서 위에 붙이는 표시
export function DraftNotice() {
  return (
    <p role="note" className="border border-foreground px-4 py-3">
      초안입니다. 검토 후 확정 전까지 내용이 바뀔 수 있습니다.
    </p>
  );
}
