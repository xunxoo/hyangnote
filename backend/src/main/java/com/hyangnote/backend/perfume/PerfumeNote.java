package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * 향수와 노트를 잇는 연결 테이블. 어느 단계(탑/미들/베이스)에 들어가는지도 함께 저장한다.
 * 향수 하나에 노트가 여러 개, 노트 하나가 여러 향수에 쓰이는 "다대다" 관계라서 따로 둔다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"perfume_id", "note_id", "position"}))
public class PerfumeNote {

    /** UNSTAGED: 공식 정보가 노트를 탑/미들/베이스로 나누지 않은 경우(단계 없음). */
    public enum Position { TOP, MIDDLE, BASE, UNSTAGED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "perfume_id")
    private Perfume perfume;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "note_id")
    private Note note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Position position;

    public PerfumeNote(Perfume perfume, Note note, Position position) {
        this.perfume = perfume;
        this.note = note;
        this.position = position;
    }
}
