import type { Metadata } from "next";
import { AdminGate } from "@/components/admin-gate";
import { NO_INDEX } from "@/lib/metadata";

export const metadata: Metadata = { ...NO_INDEX, title: { default: "관리자", template: "%s | 향노트" } };

export default function AdminLayout({ children }: LayoutProps<"/admin">) {
  return <AdminGate>{children}</AdminGate>;
}
