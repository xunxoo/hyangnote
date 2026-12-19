package com.hyangnote.backend.myperfume;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원의 향수 반응. 회원 + 향수마다 하나. 테이블은 V5__create_my_perfumes.sql (저장은 Repository의 upsert). */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerfumeReaction {

    public enum Reaction { LIKE, DISLIKE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long perfumeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Reaction reaction;

    @Column(nullable = false)
    private Instant createdAt;
}
