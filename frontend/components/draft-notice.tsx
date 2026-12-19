// 아직 확정되지 않은 문서 위에 붙이는 표시
export function DraftNotice() {
  return (
    <p role="note" className="rounded-lg border border-dashed border-amber-400 bg-amber-50 px-4 py-3 text-sm text-amber-900">
      <strong>초안</strong>입니다. 검토 후 확정 전까지 내용이 바뀔 수 있습니다.
    </p>
  );
}
