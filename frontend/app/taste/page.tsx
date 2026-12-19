import { TasteTest } from "@/components/taste-test";
import { getTasteQuestions } from "@/lib/api";

export default async function TastePage() {
  return <TasteTest questions={await getTasteQuestions()} />;
}
