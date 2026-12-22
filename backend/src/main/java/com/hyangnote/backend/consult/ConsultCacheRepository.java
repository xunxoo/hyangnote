package com.hyangnote.backend.consult;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsultCacheRepository extends JpaRepository<ConsultCache, Long> {

    Optional<ConsultCache> findByMessageKeyAndModelAndPromptVersion(String messageKey, String model, String promptVersion);

    /** 오래된 답 지우기. 지운 줄 수. */
    @Modifying
    @Query("delete from ConsultCache c where c.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
