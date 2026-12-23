import Link from "next/link";
import { EmptyState } from "@/components/empty-state";
import { buttonVariants } from "@/components/ui/button";
import { NOT_FOUND } from "@/lib/metadata";

export const metadata = NOT_FOUND;

export default function NotFound() {
  return (
    <EmptyState
      heading="h1"
      title="찾는 페이지가 없어요"
      description="주소가 바뀌었거나 없어진 페이지예요. 향수 찾기에서 이름이나 브랜드로 다시 찾아보세요."
      action={
        <Link href="/perfumes" className={buttonVariants({ size: "lg" })}>
          향수 찾기로 가기
        </Link>
      }
    />
  );
}
