package com.hyangnote.backend.myperfume;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerfumeReactionRepository extends JpaRepository<PerfumeReaction, Long> {

    List<PerfumeReaction> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    /** 있으면 반응을 바꾸고, 없으면 넣는다. 두 번 빨리 눌러도 줄이 겹치지 않게 DB가 한 번에 처리한다. */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into perfume_reaction (user_id, perfume_id, reaction, created_at) values (:userId, :perfumeId, :reaction, now())
            on conflict (user_id, perfume_id) do update set reaction = excluded.reaction, created_at = excluded.created_at""")
    void upsert(@Param("userId") Long userId, @Param("perfumeId") Long perfumeId, @Param("reaction") String reaction);

    @Modifying
    @Query("delete from PerfumeReaction r where r.userId = :userId and r.perfumeId = :perfumeId")
    void deleteMine(@Param("userId") Long userId, @Param("perfumeId") Long perfumeId);
}
