package com.hyangnote.backend.perfume;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerfumeRepository extends JpaRepository<Perfume, Long> {

    // concentration이 null이면 Spring Data가 "IS NULL" 조건으로 바꿔 준다.
    Optional<Perfume> findByBrandAndNameAndConcentration(Brand brand, String name, String concentration);

    // 목록에서 브랜드 이름도 보여주므로, 브랜드를 한 번의 쿼리로 같이 가져온다 (향수마다 쿼리가 또 나가는 N+1 방지).
    @EntityGraph(attributePaths = "brand")
    List<Perfume> findAllByOrderByIdAsc();
}
