package com.hyangnote.backend.taste;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TasteResultRepository extends JpaRepository<TasteResult, Long> {

    // 같은 시각이면 나중에 저장한 것(id가 큰 것)
    Optional<TasteResult> findFirstByUserIdOrderByCreatedAtDescIdDesc(Long userId);
}
