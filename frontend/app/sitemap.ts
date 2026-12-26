import type { MetadataRoute } from "next";
import { getBrands, getPerfumes } from "@/lib/api";
import { SITE_URL } from "@/lib/metadata";
import { TYPE_IDS } from "@/lib/type-look";

export const dynamic = "force-dynamic"; // 관리자가 향수를 추가하거나 지우면 바로 반영되고, 빌드할 때 백엔드가 없어도 된다

const PAGES = ["", "/taste", "/consult", "/perfumes", "/perfumes/request", "/terms", "/privacy"];

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const [first, brands] = await Promise.all([getPerfumes({ size: 100 }), getBrands()]);
  const rest = await Promise.all(Array.from({ length: first.totalPages - 1 }, (_, i) => getPerfumes({ size: 100, page: i + 1 })));
  return [
    ...PAGES,
    ...TYPE_IDS.map((id) => `/taste/types/${id}`),
    ...brands.map((b) => `/brands/${b.id}`),
    ...[first, ...rest].flatMap((page) => page.content).map((p) => `/perfumes/${p.id}`),
  ].map((path) => ({ url: SITE_URL + path }));
}
