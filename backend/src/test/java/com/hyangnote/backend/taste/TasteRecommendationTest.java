package com.hyangnote.backend.taste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.taste.TasteCalculator.Pick;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 파이썬 노트북과 Java가 같은 추천 10개를 내는지 확인한다.
 * 정답 파일(src/test/resources/taste/expected_recommendations.json)은 analysis/04_taste_types.ipynb 7번 칸이 만든다.
 * 향수 특징은 서버처럼 노트 묶음 개수·향 느낌·계절로 만들되, DB 대신 실제 CSV를 CSV 순서(= DB id 순서)로 읽는다.
 */
class TasteRecommendationTest {

    // 같은 식을 계산 순서만 다르게 하므로 부동소수점 오차 정도만 허용한다
    static final double SCORE_TOLERANCE = 1e-9;

    @Test
    void 예시_답의_추천_10개가_파이썬과_순서와_점수까지_같다() throws IOException {
        TasteConfig config = TasteCalculatorTest.serviceConfig();
        TasteCalculator calc = new TasteCalculator(config);

        Map<String, String> familyOfNote = new HashMap<>();
        for (List<String> c : readCsv("data/notes_dictionary.csv")) {
            familyOfNote.put(c.get(1), c.get(2));   // 한글 노트 이름 → 노트 묶음
        }
        List<List<String>> rows = readCsv("data/perfumes.csv");
        double[][] features = new double[rows.size()][];
        List<String> brands = new ArrayList<>();
        Map<String, Integer> indexByKey = new HashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            List<String> c = rows.get(i);
            Map<String, Integer> familyCounts = new HashMap<>();
            for (int tier = 4; tier <= 7; tier++) {   // top, middle, base, unstaged: 단계마다 따로 센다
                for (String note : split(c.get(tier))) {
                    String family = familyOfNote.get(note);
                    if (family != null) {
                        familyCounts.merge(family, 1, Integer::sum);
                    }
                }
            }
            features[i] = TasteCalculator.l2(calc.perfumeFeatures(familyCounts, split(c.get(11)), split(c.get(12))));
            brands.add(c.get(0));
            indexByKey.put(key(c.get(0), c.get(1), c.get(2)), i);
        }

        JsonNode expected;
        try (InputStream in = new ClassPathResource("taste/expected_recommendations.json").getInputStream()) {
            expected = new ObjectMapper().readTree(in);
        }
        assertThat(expected.size()).isGreaterThanOrEqualTo(10);
        for (JsonNode example : expected) {
            List<String> answers = new ArrayList<>();
            example.get("answers").forEach(a -> answers.add(a.asString()));
            double[] user = calc.userFeatures(answers);
            TasteConfig.Type type = config.types().get(calc.typeIndex(user));
            assertThat(type.id()).isEqualTo(example.get("type").asString());

            Set<Integer> representatives = new HashSet<>();
            type.representativePerfumes().forEach(p -> representatives.add(indexByKey.get(key(p.brand(), p.name(), p.concentration()))));
            List<Pick> actual = TasteCalculator.recommend(user, features, brands, representatives,
                    config.recommend().count(), config.recommend().brandCap());

            JsonNode recs = example.get("recommendations");
            assertThat(actual).hasSize(recs.size());
            double[] u = TasteCalculator.l2(user);
            for (int r = 0; r < recs.size(); r++) {
                JsonNode e = recs.get(r);
                String where = type.id() + " " + String.join(",", answers) + " " + (r + 1) + "위";
                assertThat(actual.get(r).score()).as(where).isCloseTo(e.get("score").asDouble(), within(SCORE_TOLERANCE));
                int expectedIndex = indexByKey.get(key(e.get("brand").asString(), e.get("name").asString(),
                        e.get("concentration").asString()));
                // 특징이 똑같은 향수(점수 동점)는 마지막 자리 오차로 순서가 바뀔 수 있다. 그때만 다른 향수를 허용한다
                if (actual.get(r).index() != expectedIndex) {
                    assertThat(dot(u, features[expectedIndex])).as(where + " (동점이 아닌데 순서가 다름)")
                            .isCloseTo(actual.get(r).score(), within(SCORE_TOLERANCE));
                }
            }
        }
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += a[i] * b[i];
        }
        return s;
    }

    private static String key(String brand, String name, String concentration) {
        return brand + "\n" + name + "\n" + concentration;
    }

    private static List<String> split(String joined) {
        return joined.isEmpty() ? List.of() : List.of(joined.split(";"));
    }

    private static List<List<String>> readCsv(String path) throws IOException {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            return br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).toList();
        }
    }
}
