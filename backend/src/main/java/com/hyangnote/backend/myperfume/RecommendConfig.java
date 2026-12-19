package com.hyangnote.backend.myperfume;

import java.io.InputStream;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;

/** 나를 위한 추천 설정 (recommend/recommend_config.json). 가중치는 코드에 적지 않는다. 식은 파일의 description 참고. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecommendConfig(
        @JsonProperty("dislike_weight") double dislikeWeight,
        @JsonProperty("test_half_life") double testHalfLife,
        @JsonProperty("brand_cap") int brandCap,
        @JsonProperty("max_limit") int maxLimit) {

    public static RecommendConfig read(InputStream in) {
        RecommendConfig config = new ObjectMapper().readValue(in, RecommendConfig.class);
        config.validate();
        return config;
    }

    void validate() {
        if (dislikeWeight < 0 || testHalfLife <= 0 || brandCap < 1 || maxLimit < 1) {
            throw new IllegalStateException("dislike_weight ≥ 0, test_half_life > 0, brand_cap ≥ 1, max_limit ≥ 1이어야 합니다.");
        }
    }
}
