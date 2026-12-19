package com.hyangnote.backend.perfume;

/** 브랜드 목록·브랜드 페이지용. nameKo는 한글 이름 (없으면 null), perfumeCount는 그 브랜드의 향수 개수. */
public record BrandSummary(Long id, String name, String nameKo, Long perfumeCount) {
}
