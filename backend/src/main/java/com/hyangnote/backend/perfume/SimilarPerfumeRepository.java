package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SimilarPerfumeRepository extends JpaRepository<SimilarPerfume, Long> {

    // 추천 향수와 그 브랜드를 한 번의 쿼리로 같이 가져온다.
    @EntityGraph(attributePaths = {"similar", "similar.brand"})
    List<SimilarPerfume> findByPerfumeIdOrderByRankAsc(Long perfumeId, Limit limit);
}
