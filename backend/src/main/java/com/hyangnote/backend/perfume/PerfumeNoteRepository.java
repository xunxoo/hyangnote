package com.hyangnote.backend.perfume;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerfumeNoteRepository extends JpaRepository<PerfumeNote, Long> {

    // id 순서 = CSV에 적힌 순서. 노트 이름도 한 번에 가져온다.
    @EntityGraph(attributePaths = "note")
    List<PerfumeNote> findByPerfumeIdOrderByIdAsc(Long perfumeId);

    // 목록 카드의 대표 노트용: 한 페이지 향수들의 노트를 한 번에
    @EntityGraph(attributePaths = "note")
    List<PerfumeNote> findByPerfumeIdInOrderByIdAsc(Collection<Long> perfumeIds);

    // 추천 계산용: 모든 향수의 노트를 한 번에 가져온다.
    @EntityGraph(attributePaths = "note")
    List<PerfumeNote> findAllByOrderByIdAsc();

    // 바로 지운다. 이어서 같은 노트를 다시 넣어도 unique 제약에 걸리지 않는다
    @Modifying
    @Query("delete from PerfumeNote pn where pn.perfume.id = :perfumeId")
    void deleteByPerfumeId(@Param("perfumeId") Long perfumeId);
}
