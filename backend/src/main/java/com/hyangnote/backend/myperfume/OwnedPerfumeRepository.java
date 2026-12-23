package com.hyangnote.backend.myperfume;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OwnedPerfumeRepository extends JpaRepository<OwnedPerfume, Long> {

    @Query("select o.perfumeId from OwnedPerfume o where o.userId = :userId order by o.createdAt desc, o.id desc")
    List<Long> findPerfumeIds(@Param("userId") Long userId);

    /** 이미 있으면 그대로 둔다. 두 번 빨리 눌러도 줄이 겹치지 않게 DB가 한 번에 처리한다. */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into owned_perfume (user_id, perfume_id, created_at) values (:userId, :perfumeId, now())
            on conflict (user_id, perfume_id) do nothing""")
    void add(@Param("userId") Long userId, @Param("perfumeId") Long perfumeId);

    @Modifying
    @Query("delete from OwnedPerfume o where o.userId = :userId and o.perfumeId = :perfumeId")
    void deleteMine(@Param("userId") Long userId, @Param("perfumeId") Long perfumeId);
}
