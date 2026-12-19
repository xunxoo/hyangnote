import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

// 검색어를 /perfumes?q=... 로 보낸다 (자바스크립트 없이도 동작). 지금 고른 필터는 hidden으로 유지한다.
export function SearchForm({ q, keep = {} }: { q?: string; keep?: Record<string, string | undefined> }) {
  return (
    <form action="/perfumes" method="get" role="search" className="flex gap-2">
      <Input
        type="search"
        name="q"
        defaultValue={q}
        placeholder="향수 이름이나 브랜드 (예: 상탈, Santal, 르라보)"
        aria-label="향수 검색"
        className="h-10 bg-white"
      />
      {Object.entries(keep).map(([key, value]) =>
        value ? <input key={key} type="hidden" name={key} value={value} /> : null,
      )}
      <Button type="submit" className="h-10 px-5">
        검색
      </Button>
    </form>
  );
}
