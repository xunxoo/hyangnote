package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerfumeNoteRepository extends JpaRepository<PerfumeNote, Long> {

    // id 순서 = CSV에 적힌 순서. 노트 이름도 한 번에 가져온다.
    @EntityGraph(attributePaths = "note")
    List<PerfumeNote> findByPerfumeIdOrderByIdAsc(Long perfumeId);

    // 추천 계산용: 모든 향수의 노트를 한 번에 가져온다.
    @EntityGraph(attributePaths = "note")
    List<PerfumeNote> findAllByOrderByIdAsc();
}
