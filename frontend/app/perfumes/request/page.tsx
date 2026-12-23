import type { Metadata } from "next";
import { PerfumeRequestForm } from "@/components/perfume-request-form";

export const metadata: Metadata = { title: "향수 추가 요청 | 향노트" };

// 향수 찾기의 "추가 요청하기". ?name= 은 찾던 검색어로, 이름 칸에 미리 넣는다.
export default async function PerfumeRequestPage({ searchParams }: PageProps<"/perfumes/request">) {
  const { name } = await searchParams;
  return (
    <div className="mx-auto max-w-xl">
      <h1 className="text-center text-[28px] sm:text-[38px]">향수 추가 요청</h1>
      <PerfumeRequestForm name={typeof name === "string" ? name : ""} />
    </div>
  );
}
