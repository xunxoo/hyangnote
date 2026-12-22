package com.hyangnote.backend.consult;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

    /** 실제 CSV에서 상담이 추천에 쓰는 향수 (서버와 같이 성별, 들어 있는 향까지) */
    private record Catalog(List<List<String>> rows, List<Candidate> candidates, List<Integer> popular) {
        int index(String brand, String name) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).get(0).equals(brand) && rows.get(i).get(1).equals(name)) {
                    return i;
                }
            }
            throw new AssertionError("추천 목록에 없음: " + brand + " " + name);
        }
    }

    private static Catalog catalog() throws IOException {
        Map<String, Set<String>> contains = ConsultData.contains();
        Map<String, ConsultData.PoolEntry> pool = ConsultData.pool(ConsultData.POOL);
        List<List<String>> rows = new ArrayList<>();
        List<Candidate> candidates = new ArrayList<>();
        List<Integer> ranks = new ArrayList<>();
        List<String> brands = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (List<String> c : readCsv()) {
            String key = ConsultData.key(c.get(0), c.get(1), c.get(2));
            Set<String> all = contains.get(key);
            assertThat(all).as("들어 있는 향: " + c.get(1)).isNotNull().containsAll(split(c.get(11)));   // 기존 태그를 모두 포함
            ConsultData.PoolEntry e = pool.get(key);
            assertThat(e).as("성별 파일: " + c.get(1)).isNotNull();   // 서비스 향수는 모두 성별이 있다
            Set<String> character = e.mainFeels().isEmpty() ? split(c.get(11)) : e.mainFeels();
            Set<String> withMain = new java.util.HashSet<>(all);
            withMain.addAll(character);
            rows.add(c);
            candidates.add(new Candidate(character, split(c.get(12)), c.get(0), e.gender(), Set.copyOf(withMain), e.priority(), c.get(9)));
            ranks.add(c.get(15).isEmpty() ? null : Integer.valueOf(c.get(15)));
            brands.add(c.get(0));
            names.add(c.get(1));
        }
        return new Catalog(rows, candidates, ConsultPicker.popularOrder(ranks, brands, names));
    }

    @Test
    void 서비스_향수는_모두_성별이_있고_정해_둔_향수의_성별이_맞다() throws IOException {
        Catalog c = catalog();
        assertThat(c.rows()).hasSize(482);   // 인기 상위 500 + 한국에서 유명한 것 + 국내 인기 목록 - 뺀 브랜드
        assertThat(c.rows()).extracting(r -> r.get(0)).doesNotContain("Armaf", "Lattafa", "Montale", "Mancera", "Trussardi",
                "Roja Parfums", "Kayali", "Rochas", "Billie Eilish");
        assertThat(c.candidates().stream().filter(Candidate::priority)).hasSize(239);
        for (String[] f : List.of(new String[] { "Dolce&Gabbana", "Light Blue" }, new String[] { "Dior", "Dune" },
                new String[] { "Calvin Klein", "Obsession" }, new String[] { "Moschino", "Toy 2" })) {
            assertThat(c.candidates().get(c.index(f[0], f[1])).gender()).as(f[1]).isEqualTo(Target.FEMALE);
        }
        // 확신이 낮은 성별(Kilian Good Girl Gone Bad: 여성, 낮음)은 공용처럼 다룬다
        assertThat(c.candidates().get(c.index("Kilian Paris", "Good Girl Gone Bad")).gender()).isEqualTo(Target.NONE);
        // Mugler Angel은 직접 고친 주된 향
        assertThat(c.candidates().get(c.index("Mugler", "Angel")).character()).containsExactlyInAnyOrder("sweet", "earthy", "warm");
        assertThat(c.candidates().get(c.index("Yves Saint Laurent", "Libre")).gender()).isEqualTo(Target.FEMALE);
        assertThat(c.candidates().get(c.index("Mugler", "Angel")).gender()).isEqualTo(Target.FEMALE);
        assertThat(c.candidates().get(c.index("Yves Saint Laurent", "La Nuit de L'Homme")).gender()).isEqualTo(Target.MALE);
        assertThat(c.candidates().get(c.index("Creed", "Green Irish Tweed")).gender()).isEqualTo(Target.MALE);
    }

    @Test
    void 받는_사람이_여성이면_남성용이_남성이면_여성용이_안_나오고_말하지_않으면_둘_다_나온다() throws IOException {
        Catalog c = catalog();
        Conditions any = new Conditions(List.of("woody", "fresh", "floral"), List.of(), List.of());
        List<Target> forHer = ConsultPicker.pick(c.candidates(), c.popular(), any, Target.FEMALE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        List<Target> forHim = ConsultPicker.pick(c.candidates(), c.popular(), any, Target.MALE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        List<Target> anyone = ConsultPicker.pick(c.candidates(), c.popular(), any, Target.NONE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        assertThat(forHer).hasSize(50).doesNotContain(Target.MALE);
        assertThat(forHim).hasSize(50).doesNotContain(Target.FEMALE);
        assertThat(anyone).contains(Target.MALE, Target.FEMALE);
    }

    @Test
    void 계절과_겹치는_수가_같으면_먼저_추천을_인기순보다_앞에_둔다() {
        List<Candidate> candidates = List.of(
                new Candidate(Set.of("woody"), Set.of(), "A", Target.NONE, Set.of("woody"), false),
                new Candidate(Set.of("woody"), Set.of(), "B", Target.NONE, Set.of("woody"), true),
                new Candidate(Set.of("woody", "warm"), Set.of(), "C", Target.NONE, Set.of("woody", "warm"), false));
        Conditions c = new Conditions(List.of("woody", "warm"), List.of(), List.of());
        // 인기순은 A, B, C지만 겹침 2개인 C가 먼저, 같은 겹침에서는 먼저 추천인 B가 A보다 앞
        assertThat(ConsultPicker.pick(candidates, List.of(0, 1, 2), c, Target.NONE, 3, 1).indices()).containsExactly(2, 1, 0);
    }

    @Test
    void 겹치는_수가_같으면_계열이_맞는_향수를_먼저_추천과_인기순보다_앞에_둔다() {
        Set<String> feels = Set.of("woody", "green", "sweet");
        List<Candidate> candidates = List.of(
                new Candidate(feels, Set.of(), "A", Target.NONE, feels, true, "Velvet Sweet"),
                new Candidate(feels, Set.of(), "B", Target.NONE, feels, false, "Wood & Root"),
                new Candidate(feels, Set.of(), "C", Target.NONE, feels, false, "Green Leaf"));
        // 숲 같은 향: 겹침은 셋 다 2개. 계열이 우디·그린인 B, C가 먼저 추천이고 더 유명한 A보다 앞
        Conditions forest = new Conditions(List.of("woody", "green"), List.of(), List.of());
        assertThat(ConsultPicker.pick(candidates, List.of(0, 1, 2), forest, Target.NONE, 3, 1).indices()).containsExactly(1, 2, 0);
    }

    @Test
    void sweet를_피하면_노트에만_바닐라가_있는_YSL_Libre도_안_나온다() throws IOException {
        Catalog c = catalog();
        int libre = c.index("Yves Saint Laurent", "Libre");
        assertThat(c.candidates().get(libre).character()).doesNotContain("sweet");   // 기존 태그에는 없다
        Conditions want = new Conditions(List.of("floral", "citrusy", "fresh"), List.of(), List.of());
        Conditions noSweet = new Conditions(List.of("floral", "citrusy", "fresh"), List.of("sweet"), List.of());
        assertThat(ConsultPicker.pick(c.candidates(), c.popular(), want, Target.NONE, 3, 1).indices()).contains(libre);
        assertThat(ConsultPicker.pick(c.candidates(), c.popular(), noSweet, Target.NONE, 3, 1).indices()).doesNotContain(libre);
    }

    @Test
    void 저장한_조건으로_고른_향수가_파이썬과_같고_피할_향은_없다() throws IOException {
        Catalog cat = catalog();
        List<List<String>> rows = cat.rows();
        List<Candidate> candidates = cat.candidates();
        List<Integer> popular = cat.popular();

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
                assertThat(candidates.get(i).contains().stream().filter(conditions.avoid()::contains)).as("피할 향").isEmpty();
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
