import type { ReactNode } from "react";

// 빈 화면과 오류 화면: 무슨 일인지 한 줄, 다음에 할 일 버튼 하나.
export function EmptyState({
  title,
  description,
  action,
  heading = "p",
}: {
  title: string;
  description?: string;
  action: ReactNode;
  heading?: "h1" | "p"; // 페이지 전체가 이 화면이면 h1
}) {
  const Title = heading;
  return (
    <div className="flex flex-col items-center bg-muted px-6 py-[52px] text-center sm:py-[76px]">
      <Title className="font-heading text-[28px] leading-[1.35] sm:text-[38px]">{title}</Title>
      {description && <p className="mt-4 max-w-[28em] font-light text-muted-foreground sm:text-[17px]">{description}</p>}
      <div className="mt-7">{action}</div>
    </div>
  );
}
