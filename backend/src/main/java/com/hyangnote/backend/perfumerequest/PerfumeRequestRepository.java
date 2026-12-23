package com.hyangnote.backend.perfumerequest;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PerfumeRequestRepository extends JpaRepository<PerfumeRequest, Long> {

    Optional<PerfumeRequest> findByRequestKey(String requestKey);

    /** 아직 추가하지 않은 요청 (rejected: 거절한 것만 또는 거절하지 않은 것만), 많이 요청된 순 */
    List<PerfumeRequest> findByRejectedAndPerfumeIdIsNullOrderByRequestCountDescIdAsc(boolean rejected);

    /** 처음이면 새 줄, 같은 요청이 있으면 횟수만 하나 올린다. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into perfume_request (request_key, brand, name, request_count, rejected, created_at)
            values (:key, :brand, :name, 1, false, now())
            on conflict (request_key) do update set request_count = perfume_request.request_count + 1""")
    void add(@Param("key") String key, @Param("brand") String brand, @Param("name") String name);
}
