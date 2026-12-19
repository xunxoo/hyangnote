package com.hyangnote.backend.taste;

import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.ObjectMapper;

/**
 * 취향 테스트 설정. analysis/04_taste_types.ipynb가 만든 taste_config.json을 그대로 읽는다.
 * 칸 이름, 덩어리 가중치, 유형 중심값, 대표 향수, 질문·답 점수표는 모두 이 파일에 있고 코드에는 적지 않는다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TasteConfig(
        Map<String, List<String>> features,
        @JsonProperty("block_weights") Map<String, Double> blockWeights,
        List<Type> types,
        List<Question> questions,
        List<Example> examples,
        Recommend recommend) {

    /** 추천 향수 수와 같은 브랜드 최대 개수. 결과 유형의 대표 향수는 추천에서 뺀다. */
    public record Recommend(int count, @JsonProperty("brand_cap") int brandCap) {
    }

    /** 특징을 이어 붙이는 순서 (노트북의 BLOCKS와 같다). */
    static final List<String> BLOCKS = List.of("family", "character", "season");

    /** centroid: family, character, season 칸을 순서대로 이어 붙인 유형 중심값. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Type(String id, String name, String description,
            @JsonProperty("representative_perfumes") List<PerfumeRef> representativePerfumes, double[] centroid) {
    }

    /** 향수는 DB id가 아니라 브랜드·이름·농도로 가리킨다. 농도가 없는 향수는 "". */
    public record PerfumeRef(String brand, String name, String concentration) {
    }

    public record Question(String id, String text, List<Answer> answers) {
    }

    /** scores: 덩어리(family 등) → 칸 이름 → 점수. weight: 답 세기. */
    public record Answer(String id, String text, double weight, Map<String, Map<String, Double>> scores) {
    }

    /** 노트북이 계산한 정답: 이 답들을 고르면 이 유형이 나와야 한다. */
    public record Example(List<String> answers, String type) {
    }

    /** JSON을 읽고, 계산에 필요한 값이 빠졌거나 어긋나면 바로 실패한다 (잘못된 파일로 엉뚱한 결과를 내지 않도록). */
    public static TasteConfig read(InputStream in) {
        TasteConfig config = new ObjectMapper().readValue(in, TasteConfig.class);
        config.validate();
        return config;
    }

    int width() {
        return BLOCKS.stream().mapToInt(b -> features.get(b).size()).sum();
    }

    void validate() {
        if (features == null || !features.keySet().equals(Set.copyOf(BLOCKS))) {
            throw new IllegalStateException("features에는 " + BLOCKS + "가 모두 있어야 합니다.");
        }
        if (blockWeights == null || !blockWeights.keySet().equals(Set.copyOf(BLOCKS))) {
            throw new IllegalStateException("block_weights에는 " + BLOCKS + "가 모두 있어야 합니다.");
        }
        if (recommend == null || recommend.count() < 1 || recommend.brandCap() < 1) {
            throw new IllegalStateException("recommend의 count와 brand_cap은 1 이상이어야 합니다.");
        }
        if (types == null || types.isEmpty() || questions == null || questions.isEmpty()) {
            throw new IllegalStateException("types와 questions가 비어 있습니다.");
        }
        Set<String> typeIds = new HashSet<>();
        for (Type t : types) {
            if (!typeIds.add(t.id())) {
                throw new IllegalStateException("유형 id가 겹칩니다: " + t.id());
            }
            if (t.centroid() == null || t.centroid().length != width()) {
                throw new IllegalStateException("유형 " + t.id() + "의 centroid 길이가 칸 수(" + width() + ")와 다릅니다.");
            }
        }
        Set<String> answerIds = new HashSet<>();
        for (Question q : questions) {
            if (q.answers() == null || q.answers().isEmpty()) {
                throw new IllegalStateException("질문 " + q.id() + "에 답이 없습니다.");
            }
            for (Answer a : q.answers()) {
                if (!answerIds.add(a.id())) {
                    throw new IllegalStateException("답 id가 겹칩니다: " + a.id());
                }
                for (Map.Entry<String, Map<String, Double>> e : a.scores().entrySet()) {
                    List<String> columns = features.get(e.getKey());
                    if (columns == null || !columns.containsAll(e.getValue().keySet())) {
                        throw new IllegalStateException("답 " + a.id() + "에 모르는 칸이 있습니다: " + e);
                    }
                }
            }
        }
    }
}
