package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 미리 계산해 둔 비슷한 향수. 향수마다 상위 20개를 저장한다.
 * 저장은 SimilarPerfumeService가 JDBC로 한꺼번에 하므로, 이 엔티티는 테이블 정의와 조회용이다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "similar_perfume", uniqueConstraints = @UniqueConstraint(columnNames = {"perfume_id", "rank_no"}))
public class SimilarPerfume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "perfume_id")
    private Perfume perfume;

    /** 추천 향수 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "similar_perfume_id")
    private Perfume similar;

    /** 1부터 시작하는 순위 */
    @Column(name = "rank_no", nullable = false)
    private int rank;

    @Column(nullable = false)
    private double score;

    /** 두 향수에 함께 있는 노트 (한글, 드문 노트 먼저, ';'로 구분). 없으면 빈 문자열. */
    @Column(nullable = false, length = 2000)
    private String overlapNotes;
}
