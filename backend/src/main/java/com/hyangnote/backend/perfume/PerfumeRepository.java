package com.hyangnote.backend.perfume;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PerfumeRepository extends JpaRepository<Perfume, Long>, JpaSpecificationExecutor<Perfume> {

    // concentration이 null이면 Spring Data가 "IS NULL" 조건으로 바꿔 준다.
    Optional<Perfume> findByBrandAndNameAndConcentration(Brand brand, String name, String concentration);

    // 목록에서 브랜드 이름도 보여주므로, 브랜드를 한 번의 쿼리로 같이 가져온다 (향수마다 쿼리가 또 나가는 N+1 방지).
    // 이름 순: 점수가 똑같을 때 먼저 넣은 향수가 앞에 오지 않게 id 순으로 읽지 않는다.
    @EntityGraph(attributePaths = "brand")
    List<Perfume> findAllByOrderByBrandNameAscNameAscConcentrationAsc();

    // 목록 검색: 조건(Specification)으로 찾고, 브랜드도 같이 가져온다. 순서는 PerfumeOrder가 정한다.
    @Override
    @EntityGraph(attributePaths = "brand")
    List<Perfume> findAll(Specification<Perfume> spec);

    interface LikeCount {
        Long getId();

        Boolean getPriority();

        Long getLikes();
    }

    // 모든 향수의 "먼저 추천"과 지금 찜 수. 관심 없음(DISLIKE)은 세지 않는다.
    @Query(nativeQuery = true, value = """
            select p.id as id, p.priority as priority, count(r.id) as likes
            from perfume p left join perfume_reaction r on r.perfume_id = p.id and r.reaction = 'LIKE'
            group by p.id""")
    List<LikeCount> countLikes();
}
