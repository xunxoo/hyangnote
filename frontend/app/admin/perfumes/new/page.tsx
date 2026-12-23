import type { Metadata } from "next";
import { AdminPerfumeForm } from "@/components/admin-perfume-form";

export const metadata: Metadata = { title: "향수 추가" };

const text = (v: string | string[] | undefined) => (typeof v === "string" ? v : "");

// 요청에서 오면 ?request=번호&brand=...&name=... 으로 브랜드와 이름을 채운다. 없으면 빈 화면에서 바로 추가한다.
export default async function NewPerfumePage({ searchParams }: PageProps<"/admin/perfumes/new">) {
  const sp = await searchParams;
  return <AdminPerfumeForm id={null} request={{ id: Number(text(sp.request)) || null, brand: text(sp.brand), name: text(sp.name) }} />;
}
