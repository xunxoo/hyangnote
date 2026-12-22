package com.hyangnote.backend.consult;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.ConsultPicker.Candidate;
import com.hyangnote.backend.consult.ConsultPicker.Picked;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 파이썬 노트북과 Java가 같은 향수 3개를 고르는지 확인한다.
 * 정답 파일(src/test/resources/consult/expected_consult.json)은 analysis/05_gift_search.ipynb 14번이 만든다
 * (서비스와 같은 프롬프트로 저장한 Gemini 조건, 3개, 같은 브랜드 1개, 받는 사람 성별 포함). 향수는 DB 대신 실제 CSV를 CSV 순서(= DB id 순서)로 읽는다.
 */
class ConsultPickerTest {

    @Test
    void 저장한_조건으로_고른_향수가_파이썬과_같고_피할_향은_없다() throws IOException {
        List<List<String>> rows = readCsv();
        List<Candidate> candidates = new ArrayList<>();
        List<Integer> ranks = new ArrayList<>();
        List<String> brands = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (List<String> c : rows) {
            candidates.add(new Candidate(split(c.get(11)), split(c.get(12)), c.get(0), ConsultRules.nameGender(c.get(1), c.get(17))));
            ranks.add(c.get(15).isEmpty() ? null : Integer.valueOf(c.get(15)));
            brands.add(c.get(0));
            names.add(c.get(1));
        }
        List<Integer> popular = ConsultPicker.popularOrder(ranks, brands, names);

        JsonNode expected;
        try (InputStream in = new ClassPathResource("consult/expected_consult.json").getInputStream()) {
            expected = new ObjectMapper().readTree(in);
        }
        assertThat(expected.size()).isGreaterThanOrEqualTo(5);
        for (JsonNode example : expected) {
            Conditions conditions = new Conditions(strings(example.get("want")), strings(example.get("avoid")),
                    strings(example.get("seasons")));
            Picked picked = ConsultPicker.pick(candidates, popular, conditions, Target.valueOf(example.get("target").asString()),
                    ConsultService.COUNT,
                    ConsultService.BRAND_CAP);
            List<String> actual = picked.indices().stream()
                    .map(i -> rows.get(i).get(0) + " / " + rows.get(i).get(1) + " / " + rows.get(i).get(2)).toList();
            List<String> want = new ArrayList<>();
            example.get("perfumes").forEach(p -> want.add(p.get("brand").asString() + " / " + p.get("name").asString()
                    + " / " + p.get("concentration").asString()));
            assertThat(actual).as("문장 " + example.get("id").asInt()).isEqualTo(want);
            for (int i : picked.indices()) {
                assertThat(candidates.get(i).character().stream().filter(conditions.avoid()::contains)).as("피할 향").isEmpty();
            }
        }
    }

    @Test
    void 계절을_풀어도_피할_향은_넣지_않고_같은_브랜드는_하나만() {
        // 봄 향수는 모두 sweet(피할 향)이라, 계절을 풀어야 3개를 채울 수 있다
        List<Candidate> candidates = List.of(
                new Candidate(Set.of("floral", "sweet"), Set.of("spring"), "A"),
                new Candidate(Set.of("floral", "sweet", "fresh"), Set.of("spring"), "B"),
                new Candidate(Set.of("floral", "fresh"), Set.of("summer"), "C"),
                new Candidate(Set.of("floral"), Set.of("winter"), "C"),
                new Candidate(Set.of("fresh"), Set.of("autumn"), "D"),
                new Candidate(Set.of("sweet"), Set.of("winter"), "E"));
        List<Integer> popular = List.of(0, 1, 2, 3, 4, 5);
        Picked picked = ConsultPicker.pick(candidates, popular,
                new Conditions(List.of("floral", "fresh"), List.of("sweet"), List.of("spring")), Target.NONE, 3, 1);
        assertThat(picked.indices()).containsExactly(2, 4);   // C는 하나만, A·B·E(sweet)는 끝까지 빠진다
        assertThat(picked.seasonRelaxed()).isTrue();
    }

    @Test
    void 계절이_맞는_향수가_충분하면_계절을_풀지_않는다() {
        List<Candidate> candidates = List.of(
                new Candidate(Set.of("woody", "warm"), Set.of("summer"), "A"),
                new Candidate(Set.of("woody"), Set.of("winter"), "B"),
                new Candidate(Set.of("warm"), Set.of("winter"), "C"));
        Picked picked = ConsultPicker.pick(candidates, List.of(0, 1, 2),
                new Conditions(List.of("woody", "warm"), List.of(), List.of("winter")), Target.NONE, 2, 1);
        assertThat(picked.indices()).containsExactly(1, 2);
        assertThat(picked.seasonRelaxed()).isFalse();
    }

    @Test
    void 받는_사람과_반대_성별이_이름에_적힌_향수는_빼고_모르는_건_남긴다() {
        List<Candidate> candidates = List.of(
                new Candidate(Set.of("woody"), Set.of(), "A", Target.MALE),
                new Candidate(Set.of("woody"), Set.of(), "B", Target.FEMALE),
                new Candidate(Set.of("woody"), Set.of(), "C", Target.NONE));
        Conditions c = new Conditions(List.of("woody"), List.of(), List.of());
        assertThat(ConsultPicker.pick(candidates, List.of(0, 1, 2), c, Target.FEMALE, 3, 1).indices()).containsExactly(1, 2);
        assertThat(ConsultPicker.pick(candidates, List.of(0, 1, 2), c, Target.MALE, 3, 1).indices()).containsExactly(0, 2);
        assertThat(ConsultPicker.pick(candidates, List.of(0, 1, 2), c, Target.NONE, 3, 1).indices()).containsExactly(0, 1, 2);
    }

    private static Set<String> split(String joined) {
        return joined.isEmpty() ? Set.of() : Set.of(joined.split(";"));
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        node.forEach(n -> out.add(n.asString()));
        return out;
    }

    private static List<List<String>> readCsv() throws IOException {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new ClassPathResource("data/perfumes.csv").getInputStream(), StandardCharsets.UTF_8))) {
            return br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).toList();
        }
    }
}
