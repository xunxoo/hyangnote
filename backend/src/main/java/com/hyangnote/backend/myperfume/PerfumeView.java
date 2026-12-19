package com.hyangnote.backend.myperfume;

import java.time.Instant;
import java.util.UUID;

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

/**
 * 본 향수 기록. 회원이면 userId, 아니면 anonymousId(쿠키의 무작위 번호) 중 하나만 둔다.
 * source: 어디서 들어왔는지 (모르면 null), position: 그 목록에서 몇 번째였는지 (1부터, 모르면 null).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerfumeView {

    /** SEARCH: 향수 찾기, SIMILAR: 비슷한 향수, TASTE: 취향 테스트 결과, HOME: 메인 인기 향수, RECOMMEND: 나를 위한 추천 */
    public enum Source { SEARCH, SIMILAR, TASTE, HOME, RECOMMEND }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    private UUID anonymousId;

    @Column(nullable = false)
    private Long perfumeId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Source source;

    private Integer position;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public PerfumeView(Long userId, UUID anonymousId, Long perfumeId, Source source, Integer position) {
        this.userId = userId;
        this.anonymousId = anonymousId;
        this.perfumeId = perfumeId;
        this.source = source;
        this.position = position;
        this.createdAt = Instant.now();
    }
}
