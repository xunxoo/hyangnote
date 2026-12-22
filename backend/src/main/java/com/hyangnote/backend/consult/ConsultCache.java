package com.hyangnote.backend.consult;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.hyangnote.backend.consult.ConsultRules.Extraction;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultRules.Type;

/** Gemini가 문장에서 뽑은 조건. 같은 문장(공백 정리, 소문자) + 모델 + 프롬프트 버전마다 하나. 목록 값은 ';'로 이어 붙인다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsultCache {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String messageKey;

    @Column(nullable = false, length = 100)
    private String model;

    @Column(nullable = false, length = 20)
    private String promptVersion;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(nullable = false)
    private String want;

    @Column(nullable = false)
    private String avoid;

    @Column(nullable = false, length = 100)
    private String seasons;

    @Column(nullable = false, length = 100)
    private String unsupported;

    @Column(nullable = false, length = 10)
    private String target;

    @Column(nullable = false)
    private Instant createdAt;

    public ConsultCache(String messageKey, String model, String promptVersion, Extraction e) {
        this.messageKey = messageKey;
        this.model = model;
        this.promptVersion = promptVersion;
        refresh(e);
    }

    /** 오래된 답을 새 답으로 바꾼다. */
    public void refresh(Extraction e) {
        this.type = e.type().name();
        this.want = String.join(";", e.conditions().want());
        this.avoid = String.join(";", e.conditions().avoid());
        this.seasons = String.join(";", e.conditions().seasons());
        this.unsupported = String.join(";", e.unsupported().stream().map(Enum::name).toList());
        this.target = e.target().name();
        this.createdAt = Instant.now();
    }

    /** 저장할 때 이미 검사한 값이지만, 목록이 바뀌었을 수 있어 다시 거른다. */
    public Extraction extraction() {
        return ConsultRules.clean(Type.valueOf(type), split(want), split(avoid), split(seasons), split(unsupported),
                Target.valueOf(target));
    }

    static List<String> split(String joined) {
        return joined.isEmpty() ? List.of() : Arrays.asList(joined.split(";"));
    }
}
