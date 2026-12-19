package com.hyangnote.backend.myperfume;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerfumeViewRepository extends JpaRepository<PerfumeView, Long> {

    /** 최근 본 향수 id (같은 향수는 마지막으로 본 때 한 번만). */
    @Query(nativeQuery = true, value = """
            select perfume_id from perfume_view where user_id = :userId
            group by perfume_id order by max(created_at) desc, max(id) desc limit :limit""")
    List<Long> findRecentPerfumeIds(@Param("userId") Long userId, @Param("limit") int limit);

    /** 오래된 기록 지우기. 지운 줄 수. */
    @Modifying
    @Query("delete from PerfumeView v where v.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
