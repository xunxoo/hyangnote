package com.hyangnote.backend.perfume;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BrandRepository extends JpaRepository<Brand, Long> {
    Optional<Brand> findByName(String name);

    // 향수가 있는 브랜드만
    @Query("""
            select new com.hyangnote.backend.perfume.BrandSummary(b.id, b.name, b.nameKo, count(p), b.officialUrl)
            from Perfume p join p.brand b
            group by b.id, b.name, b.nameKo, b.officialUrl
            """)
    List<BrandSummary> findAllSummaries();

    @Query("""
            select new com.hyangnote.backend.perfume.BrandSummary(b.id, b.name, b.nameKo, count(p), b.officialUrl)
            from Perfume p join p.brand b
            where b.id = :id
            group by b.id, b.name, b.nameKo, b.officialUrl
            """)
    Optional<BrandSummary> findSummaryById(Long id);
}
