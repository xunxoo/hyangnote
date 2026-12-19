import {
  Pagination,
  PaginationContent,
  PaginationItem,
  PaginationLink,
  PaginationNext,
  PaginationPrevious,
} from "@/components/ui/pagination";

// 페이지 번호 줄. current는 1부터, href(n)은 n페이지 주소.
export function PageNav({ current, totalPages, href }: { current: number; totalPages: number; href: (n: number) => string }) {
  if (totalPages <= 1) return null;
  return (
    <Pagination>
      <PaginationContent>
        {current > 1 && (
          <PaginationItem>
            <PaginationPrevious href={href(current - 1)} text="이전" />
          </PaginationItem>
        )}
        {pageNumbers(current, totalPages).map((n) => (
          <PaginationItem key={n}>
            <PaginationLink href={href(n)} isActive={n === current}>
              {n}
            </PaginationLink>
          </PaginationItem>
        ))}
        {current < totalPages && (
          <PaginationItem>
            <PaginationNext href={href(current + 1)} text="다음" />
          </PaginationItem>
        )}
      </PaginationContent>
    </Pagination>
  );
}

// 현재 페이지 앞뒤로 2개씩 (최대 5개)
function pageNumbers(current: number, total: number) {
  const start = Math.max(1, Math.min(current - 2, total - 4));
  const end = Math.min(total, start + 4);
  return Array.from({ length: end - start + 1 }, (_, i) => start + i);
}
