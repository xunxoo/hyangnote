package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.perfume.PerfumeNote.Position;
import com.hyangnote.backend.perfume.SimilarityCalculator.Item;
import com.hyangnote.backend.perfume.SimilarityCalculator.Match;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 파이썬 노트북과 Java가 같은 추천을 내는지 확인한다.
 * 정답 파일(src/test/resources/similarity/expected_*_top10.json)은 analysis/02, 03 노트북 마지막 칸이 만든다.
 * 데이터는 실제 data/perfumes.csv, 설정은 analysis/ 폴더의 원본 JSON을 쓴다.
 * (서비스가 읽는 backend 리소스 설정은 나중에 G로 바뀔 수 있어서, 방식별 원본 파일로 검사한다)
 */
class SimilarityCalculatorTest {

    // 점수는 같은 식을 계산 순서만 다르게 하므로 부동소수점 오차 정도만 허용한다
    static final double SCORE_TOLERANCE = 1e-9;

    @Test
    void F_방식은_파이썬_노트북과_상위_10개와_점수가_같다() throws IOException {
        assertSameAsPython("../analysis/similarity_config.json", "similarity/expected_f_top10.json");
    }

    @Test
    void G_방식도_설정_파일만_바꾸면_파이썬_노트북과_같다() throws IOException {
        assertSameAsPython("../analysis/similarity_config_learned.json", "similarity/expected_g_top10.json");
    }

    @Test
    void 서비스가_읽는_설정_파일은_올바른_형식이다() throws IOException {
        try (InputStream in = new ClassPathResource(SimilarPerfumeService.CONFIG_PATH).getInputStream()) {
            assertThat(SimilarityConfig.read(in).method()).isIn("F", "G");
        }
    }

    @Test
    void 모르는_방식이나_빠진_값이_있으면_설정을_읽지_않는다() {
        assertThatThrownBy(() -> read("{\"method\": \"Z\", \"brand_cap\": 2, \"exclude_variants\": true}"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Z");
        assertThatThrownBy(() -> read("{\"method\": \"F\", \"brand_cap\": 2, \"exclude_variants\": true}"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> read("{\"method\": \"G\", \"brand_cap\": 2, \"exclude_variants\": true, \"intercept\": 0,"
                + " \"features\": [{\"name\": \"brand_same\", \"weight\": 1}]}"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("brand_same");
    }

    @Test
    void 다른_버전_규칙은_노트북과_같다() {
        assertThat(isVariant("Very Good Girl", "Very Good Girl Elixir")).isTrue();
        assertThat(isVariant("Supremacy Collectors Edition", "Supremacy Collector's Edition")).isTrue();
        assertThat(isVariant("Oud Wood", "Oud Minérale")).isFalse();
        assertThat(isVariant("Sauvage", "Sauvagerie")).isFalse();   // 단어 단위로만
    }

    private static boolean isVariant(String a, String b) {
        return SimilarityCalculator.isVariant(SimilarityCalculator.normalize(a), SimilarityCalculator.normalize(b));
    }

    private static SimilarityConfig read(String json) {
        return SimilarityConfig.read(new java.io.ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertSameAsPython(String configPath, String expectedPath) throws IOException {
        SimilarityConfig config;
        try (InputStream in = new FileInputStream(configPath)) {
            config = SimilarityConfig.read(in);
        }
        List<Item> items = readPerfumes();
        List<List<Match>> top = SimilarityCalculator.topMatches(items, readNoteGroups(), config, 10);

        JsonNode expected;
        try (InputStream in = new ClassPathResource(expectedPath).getInputStream()) {
            expected = new ObjectMapper().readTree(in);
        }
        assertThat(expected.size()).isEqualTo(5);
        for (JsonNode perfume : expected) {
            int i = indexOf(items, perfume.get("brand").asString(), perfume.get("name").asString());
            List<Match> actual = top.get(i);
            JsonNode recs = perfume.get("recommendations");
            assertThat(actual).hasSize(recs.size());
            for (int r = 0; r < recs.size(); r++) {
                Item item = items.get(actual.get(r).index());
                String where = perfume.get("name").asString() + " " + (r + 1) + "위";
                assertThat(item.brand() + " — " + item.name()).as(where)
                        .isEqualTo(recs.get(r).get("brand").asString() + " — " + recs.get(r).get("name").asString());
                assertThat(actual.get(r).score()).as(where)
                        .isCloseTo(recs.get(r).get("score").asDouble(), within(SCORE_TOLERANCE));
            }
        }
    }

    private static int indexOf(List<Item> items, String brand, String name) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).brand().equals(brand) && items.get(i).name().equals(name)) {
                return i;
            }
        }
        throw new AssertionError("CSV에 없는 향수: " + brand + " " + name);
    }

    /** perfumes.csv를 CSV 순서 그대로 읽는다 (서버에서는 DB id 순서 = CSV 순서). */
    static List<Item> readPerfumes() throws IOException {
        List<Item> items = new ArrayList<>();
        for (List<String> c : readCsv("data/perfumes.csv")) {
            Map<Position, List<String>> notes = new EnumMap<>(Position.class);
            Position[] positions = { Position.TOP, Position.MIDDLE, Position.BASE, Position.UNSTAGED };
            for (int p = 0; p < positions.length; p++) {
                List<String> names = c.get(4 + p).isEmpty() ? List.of() : List.of(c.get(4 + p).split(";"));
                if (!names.isEmpty()) {
                    notes.put(positions[p], names);
                }
            }
            items.add(new Item(c.get(0), c.get(1), blankToNull(c.get(9)), blankToNull(c.get(10)), notes));
        }
        return items;
    }

    static Map<String, String> readNoteGroups() throws IOException {
        Map<String, String> groups = new HashMap<>();
        for (List<String> c : readCsv("data/notes_dictionary.csv")) {
            groups.put(c.get(1), c.get(2));
        }
        return groups;
    }

    private static List<List<String>> readCsv(String path) throws IOException {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            return br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).toList();
        }
    }

    private static String blankToNull(String s) {
        return s.isBlank() ? null : s;
    }
}
