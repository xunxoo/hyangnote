package com.hyangnote.backend.consult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;

/**
 * 향 상담의 향수 고르기. analysis/05_gift_search.ipynb의 방식 E와 같은 규칙:
 * 피할 향 느낌이 "들어 있는 향"(기존 태그 + 노트로 찾은 약한 향, data/perfume_contains.csv)에 하나라도 있으면 제외 → 계절이 있으면 맞는 것 먼저 → want가 많이 겹치는 순
 * → 같으면 주 계열이 want와 맞는 것(FEEL_FAMILIES) → 먼저 추천 → 인기순.
 * 같은 브랜드는 brandCap개까지. 계절이 맞는 향수로 count개가 안 될 때만 계절 조건이 풀린다. 피할 향은 끝까지 넣지 않는다.
 * 받는 사람 성별(target)이 있으면 이름에 반대 성별이 적힌 향수(예: 여자에게 Pour Homme)도 끝까지 넣지 않는다.
 */
public final class ConsultPicker {

    /**
     * 향수 하나: 향 느낌(주된 향, 겹치는 수를 셀 때), 계절, 브랜드, 브랜드가 정한 성별(공용은 NONE, data/consult_pool.csv),
     * 들어 있는 향(싫은 향을 뺄 때. 주된 향을 모두 포함한다), 먼저 추천(국내 인기 목록)
     */
    public record Candidate(Set<String> character, Set<String> seasons, String brand, Target gender, Set<String> contains,
            boolean priority, String family) {
        public Candidate(Set<String> character, Set<String> seasons, String brand) {
            this(character, seasons, brand, Target.NONE, character, false, "");
        }

        public Candidate(Set<String> character, Set<String> seasons, String brand, Target gender) {
            this(character, seasons, brand, gender, character, false, "");
        }

        public Candidate(Set<String> character, Set<String> seasons, String brand, Target gender, Set<String> contains,
                boolean priority) {
            this(character, seasons, brand, gender, contains, priority, "");
        }
    }

    /**
     * 향 느낌 → 그 느낌이 대표인 계열 (Scento 계열 이름). 계열마다 거의 모든 향수가 가진 느낌으로 정했다 (warm은 여러 계열에 흔해서 뺐다).
     * analysis/05_gift_search.ipynb의 FEEL_FAMILIES와 같다.
     */
    static final Map<String, Set<String>> FEEL_FAMILIES = Map.ofEntries(
            Map.entry("woody", Set.of("Wood & Root", "Oud Court")), Map.entry("earthy", Set.of("Wood & Root")),
            Map.entry("floral", Set.of("Petal Garden", "White Bloom")), Map.entry("creamy", Set.of("White Bloom")),
            Map.entry("green", Set.of("Green Leaf")), Map.entry("herbal", Set.of("Green Leaf")),
            Map.entry("fresh", Set.of("Green Leaf", "Sunlit Citrus", "Salt & Mineral")), Map.entry("citrusy", Set.of("Sunlit Citrus")),
            Map.entry("sweet", Set.of("Velvet Sweet")), Map.entry("spicy", Set.of("Spice Route")),
            Map.entry("fruity", Set.of("Orchard Fruit")), Map.entry("resinous", Set.of("Amber & Resin", "Oud Court")),
            Map.entry("amber", Set.of("Amber & Resin")), Map.entry("powdery", Set.of("Powder Veil")),
            Map.entry("musky", Set.of("Skin Musk")), Map.entry("clean", Set.of("Skin Musk")),
            Map.entry("smoky", Set.of("Smoke & Leather")), Map.entry("leathery", Set.of("Smoke & Leather")),
            Map.entry("salty", Set.of("Salt & Mineral")), Map.entry("rich", Set.of("Oud Court")));

    /** indices: 고른 향수 번호, seasonRelaxed: 계절이 안 맞는 향수가 들어갔는지 */
    public record Picked(List<Integer> indices, boolean seasonRelaxed) {
    }

    private ConsultPicker() {
    }

    /**
     * 인기순: 인기 순위(없으면 뒤) → 브랜드 → 이름 → 번호. 노트북의 popular_order와 같다.
     * ranks, brands, names는 같은 번호 순서.
     */
    public static List<Integer> popularOrder(List<Integer> ranks, List<String> brands, List<String> names) {
        return IntStream.range(0, ranks.size()).boxed()
                .sorted(Comparator.comparing((Integer i) -> ranks.get(i), Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(brands::get).thenComparing(names::get).thenComparing(i -> i))
                .toList();
    }

    public static Picked pick(List<Candidate> candidates, List<Integer> popularOrder, Conditions c, Target target,
            int count, int brandCap) {
        return pick(candidates, popularOrder, c, target, count, brandCap, Set.of());
    }

    /** excluded: 고르지 않을 향수 번호 (이미 본 향수) */
    public static Picked pick(List<Candidate> candidates, List<Integer> popularOrder, Conditions c, Target target,
            int count, int brandCap, Set<Integer> excluded) {
        Target opposite = target == Target.FEMALE ? Target.MALE : target == Target.MALE ? Target.FEMALE : null;
        Set<String> want = Set.copyOf(c.want());
        Set<String> avoid = Set.copyOf(c.avoid());
        Set<String> seasons = Set.copyOf(c.seasons());
        Set<String> families = new HashSet<>();
        want.forEach(w -> families.addAll(FEEL_FAMILIES.getOrDefault(w, Set.of())));
        int[] rankPos = new int[candidates.size()];
        for (int pos = 0; pos < popularOrder.size(); pos++) {
            rankPos[popularOrder.get(pos)] = pos;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            if (!excluded.contains(i) && !overlaps(candidates.get(i).contains(), avoid) && candidates.get(i).gender() != opposite) {
                order.add(i);
            }
        }
        order.sort(Comparator.comparing((Integer i) -> !seasonOk(candidates.get(i), seasons))
                .thenComparing(i -> -overlap(candidates.get(i).character(), want))
                .thenComparing(i -> !families.contains(candidates.get(i).family()))
                .thenComparing(i -> !candidates.get(i).priority())
                .thenComparingInt(i -> rankPos[i]));
        List<Integer> picked = new ArrayList<>();
        Map<String, Integer> perBrand = new HashMap<>();
        boolean relaxed = false;
        for (int i : order) {
            if (picked.size() == count) {
                break;
            }
            String brand = candidates.get(i).brand();
            if (perBrand.getOrDefault(brand, 0) >= brandCap) {
                continue;
            }
            perBrand.merge(brand, 1, Integer::sum);
            picked.add(i);
            relaxed |= !seasonOk(candidates.get(i), seasons);
        }
        return new Picked(List.copyOf(picked), relaxed);
    }

    /** want 중 향수에 있는 것 (want 순서) */
    static List<String> overlapFeels(Candidate candidate, List<String> want) {
        return want.stream().filter(candidate.character()::contains).toList();
    }

    private static boolean seasonOk(Candidate candidate, Set<String> seasons) {
        return seasons.isEmpty() || overlaps(candidate.seasons(), seasons);
    }

    private static int overlap(Set<String> a, Set<String> b) {
        Set<String> s = new HashSet<>(a);
        s.retainAll(b);
        return s.size();
    }

    private static boolean overlaps(Set<String> a, Set<String> b) {
        return b.stream().anyMatch(a::contains);
    }
}
