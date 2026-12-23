package com.hyangnote.backend.consult;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.ConsultRules.Extraction;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultRules.Type;
import com.hyangnote.backend.consult.ConsultRules.Unsupported;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemini를 못 쓸 때의 대체 방식: 상황 → 향 느낌 변환표(consult/gift_scent_map.json)로 조건을 만든다.
 * analysis/05_gift_search.ipynb의 방식 C가 바탕이고 (임베딩은 쓰지 않는다), 서비스용으로 낱말 규칙을 더했다:
 * 건강 질문(HEALTH), 아직 없는 정보(가격·지속력·파는 곳), 받는 사람 성별, 싫은 향을 말하는 표현, 단 향.
 * 싫은 향: 부정하는 말 바로 앞 조각(쉼표·마침표·다른 부정하는 말 다음부터)에 나온 향. "덜"만 뒤 조각을 본다.
 */
final class ScentMapRules {

    static final String PATH = "consult/gift_scent_map.json";

    // 짧은 낱말이 다른 말 속에 걸리지 않게: 앞은 한글이 아니어야 하고("약"이 "두통약"·"절약"에 걸리지 않게),
    // 짧은 낱말은 뒤도 끝이거나 조사여야 한다("약속", "형태"에 걸리지 않게)
    private static final String START = "(?<![가-힣])";
    private static final String END = "(?=$|[^가-힣]|(?:은|는|이|가|을|를|도|만|에|의|와|과|랑|이랑|하고|한테|에게|께|께서|으로|로|처럼|이나|나)(?![가-힣]))";

    private static final Pattern HEALTH = Pattern.compile(START + "(임산부|임신|수유|알레르기|아토피|천식)|" + START + "약" + END);
    private static final Map<Unsupported, Pattern> UNSUPPORTED = Map.of(
            Unsupported.PRICE, Pattern.compile("만 ?원|" + START + "원 이하|" + START + "(가격|저렴|비싼)"),
            Unsupported.LONGEVITY, Pattern.compile(START + "(오래가는|오래 가는|지속력)"),
            Unsupported.STORE, Pattern.compile(START + "(어디서 사|파는|올리브영|백화점)"));
    private static final Pattern FEMALE = Pattern.compile(START
            + "(엄마|어머니|여자친구|언니|누나|여동생|아내|할머니|여자|여성)" + END);
    private static final Pattern MALE = Pattern.compile(START
            + "(아빠|아버지|남자친구|오빠|형|남동생|남편|할아버지|남자|남성)" + END);   // END 때문에 "여성스러운"은 걸리지 않는다

    /** 받는 사람이나 찾는 성별을 말했는지. 성별을 알 수 없는 사람(친구, 부모님 등)과 "선물", "여성용"도 본다 */
    private static final Pattern RECIPIENT = Pattern.compile(START + "(?:선물|(?:여성|남성|여자|남자)용|공용|남녀|줄(?= )|드릴|주려고|"
            + "(?:친구|남친|여친|동생|형제|자매|부모님|이모|고모|삼촌|장모님|장인어른|시어머니|시아버지|와이프|신랑|애인|연인|커플|딸|아들|조카"
            + "|아이|선생님|교수님|스승님|상사|사장님|팀장님|동료|선배|후배|지인)(?:들|분)?" + END + ")");

    /** 앞 조각을 부정하는 말. "~지 않게"는 "지 "까지 앞 조각에 남겨서 "달지"를 알아보게 한다 */
    private static final Pattern NEG_BEFORE = Pattern.compile(
            "싫|말고|빼고|안 나는|않은|안 좋아|질색|별로|제외|없으면|(?<=지 )않게");
    /** 뒤 조각을 부정하는 말. 예) 덜 단 향 */
    private static final Pattern NEG_AFTER = Pattern.compile(START + "덜(?![가-힣])");
    private static final Pattern PUNCT = Pattern.compile("[,.!?]");

    /** 문장에 keywords 중 하나가 나오면 feels, seasons를 더한다 */
    private record Entry(List<Pattern> keywords, List<String> feels, List<String> seasons) {
        boolean matches(String text) {
            return keywords.stream().anyMatch(p -> p.matcher(text).find());
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    ScentMapRules() {
        try (InputStream in = new ClassPathResource(PATH).getInputStream()) {
            JsonNode root = new ObjectMapper().readTree(in);
            // 변환표 낱말은 노트북과 같이 글자 그대로 찾는다
            root.path("situations").forEach(s -> entries.add(new Entry(literal(s.path("keywords")), strings(s.path("feels")), List.of())));
            root.path("seasons").forEach(s -> entries.add(new Entry(literal(s.path("keywords")), List.of(), strings(s.path("seasons")))));
        } catch (IOException e) {
            throw new UncheckedIOException(PATH + " 파일을 읽지 못했습니다.", e);
        }
        entries.add(new Entry(List.of(Pattern.compile(START + "(달지|달달|단 거|단 향)")), List.of("sweet"), List.of()));
    }

    /** 문장에서 조건을 만든다. 건강 질문이면 HEALTH, 향 느낌을 하나도 못 찾으면 VAGUE. */
    Extraction extract(String text) {
        List<String> unsupported = new ArrayList<>();
        for (Unsupported u : Unsupported.values()) {   // 안내 순서는 enum 순서
            if (UNSUPPORTED.get(u).matcher(text).find()) {
                unsupported.add(u.name());
            }
        }
        Target target = target(text);
        if (HEALTH.matcher(text).find()) {
            return ConsultRules.clean(Type.HEALTH, List.of(), List.of(), List.of(), unsupported, target);
        }
        Set<String> avoid = avoided(text);
        Set<String> want = new TreeSet<>();
        Set<String> seasons = new TreeSet<>();
        for (Entry e : entries) {
            if (e.matches(text)) {
                want.addAll(e.feels());
                seasons.addAll(e.seasons());
            }
        }
        want.removeAll(avoid);
        return ConsultRules.clean(Type.RECOMMEND, List.copyOf(want), List.copyOf(avoid), List.copyOf(seasons), unsupported, target);
    }

    static Target target(String text) {
        boolean female = FEMALE.matcher(text).find();
        boolean male = MALE.matcher(text).find();
        return female == male ? Target.NONE : female ? Target.FEMALE : Target.MALE;
    }

    /** 문장에 받는 사람이 나왔는지. 나왔으면 성별을 몰라도 저장해 둔 "찾는 향수"를 쓰지 않는다. */
    static boolean hasRecipient(String text) {
        return FEMALE.matcher(text).find() || MALE.matcher(text).find() || RECIPIENT.matcher(text).find();
    }

    private Set<String> avoided(String text) {
        List<int[]> before = spans(NEG_BEFORE, text);
        List<int[]> after = spans(NEG_AFTER, text);
        List<int[]> all = new ArrayList<>(before);
        all.addAll(after);
        Set<String> avoid = new TreeSet<>();
        for (int[] cut : before) {
            int start = 0;
            Matcher p = PUNCT.matcher(text.substring(0, cut[0]));
            while (p.find()) {
                start = Math.max(start, p.end());
            }
            for (int[] other : all) {
                if (other[1] <= cut[0]) {
                    start = Math.max(start, other[1]);
                }
            }
            addFeels(text.substring(start, cut[0]), avoid);
        }
        for (int[] cut : after) {
            int end = text.length();
            Matcher p = PUNCT.matcher(text);
            if (p.find(cut[1])) {
                end = p.start();
            }
            for (int[] other : all) {
                if (other[0] >= cut[1]) {
                    end = Math.min(end, other[0]);
                }
            }
            addFeels(text.substring(cut[1], end), avoid);
        }
        return avoid;
    }

    /** 조각에 나온 향 느낌: 변환표 낱말과 화면의 향 느낌 이름(예: 시트러스) */
    private void addFeels(String chunk, Set<String> out) {
        entries.stream().filter(e -> e.matches(chunk)).forEach(e -> out.addAll(e.feels()));
        for (Map.Entry<String, String> label : ConsultRules.FEEL_LABELS.entrySet()) {
            if (chunk.contains(label.getValue())) {
                out.add(label.getKey());
            }
        }
    }

    private static List<int[]> spans(Pattern p, String text) {
        List<int[]> out = new ArrayList<>();
        Matcher m = p.matcher(text);
        while (m.find()) {
            out.add(new int[] { m.start(), m.end() });
        }
        return out;
    }

    private static List<Pattern> literal(JsonNode keywords) {
        return strings(keywords).stream().map(k -> Pattern.compile(Pattern.quote(k))).toList();
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        node.forEach(n -> out.add(n.asString()));
        return out;
    }
}
