import Link from "next/link";

// 페이지 번호 줄. current는 1부터, href(n)은 n페이지 주소. 지금 페이지는 밑줄.
export function PageNav({ current, totalPages, href }: { current: number; totalPages: number; href: (n: number) => string }) {
  if (totalPages <= 1) return null;
  const item = "flex min-h-11 min-w-11 items-center justify-center px-2";
  return (
    <nav aria-label="페이지" className="flex justify-center gap-1 pt-6 max-[374px]:gap-0 tabular-nums">
      {current > 1 && (
        <Link href={href(current - 1)} className={`${item} underline-offset-[6px] hover:underline`}>
          이전
        </Link>
      )}
      {pageNumbers(current, totalPages).map((n) => (
        <Link
          key={n}
          href={href(n)}
          aria-current={n === current ? "page" : undefined}
          className={`${item} text-muted-foreground hover:text-foreground aria-[current]:text-foreground aria-[current]:underline aria-[current]:underline-offset-[6px]`}
        >
          {n}
        </Link>
      ))}
      {current < totalPages && (
        <Link href={href(current + 1)} className={`${item} underline-offset-[6px] hover:underline`}>
          다음
        </Link>
      )}
    </nav>
  );
}

// 현재 페이지 앞뒤로 2개씩 (최대 5개)
function pageNumbers(current: number, total: number) {
  const start = Math.max(1, Math.min(current - 2, total - 4));
  const end = Math.min(total, start + 4);
  return Array.from({ length: end - start + 1 }, (_, i) => start + i);
}
