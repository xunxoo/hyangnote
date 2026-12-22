package com.hyangnote.backend.consult;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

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

import com.hyangnote.backend.consult.ConsultRules.Extraction;

/** 향 상담 기록 (추천을 고치려고 남긴다). 회원 번호나 방문자 번호는 남기지 않는다. 90일 뒤 ConsultCleanup이 지운다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsultLog {

    /** GEMINI: 새로 받은 답, CACHE: 저장해 둔 답, RULE: 변환표(대체 방식) */
    public enum Method { GEMINI, CACHE, RULE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String message;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(nullable = false)
    private String want;

    @Column(nullable = false)
    private String avoid;

    @Column(nullable = false, length = 100)
    private String seasons;

    @Column(nullable = false, length = 10)
    private String target;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Method method;

    @Column(nullable = false, length = 100)
    private String perfumeIds;

    @Column(nullable = false)
    private int elapsedMs;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public ConsultLog(String message, Extraction e, Method method, List<Long> perfumeIds, int elapsedMs) {
        this.message = message;
        this.type = e.type().name();
        this.want = String.join(";", e.conditions().want());
        this.avoid = String.join(";", e.conditions().avoid());
        this.seasons = String.join(";", e.conditions().seasons());
        this.target = e.target().name();
        this.method = method;
        this.perfumeIds = perfumeIds.stream().map(String::valueOf).collect(Collectors.joining(";"));
        this.elapsedMs = elapsedMs;
        this.createdAt = Instant.now();
    }
}
