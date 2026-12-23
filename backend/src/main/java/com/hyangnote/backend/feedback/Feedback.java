package com.hyangnote.backend.feedback;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;

/** 추천이 마음에 들었는지. 누가 답했는지와 상담 문장은 남기지 않는다. 테이블은 V9. */
@Entity
@Table(name = "recommendation_feedback")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Feedback {

    /** TASTE: 취향 테스트 결과, CONSULT: 향 상담 결과, HOME: 메인의 나를 위한 추천 */
    public enum Feature { TASTE, CONSULT, HOME }

    /** 답한 추천 결과. typeId는 TASTE와 HOME, conditions와 target은 CONSULT에만 있다 (없으면 null). */
    public record Shown(Feature feature, String typeId, Conditions conditions, Target target, List<Long> perfumeIds) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Feature feature;

    @Column(nullable = false)
    private boolean good;

    @Column(nullable = false)
    private String perfumeIds;

    @Column(length = 50)
    private String typeId;

    private String want;

    private String avoid;

    @Column(length = 100)
    private String seasons;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Target target;

    @Column(nullable = false, updatable = false)
    private LocalDate createdOn;

    public Feedback(Shown shown, boolean good, LocalDate createdOn) {
        this.feature = shown.feature();
        this.good = good;
        this.perfumeIds = shown.perfumeIds().stream().map(String::valueOf).collect(Collectors.joining(";"));
        this.typeId = shown.typeId();
        if (shown.conditions() != null) {
            this.want = String.join(";", shown.conditions().want());
            this.avoid = String.join(";", shown.conditions().avoid());
            this.seasons = String.join(";", shown.conditions().seasons());
        }
        this.target = shown.target();
        this.createdOn = createdOn;
    }

    /** 상담 결과가 아니면 null */
    public Conditions conditions() {
        return want == null ? null : new Conditions(split(want), split(avoid), split(seasons));
    }

    static List<String> split(String joined) {
        return joined.isEmpty() ? List.of() : List.of(joined.split(";"));
    }
}
