package com.hyangnote.backend.taste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.taste.TasteConfig.Example;

import tools.jackson.databind.ObjectMapper;

/**
 * 파이썬 노트북과 Java가 같은 유형을 내는지 확인한다.
 * 정답은 taste_config.json의 examples (노트북이 계산한 답 → 유형 29개: 유형별로 고른 답 9개 + 무작위 응답자 20명).
 */
class TasteCalculatorTest {

    static TasteConfig serviceConfig() throws IOException {
        try (InputStream in = new ClassPathResource(TasteService.CONFIG_PATH).getInputStream()) {
            return TasteConfig.read(in);
        }
    }

    @Test
    void 서비스가_읽는_설정은_analysis의_원본과_같다() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream copy = new ClassPathResource(TasteService.CONFIG_PATH).getInputStream();
                InputStream original = new FileInputStream("../analysis/taste_config.json")) {
            assertThat(mapper.readTree(copy)).as("analysis/taste_config.json을 다시 복사하세요")
                    .isEqualTo(mapper.readTree(original));
        }
    }

    @Test
    void 예시_29개의_유형이_파이썬과_같다() throws IOException {
        TasteConfig config = serviceConfig();
        TasteCalculator calc = new TasteCalculator(config);
        assertThat(config.examples()).hasSize(29);
        for (Example e : config.examples()) {
            String type = config.types().get(calc.typeIndex(calc.userFeatures(e.answers()))).id();
            assertThat(type).as(String.join(",", e.answers())).isEqualTo(e.type());
        }
    }

    @Test
    void 대표_향수는_모두_실제_향수_CSV에_하나씩_있다() throws IOException {
        Map<String, Integer> count = new java.util.HashMap<>();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(
                new ClassPathResource("data/perfumes.csv").getInputStream(), StandardCharsets.UTF_8))) {
            br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine)
                    .forEach(c -> count.merge(c.get(0) + "|" + c.get(1) + "|" + c.get(2), 1, Integer::sum));
        }
        for (TasteConfig.Type t : serviceConfig().types()) {
            assertThat(t.representativePerfumes()).as(t.id()).hasSize(5);
            for (TasteConfig.PerfumeRef p : t.representativePerfumes()) {
                assertThat(count.get(p.brand() + "|" + p.name() + "|" + p.concentration())).as(t.id() + " " + p).isEqualTo(1);
            }
        }
    }

    @Test
    void 답을_보낸_순서가_달라도_결과가_같다() throws IOException {
        TasteCalculator calc = new TasteCalculator(serviceConfig());
        List<String> answers = serviceConfig().examples().get(0).answers();
        List<String> reversed = new ArrayList<>(answers);
        java.util.Collections.reverse(reversed);   // Java 17이라 List.reversed()가 없다
        assertThat(calc.userFeatures(reversed)).isEqualTo(calc.userFeatures(answers));
        assertThat(calc.sorted(reversed)).isEqualTo(answers);
    }

    @Test
    void 빠진_질문_겹친_질문_모르는_답은_거부한다() throws IOException {
        TasteCalculator calc = new TasteCalculator(serviceConfig());
        List<String> answers = serviceConfig().examples().get(0).answers();

        assertThatThrownBy(() -> calc.userFeatures(answers.subList(1, answers.size())))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("모든 질문");
        List<String> twice = new ArrayList<>(answers);
        twice.set(1, "q1a1".equals(answers.get(0)) ? "q1a2" : "q1a1");   // 1번 질문에 답 둘, 2번 질문은 빠짐
        assertThatThrownBy(() -> calc.userFeatures(twice))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("q1");
        List<String> unknown = new ArrayList<>(answers);
        unknown.set(0, "q1a99");
        assertThatThrownBy(() -> calc.userFeatures(unknown))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("q1a99");
    }

    @Test
    void 추천은_점수_순서이고_뺄_향수를_빼고_같은_브랜드는_최대_brandCap개() {
        double[][] perfumes = { { 1, 0 }, { 0.9, 0.1 }, { 0.8, 0.2 }, { 0, 1 } };
        List<String> brands = List.of("A", "A", "A", "B");
        double[][] unit = java.util.Arrays.stream(perfumes).map(TasteCalculator::l2).toArray(double[][]::new);
        double[] user = { 1, 0 };

        assertThat(indexes(TasteCalculator.recommend(user, unit, brands, java.util.Set.of(), 3, 2))).containsExactly(0, 1, 3);
        assertThat(indexes(TasteCalculator.recommend(user, unit, brands, java.util.Set.of(), 2, 5))).containsExactly(0, 1);
        assertThat(indexes(TasteCalculator.recommend(user, unit, brands, java.util.Set.of(0), 3, 2))).containsExactly(1, 2, 3);
        assertThat(TasteCalculator.recommend(user, unit, brands, java.util.Set.of(), 1, 2).get(0).score()).isEqualTo(1.0);
    }

    private static List<Integer> indexes(List<TasteCalculator.Pick> picks) {
        return picks.stream().map(TasteCalculator.Pick::index).toList();
    }

    @Test
    void 칸이_맞지_않는_설정은_읽지_않는다() {
        String base = """
                {"features": {"family": ["Wood"], "character": ["woody"], "season": ["autumn"]},
                 "block_weights": {"family": 3, "character": 0.7, "season": 0.5}, "recommend": {"count": 10, "brand_cap": 2},
                 "types": [{"id": "woody", "name": "n", "description": "d", "representative_perfumes": [], "centroid": %s}],
                 "questions": [{"id": "q1", "text": "t", "answers": [{"id": "q1a1", "text": "a", "weight": 1,
                   "scores": {"family": {%s: 1}}}]}]}
                """;
        assertThat(read(base.formatted("[1, 0, 0]", "\"Wood\"")).types()).hasSize(1);
        assertThatThrownBy(() -> read(base.formatted("[1, 0]", "\"Wood\"")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("centroid");
        assertThatThrownBy(() -> read(base.formatted("[1, 0, 0]", "\"Rose\"")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("모르는 칸");
    }

    @Test
    void 향수_특징은_설정에_없는_칸을_버린다() throws IOException {
        TasteCalculator calc = new TasteCalculator(serviceConfig());
        assertThat(calc.perfumeFeatures(Map.of("Wood", 2), List.of("woody", "없는느낌"), List.of("autumn")))
                .isEqualTo(calc.perfumeFeatures(Map.of("Wood", 2), List.of("woody"), List.of("autumn")));
    }

    private static TasteConfig read(String json) {
        return TasteConfig.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }
}
