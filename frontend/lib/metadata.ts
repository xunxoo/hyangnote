import type { Metadata } from "next";

/** 사이트 주소. 끝의 /는 뺀다. 미리 그려 두는 화면이 있어서 빌드할 때도 있어야 한다. */
export const SITE_URL = (process.env.SITE_URL || "http://localhost:3000").replace(/\/+$/, "");

/** 검색 결과에 나오지 않게 할 화면 */
export const NO_INDEX: Metadata = { robots: { index: false } };

/** 없는 주소의 탭 제목 */
export const NOT_FOUND: Metadata = { title: "찾는 페이지가 없어요" };
