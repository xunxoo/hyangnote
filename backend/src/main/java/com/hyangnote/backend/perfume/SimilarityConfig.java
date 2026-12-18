package com.hyangnote.backend.perfume;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;

/**
 * 비슷한 향수 계산 설정. analysis/ 노트북이 만든 JSON 파일을 그대로 읽는다.
 * - method "F": 노트 TF-IDF + 노트 묶음 코사인 + 향 계열 보너스 (analysis/similarity_config.json)
 * - method "G": 특징 8개 × 학습한 가중치 + intercept (analysis/similarity_config_learned.json)
 * 가중치는 코드에 적지 않는다. 파일만 바꾸면 방식이 바뀐다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SimilarityConfig(
        String method,
        @JsonProperty("note_weight") Map<String, Double> noteWeight,
        @JsonProperty("family_group") FamilyGroup familyGroup,
        @JsonProperty("family_bonus") FamilyBonus familyBonus,
        @JsonProperty("brand_cap") int brandCap,
        @JsonProperty("exclude_variants") boolean excludeVariants,
        Double intercept,
        List<Feature> features) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FamilyGroup(double alpha) {
    }

    public record FamilyBonus(
            @JsonProperty("same_main_family") double sameMainFamily,
            @JsonProperty("any_family_overlap") double anyFamilyOverlap) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feature(String name, double weight) {
    }

    static final Set<String> NOTE_POSITIONS = Set.of("top", "middle", "base", "unstaged");
    static final Set<String> G_FEATURES = Set.of("top_overlap", "middle_overlap", "base_overlap", "all_note_overlap",
            "group_overlap", "same_main_family", "secondary_family_overlap", "note_count_diff");

    /** JSON을 읽고, 계산에 필요한 값이 빠졌으면 바로 실패한다 (잘못된 파일로 엉뚱한 추천을 저장하지 않도록). */
    public static SimilarityConfig read(InputStream in) {
        SimilarityConfig config = new ObjectMapper().readValue(in, SimilarityConfig.class);
        config.validate();
        return config;
    }

    void validate() {
        if (brandCap < 1) {
            throw new IllegalStateException("brand_cap은 1 이상이어야 합니다: " + brandCap);
        }
        if ("F".equals(method)) {
            if (noteWeight == null || !noteWeight.keySet().equals(NOTE_POSITIONS)) {
                throw new IllegalStateException("F 설정의 note_weight에는 " + NOTE_POSITIONS + "가 모두 있어야 합니다.");
            }
            if (familyGroup == null || familyBonus == null) {
                throw new IllegalStateException("F 설정에 family_group 또는 family_bonus가 없습니다.");
            }
        } else if ("G".equals(method)) {
            if (intercept == null || features == null || features.isEmpty()) {
                throw new IllegalStateException("G 설정에 intercept 또는 features가 없습니다.");
            }
            for (Feature f : features) {
                if (!G_FEATURES.contains(f.name())) {
                    throw new IllegalStateException("모르는 특징: " + f.name());
                }
            }
        } else {
            throw new IllegalStateException("모르는 계산 방식: " + method + " (F 또는 G만 지원)");
        }
    }
}
