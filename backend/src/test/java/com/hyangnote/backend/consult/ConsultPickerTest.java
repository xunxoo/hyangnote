package com.hyangnote.backend.consult;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.ConsultPicker.Candidate;
import com.hyangnote.backend.consult.ConsultPicker.Picked;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.perfume.PerfumeOrder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 실제 480개에서 저장해 둔 조건으로 고른 결과를 확인한다.
 * 정답 파일(src/test/resources/consult/expected_consult.json)의 조건은 analysis/05_gift_search.ipynb 14번의 Gemini 조건이고,
 * 향수는 지금 순서(PerfumeOrder, 찜 0개, 날짜 DAY)로 서버 코드가 고른 것이다. 향수는 DB 대신 처음 채우는 CSV를 읽는다.
 */
class ConsultPickerTest {

    /** 실제 CSV에서 상담이 추천에 쓰는 향수. priority: 먼저 추천, order: 찜이 하나도 없고 날짜를 고정했을 때의 순서 */
    private record Catalog(List<Map<String, String>> rows, List<Candidate> candidates, List<Boolean> priority) {
        int index(String brand, String name) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).get("brand").equals(brand) && rows.get(i).get("name").equals(name)) {
                    return i;
                }
            }
            throw new AssertionError("추천 목록에 없음: " + brand + " " + name);
        }

        List<Integer> order(LocalDate day) {
            return PerfumeOrder.sort(IntStream.range(0, rows.size())
                    .mapToObj(i -> new PerfumeOrder.Row(i + 1L, priority.get(i), 0)).toList(), 5, day).stream()
                    .map(r -> (int) (r.id() - 1)).toList();
        }
    }

    private static final LocalDate DAY = LocalDate.of(2026, 1, 1);

    /** 세 파일은 같은 향수가 같은 순서로 들어 있다 */
    private static Catalog catalog() throws IOException {
        List<Map<String, String>> rows = readCsv("data/perfumes.csv");
        List<Map<String, String>> pool = readCsv("data/consult_pool.csv");
        List<Map<String, String>> contains = readCsv("data/perfume_contains.csv");
        List<Candidate> candidates = new ArrayList<>();
        List<Boolean> priority = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> p = rows.get(i);
            Map<String, String> e = pool.get(i);
            for (String column : List.of("brand", "name", "concentration")) {
                assertThat(p.get(column)).isEqualTo(e.get(column)).isEqualTo(contains.get(i).get(column));
            }
            Set<String> all = new HashSet<>(split(contains.get(i).get("contains")));
            assertThat(all).as("들어 있는 향: " + p.get("name")).containsAll(split(p.get("character")));   // 기존 태그를 모두 포함
            Set<String> character = split(e.get("main_feels").isEmpty() ? p.get("character") : e.get("main_feels"));
            all.addAll(character);
            Target gender = !e.get("confidence").equals("high") || e.get("gender").equals("unisex") ? Target.NONE
                    : Target.valueOf(e.get("gender").toUpperCase(Locale.ROOT));
            candidates.add(new Candidate(character, split(p.get("seasons")), p.get("brand"), gender, Set.copyOf(all), p.get("family")));
            priority.add(e.get("priority").equals("1"));
        }
        return new Catalog(rows, candidates, priority);
    }

    @Test
    void 서비스_향수는_모두_성별이_있고_정해_둔_향수의_성별이_맞다() throws IOException {
        Catalog c = catalog();
        assertThat(c.rows()).hasSize(480);   // 인기 상위 500 + 한국에서 유명한 것 + 국내 인기 목록 - 뺀 브랜드 - 겹친 향수
        assertThat(c.rows()).extracting(r -> r.get("brand")).doesNotContain("Armaf", "Lattafa", "Montale", "Mancera", "Trussardi",
                "Roja Parfums", "Kayali", "Rochas", "Billie Eilish");
        assertThat(c.priority().stream().filter(p -> p)).hasSize(239);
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
        List<Target> forHer = ConsultPicker.pick(c.candidates(), c.order(DAY), any, Target.FEMALE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        List<Target> forHim = ConsultPicker.pick(c.candidates(), c.order(DAY), any, Target.MALE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        List<Target> anyone = ConsultPicker.pick(c.candidates(), c.order(DAY), any, Target.NONE, 50, 2).indices().stream()
                .map(i -> c.candidates().get(i).gender()).toList();
        assertThat(forHer).hasSize(50).doesNotContain(Target.MALE);
        assertThat(forHim).hasSize(50).doesNotContain(Target.FEMALE);
        assertThat(anyone).contains(Target.MALE, Target.FEMALE);
    }

    @Test
    void 계절과_겹치는_수와_계열이_모두_같을_때만_향수_순서를_본다() {
        Set<String> feels = Set.of("woody", "green", "sweet");
        List<Candidate> candidates = List.of(
                new Candidate(feels, Set.of(), "A", Target.NONE, feels, "Velvet Sweet"),
                new Candidate(feels, Set.of(), "B", Target.NONE, feels, "Wood & Root"),
                new Candidate(feels, Set.of(), "C", Target.NONE, feels, "Green Leaf"),
                new Candidate(Set.of("woody"), Set.of(), "D", Target.NONE, feels, "Wood & Root"));
        // 순서는 D, A, C, B지만 겹치는 수가 적은 D가 맨 뒤, 겹침이 같으면 계열이 우디·그린인 C, B가 A보다 앞
        Conditions forest = new Conditions(List.of("woody", "green"), List.of(), List.of());
        assertThat(ConsultPicker.pick(candidates, List.of(3, 0, 2, 1), forest, Target.NONE, 4, 1).indices())
                .containsExactly(2, 1, 0, 3);
    }

    @Test
    void sweet를_피하면_노트에만_바닐라가_있는_YSL_Libre도_안_나온다() throws IOException {
        Catalog c = catalog();
        int libre = c.index("Yves Saint Laurent", "Libre");
        assertThat(c.candidates().get(libre).character()).doesNotContain("sweet");   // 기존 태그에는 없다
        // Libre가 순서의 맨 앞이어도 단 향을 피하면 빠진다
        List<Integer> order = new ArrayList<>(List.of(libre));
        c.order(DAY).stream().filter(i -> i != libre).forEach(order::add);
        List<String> want = List.of("floral", "citrusy", "fresh");
        assertThat(ConsultPicker.pick(c.candidates(), order, new Conditions(want, List.of(), List.of()), Target.NONE, 3, 1).indices())
                .contains(libre);
        assertThat(ConsultPicker.pick(c.candidates(), order, new Conditions(want, List.of("sweet"), List.of()), Target.NONE, 3, 1)
                .indices()).doesNotContain(libre);
    }

    @Test
    void 저장한_조건으로_고른_향수가_정답_파일과_같고_피할_향은_없다() throws IOException {
        Catalog cat = catalog();
        List<Map<String, String>> rows = cat.rows();
        List<Candidate> candidates = cat.candidates();
        List<Integer> popular = cat.order(DAY);

        JsonNode expected = expected();
        assertThat(expected.size()).isGreaterThanOrEqualTo(5);
        for (JsonNode example : expected) {
            Conditions conditions = conditions(example);
            Picked picked = ConsultPicker.pick(candidates, popular, conditions, Target.valueOf(example.get("target").asString()),
                    ConsultService.COUNT,
                    ConsultService.BRAND_CAP);
            List<String> actual = picked.indices().stream()
                    .map(i -> rows.get(i).get("brand") + " / " + rows.get(i).get("name") + " / " + rows.get(i).get("concentration")).toList();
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

    /** 날짜나 순서가 바뀌면 고른 향수는 달라져도 조건에 맞는 정도(계절, 겹치는 수, 계열)는 같다 */
    @Test
    void 날짜가_바뀌어도_조건에_맞는_정도는_같다() throws IOException {
        Catalog c = catalog();
        JsonNode expected = expected();
        Set<List<Integer>> picks = new HashSet<>();
        for (JsonNode example : expected) {
            Conditions conditions = conditions(example);
            Target target = Target.valueOf(example.get("target").asString());
            Set<List<String>> fits = new HashSet<>();
            for (int d = 0; d < 30; d++) {
                List<Integer> picked = ConsultPicker.pick(c.candidates(), c.order(DAY.plusDays(d)), conditions, target, 3, 1).indices();
                picks.add(picked);
                fits.add(picked.stream().map(i -> fit(c.candidates().get(i), conditions)).toList());
            }
            assertThat(fits).as("문장 " + example.get("id").asInt()).hasSize(1);
        }
        assertThat(picks).hasSizeGreaterThan(expected.size());   // 고르는 향수는 날마다 달라진다
    }

    private static String fit(Candidate p, Conditions c) {
        return (c.seasons().isEmpty() || c.seasons().stream().anyMatch(p.seasons()::contains)) + " "
                + ConsultPicker.overlapFeels(p, c.want()).size() + " "
                + c.want().stream().anyMatch(w -> ConsultPicker.FEEL_FAMILIES.getOrDefault(w, Set.of()).contains(p.family()));
    }

    private static JsonNode expected() throws IOException {
        try (InputStream in = new ClassPathResource("consult/expected_consult.json").getInputStream()) {
            return new ObjectMapper().readTree(in);
        }
    }

    private static Conditions conditions(JsonNode example) {
        return new Conditions(strings(example.get("want")), strings(example.get("avoid")), strings(example.get("seasons")));
    }

    private static List<Map<String, String>> readCsv(String path) throws IOException {
        try (InputStreamReader in = new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8)) {
            return PerfumeCsvLoader.rows(in);
        }
    }
}
