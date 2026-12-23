import type { Metadata } from "next";
import { ConsultView } from "@/components/consult-view";

export const metadata: Metadata = { title: "향 상담" };

export default function ConsultPage() {
  return <ConsultView />;
}
