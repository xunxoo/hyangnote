import type { Metadata } from "next";
import { AdminGate } from "@/components/admin-gate";

export const metadata: Metadata = { title: { default: "관리자", template: "%s | 향노트" } };

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  return <AdminGate>{children}</AdminGate>;
}
