package com.hyangnote.backend.taste;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 로그인한 회원의 취향 테스트 결과. 테이블은 V4__create_taste_result.sql. 회원이 탈퇴하면 DB가 함께 지운다(ON DELETE CASCADE).
 * answers는 질문 순서대로 답 id를 ';'로 이어 붙인 값 (예: q1a2;q2a1;...).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TasteResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 30)
    private String typeId;

    @Column(nullable = false, length = 500)
    private String answers;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public TasteResult(Long userId, String typeId, String answers) {
        this.userId = userId;
        this.typeId = typeId;
        this.answers = answers;
        this.createdAt = Instant.now();
    }
}
