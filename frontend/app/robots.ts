import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/metadata";

// /admin, /me, /login은 여기서 막지 않는다: 막으면 로봇이 그 화면의 noindex(NO_INDEX)를 읽지 못해 주소가 검색에 남을 수 있다.
export default function robots(): MetadataRoute.Robots {
  return { rules: { userAgent: "*", disallow: ["/api/", "/oauth2/"] }, sitemap: `${SITE_URL}/sitemap.xml` };
}
