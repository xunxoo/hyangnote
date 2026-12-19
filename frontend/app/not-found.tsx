import Link from "next/link";

export default function NotFound() {
  return (
    <div className="space-y-4 py-16 text-center">
      <h1 className="text-2xl font-bold">찾는 향수가 없어요</h1>
      <Link href="/perfumes" className="text-primary underline">
        향수 목록으로
      </Link>
    </div>
  );
}
