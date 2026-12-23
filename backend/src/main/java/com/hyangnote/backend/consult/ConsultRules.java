package com.hyangnote.backend.consult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.hyangnote.backend.perfume.ScentWords;

/**
 * 향 상담의 값 목록, Gemini 답 정리, 화면에 보낼 문장. 화면에 나가는 문장은 모두 여기서 만든다 (Gemini가 쓴 글은 보내지 않는다).
 */
public final class ConsultRules {

    /** RECOMMEND: 향을 고를 수 있음, VAGUE: 너무 막연함, PERFUME_NAME: 특정 향수·브랜드를 찾음, HEALTH: 건강 질문, OFF_TOPIC: 향수와 상관없음 */
    public enum Type { RECOMMEND, VAGUE, PERFUME_NAME, HEALTH, OFF_TOPIC }

    /** 아직 없는 정보: 가격, 지속력, 파는 곳 */
    public enum Unsupported { PRICE, LONGEVITY, STORE }

    /** 받는 사람: 여자, 남자, 자기 것이거나 모름 */
    public enum Target { FEMALE, MALE, NONE }

    public record Conditions(List<String> want, List<String> avoid, List<String> seasons) {
        public static final Conditions EMPTY = new Conditions(List.of(), List.of(), List.of());
    }

    /** 문장에서 뽑은 것 (Gemini 답이나 변환표). 값은 clean()을 거친 것만 둔다. */
    public record Extraction(Type type, Conditions conditions, List<Unsupported> unsupported, Target target) {
    }

    /** 향 느낌 코드 → 한글 이름. Scento character에 있는 값 전부. */
    static final Map<String, String> FEEL_LABELS = linked(
            "floral", "플로럴", "creamy", "크리미", "fresh", "프레시", "citrusy", "시트러스", "sweet", "달콤한",
            "warm", "따뜻한", "powdery", "파우더리", "spicy", "스파이시", "earthy", "흙내음", "fruity", "프루티",
            "woody", "우디", "green", "그린", "herbal", "허브", "resinous", "레진", "rich", "풍부한",
            "musky", "머스키", "amber", "앰버", "salty", "짭짤한", "smoky", "스모키", "leathery", "레더", "clean", "깨끗한");

    static final Map<String, String> SEASON_LABELS = linked("spring", "봄", "summer", "여름", "autumn", "가을", "winter", "겨울");

    // 향 느낌을 문장으로 쓰는 말(이어 쓰는 꼴, 꾸미는 꼴, 끝맺는 꼴)은 perfume.ScentWords에 있다.

    /** 향 느낌 → 짧은 이름. 조건이 세 개 이상일 때 결과 제목을 짧게 쓴다 (예: 흙내음, 나무 향, 풀 향으로 골랐어요). */
    static final Map<String, String> NOUNS = Map.ofEntries(
            Map.entry("floral", "꽃향기"), Map.entry("warm", "따뜻한 향"), Map.entry("citrusy", "상큼한 향"),
            Map.entry("fresh", "산뜻한 향"), Map.entry("sweet", "달콤한 향"), Map.entry("spicy", "알싸한 향"),
            Map.entry("woody", "나무 향"), Map.entry("fruity", "과일 향"), Map.entry("earthy", "흙내음"),
            Map.entry("creamy", "부드러운 향"), Map.entry("herbal", "허브 향"), Map.entry("powdery", "보송한 향"),
            Map.entry("resinous", "그윽한 향"), Map.entry("musky", "포근한 향"), Map.entry("green", "풀 향"),
            Map.entry("amber", "은은하게 단 향"), Map.entry("smoky", "스모키한 향"), Map.entry("clean", "깨끗한 향"),
            Map.entry("salty", "짭짤한 향"), Map.entry("leathery", "가죽 향"), Map.entry("rich", "진한 향"));

    static final String TEXT_OFF_TOPIC = "저는 향수만 골라 드릴 수 있어요. 어떤 향을 찾으세요?";
    static final Set<String> CLUES = Set.of("RECIPIENT", "AGE", "OCCASION", "WANTED", "DISLIKED");
    static final String TEXT_VAGUE = "조금만 더 알려 주세요. 어떤 느낌이 좋으세요?";
    static final String TEXT_PERFUME_NAME = "이름으로 찾으시려면 향수 찾기를 이용해 주세요.";
    static final String TEXT_HEALTH = "건강에 관한 건 제가 답할 수 없어요. 의사나 약사에게 확인해 주세요.";
    static final String NOTICE_SEASON_RELAXED = "딱 맞는 향수가 적어서 계절은 빼고 골랐어요.";

    private static final Map<Unsupported, String> NOTICES = Map.of(
            Unsupported.PRICE, "가격 정보는 아직 없어서 향만 보고 골랐어요.",
            Unsupported.LONGEVITY, "지속력 정보는 아직 없어서 향만 보고 골랐어요.",
            Unsupported.STORE, "파는 곳 정보는 아직 없어서 향만 보고 골랐어요.");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ConsultRules() {
    }

    /**
     * Gemini가 낸 JSON 글을 읽는다. 형식이 깨졌거나 type이 목록에 없으면 IllegalArgumentException.
     */
    static Extraction parse(String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("JSON이 아닙니다.");
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다.");
        }
        Type type;
        try {
            type = Type.valueOf(root.path("type").asString(""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("모르는 type입니다.");
        }
        Target target;
        try {
            target = Target.valueOf(root.path("target").asString("NONE"));
        } catch (IllegalArgumentException e) {
            target = Target.NONE;   // 모르는 값은 버린다
        }
        // 문장에 실제 단서(받는 사람, 나이, 상황, 원하는 느낌, 싫은 향)가 하나도 없으면 추천하지 않고 되묻는다
        if (type == Type.RECOMMEND && strings(root.path("clues")).stream().noneMatch(CLUES::contains)) {
            type = Type.VAGUE;
        }
        return clean(type, strings(root.path("want")), strings(root.path("avoid")), strings(root.path("seasons")),
                strings(root.path("unsupported")), target);
    }

    /** Gemini 답에 문장에서 찾은 단서(clues)가 하나라도 있는지. parse()가 통과한 JSON에만 쓴다. */
    static boolean hasClues(String json) {
        return strings(MAPPER.readTree(json).path("clues")).stream().anyMatch(CLUES::contains);
    }

    /**
     * 목록에 없는 값은 버리고(같은 값은 한 번만), want와 avoid에 다 있으면 avoid에만 둔다.
     * RECOMMEND인데 want가 비면 VAGUE.
     */
    static Extraction clean(Type type, List<String> want, List<String> avoid, List<String> seasons, List<String> unsupported,
            Target target) {
        Set<String> a = known(avoid, FEEL_LABELS.keySet());
        Set<String> w = known(want, FEEL_LABELS.keySet());
        w.removeAll(a);
        Set<String> s = known(seasons, SEASON_LABELS.keySet());
        List<Unsupported> u = new ArrayList<>();
        for (String v : unsupported) {
            for (Unsupported x : Unsupported.values()) {
                if (x.name().equals(v) && !u.contains(x)) {
                    u.add(x);
                }
            }
        }
        if (type == Type.RECOMMEND && w.isEmpty()) {
            type = Type.VAGUE;
        }
        // 다시 고르기(invalid)가 받는 만큼만: 변환표는 5개 이상 낼 수 있어서 앞에서부터 MAX_WANT개
        List<String> want4 = w.stream().limit(MAX_WANT).toList();
        return new Extraction(type, new Conditions(want4, List.copyOf(a), List.copyOf(s)), List.copyOf(u),
                target == null ? Target.NONE : target);
    }

    static final int MAX_WANT = 4;
    static final String NOTICE_NO_MORE = "더 보여 드릴 향수가 없어요.";

    /** 화면이 보낸 조건을 검사한다. 목록에 없는 값, want 5개 이상, want와 avoid가 겹치면 그 이유, 괜찮으면 null. */
    public static String invalid(Conditions c) {
        if (c.want() == null || c.avoid() == null || c.seasons() == null) {
            return "want, avoid, seasons가 모두 있어야 합니다.";
        }
        if (!FEEL_LABELS.keySet().containsAll(c.want()) || !FEEL_LABELS.keySet().containsAll(c.avoid())
                || !SEASON_LABELS.keySet().containsAll(c.seasons())) {
            return "목록에 없는 향 느낌이나 계절이 있습니다.";
        }
        if (c.want().size() > MAX_WANT) {
            return "want는 " + MAX_WANT + "개까지입니다.";
        }
        if (c.want().stream().anyMatch(c.avoid()::contains)) {
            return "want와 avoid에 같은 값이 있습니다.";
        }
        return null;
    }

    /** 화면에 보여줄 문장. seasonUsed: 계절 조건으로 고른 결과인지 (조건을 풀었으면 false) */
    static String text(Extraction e, boolean seasonUsed) {
        return switch (e.type()) {
            case OFF_TOPIC -> TEXT_OFF_TOPIC;
            case VAGUE -> TEXT_VAGUE;
            case PERFUME_NAME -> TEXT_PERFUME_NAME;
            case HEALTH -> TEXT_HEALTH;
            case RECOMMEND -> recommendText(e.conditions(), seasonUsed);
        };
    }

    /**
     * 예) 봄에 어울리고 꽃향기가 나고 부드러운 향으로 골랐어요. 달콤한 향은 뺐어요. (scent-summary.ts와 같은 말)
     * 조건(계절 + 원하는 향)이 세 개 이상이면 짧게: 봄에 어울리는 흙내음, 나무 향으로 골랐어요.
     */
    static String recommendText(Conditions c, boolean seasonUsed) {
        boolean season = seasonUsed && !c.seasons().isEmpty();
        String seasons = String.join("·", c.seasons().stream().map(SEASON_LABELS::get).toList());
        StringBuilder sb;
        if (c.want().size() + (season ? 1 : 0) >= 3) {
            // "나무 향"처럼 띄어 쓴 이름 안에서는 줄이 바뀌지 않게 (쉼표 뒤에서만 바뀌게) 줄바꿈 없는 공백으로
            String nouns = String.join(", ", c.want().stream().map(v -> NOUNS.get(v).replace(' ', '\u00A0')).toList());
            sb = new StringBuilder(season ? seasons + "에 어울리는 " : "").append(withRo(nouns)).append(" 골랐어요.");
        } else {
            List<String> parts = new ArrayList<>();
            if (season) {
                parts.add(seasons + "에 어울리고");
            }
            for (int i = 0; i < c.want().size(); i++) {
                parts.add(i == c.want().size() - 1 ? ScentWords.modifying(c.want().get(i)) : ScentWords.connecting(c.want().get(i)));
            }
            sb = new StringBuilder(String.join(" ", parts)).append(" 향으로 골랐어요.");
        }
        if (!c.avoid().isEmpty()) {
            sb.append(' ').append(String.join(", ", c.avoid().stream().map(v -> ScentWords.modifying(v) + " 향").toList()))
                    .append("은 뺐어요.");
        }
        return sb.toString();
    }

    /** 끝 글자 받침에 맞춰 "로"/"으로"를 붙인다 (받침 없거나 ㄹ이면 "로"). */
    private static String withRo(String word) {
        int code = word.charAt(word.length() - 1) - 0xAC00;
        int last = code >= 0 && code < 11172 ? code % 28 : 0;
        return word + (last == 0 || last == 8 ? "로" : "으로");
    }

    static List<String> notices(Extraction e, boolean seasonRelaxed) {
        List<String> notices = new ArrayList<>();
        e.unsupported().forEach(u -> notices.add(NOTICES.get(u)));
        if (seasonRelaxed) {
            notices.add(NOTICE_SEASON_RELAXED);
        }
        return notices;
    }

    /**
     * 예) 깨끗하고 산뜻해요. 향 느낌은 겹친 것 앞 2개(want 순서). 문장은 perfume.ScentWords.feelLine (향수 카드의 느낌 줄과 같은 말).
     * 들어 있는 재료 문장은 화면이 카드 재료 사진과 같은 재료로 붙인다 (frontend/lib/scent-summary.ts의 ingredientSentence).
     */
    static String reason(List<String> overlapFeels) {
        String line = ScentWords.feelLine(overlapFeels);
        return line == null ? "조건에 가까운 향수예요." : line;
    }

    private static Set<String> known(List<String> values, Set<String> allowed) {
        Set<String> out = new LinkedHashSet<>();
        for (String v : values) {
            if (allowed.contains(v)) {
                out.add(v);
            }
        }
        return out;
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(n -> {
                if (n.isString()) {
                    out.add(n.asString());
                }
            });
        }
        return out;
    }

    private static Map<String, String> linked(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(m);
    }
}
