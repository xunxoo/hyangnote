package com.hyangnote.backend.consult;

import java.time.Instant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsultLogRepository extends JpaRepository<ConsultLog, Long> {

    /** 오래된 기록 지우기. 지운 줄 수. */
    @Modifying
    @Query("delete from ConsultLog l where l.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
