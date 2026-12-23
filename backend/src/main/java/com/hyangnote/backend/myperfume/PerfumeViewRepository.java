package com.hyangnote.backend.myperfume;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerfumeViewRepository extends JpaRepository<PerfumeView, Long> {

    /** 오래된 기록 지우기. 지운 줄 수. */
    @Modifying
    @Query("delete from PerfumeView v where v.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
