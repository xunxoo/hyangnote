import type { Metadata } from "next";
import { TasteTest } from "@/components/taste-test";
import { getTasteQuestions } from "@/lib/api";

export const metadata: Metadata = { title: "취향 테스트" };

export default async function TastePage() {
  return <TasteTest questions={await getTasteQuestions()} />;
}
