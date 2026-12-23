import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AdminPerfumeForm } from "@/components/admin-perfume-form";

export const metadata: Metadata = { title: "향수 고치기" };

// 향수 고치기
export default async function EditPerfumePage({ params }: PageProps<"/admin/perfumes/[id]">) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id < 1) notFound();
  return <AdminPerfumeForm id={id} />;
}
