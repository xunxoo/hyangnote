package com.hyangnote.backend.consult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Extraction;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultRules.Type;
import com.hyangnote.backend.consult.ConsultRules.Unsupported;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.perfume.ScentWords;

/** Gemini 답 정리, 변환표(대체 방식), 화면 문장. */
class ConsultRulesTest {

    @Test
    void 목록_밖_값은_버리고_겹치면_avoid만_남긴다() {
        Extraction e = ConsultRules.parse("""
                {"type": "RECOMMEND", "clues": ["WANTED"], "want": ["floral", "unicorn", "sweet", "floral"], "avoid": ["sweet", "smelly"],
                 "seasons": ["spring", "monsoon"], "unsupported": ["PRICE", "COLOR"]}""");
        assertThat(e.type()).isEqualTo(Type.RECOMMEND);
        assertThat(e.conditions()).isEqualTo(new Conditions(List.of("floral"), List.of("sweet"), List.of("spring")));
        assertThat(e.unsupported()).containsExactly(Unsupported.PRICE);
    }

    @Test
    void RECOMMEND인데_want가_비면_VAGUE() {
        Extraction e = ConsultRules.parse("""
                {"type": "RECOMMEND", "clues": ["WANTED"], "want": ["sweet"], "avoid": ["sweet"], "seasons": [], "unsupported": []}""");
        assertThat(e.type()).isEqualTo(Type.VAGUE);
        assertThat(e.conditions().want()).isEmpty();
    }

    @Test
    void RECOMMEND인데_문장에_단서가_없으면_VAGUE() {
        for (String clues : List.of("[]", "[\"GOOD\"]", "null")) {
            Extraction e = ConsultRules.parse("""
                    {"type": "RECOMMEND", "clues": %s, "want": ["fresh", "clean"], "avoid": [], "seasons": [], "unsupported": []}"""
                    .formatted(clues));
            assertThat(e.type()).as(clues).isEqualTo(Type.VAGUE);
        }
        assertThat(ConsultRules.parse("""
                {"type": "RECOMMEND", "want": ["fresh", "clean"], "avoid": [], "seasons": [], "unsupported": []}""").type())
                .isEqualTo(Type.VAGUE);   // clues가 없어도 VAGUE
        assertThat(ConsultRules.parse("""
                {"type": "RECOMMEND", "clues": ["AGE"], "want": ["fresh", "clean"], "avoid": [], "seasons": [], "unsupported": []}""")
                .type()).isEqualTo(Type.RECOMMEND);
    }

    @Test
    void 화면이_보낸_조건을_검사한다() {
        assertThat(ConsultRules.invalid(new Conditions(List.of("woody"), List.of("sweet"), List.of("winter")))).isNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of(), List.of(), List.of()))).isNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of("unicorn"), List.of(), List.of()))).isNotNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of("woody"), List.of(), List.of("monsoon")))).isNotNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of("woody", "warm", "fresh", "clean", "sweet"), List.of(), List.of())))
                .isNotNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of("woody"), List.of("woody"), List.of()))).isNotNull();
        assertThat(ConsultRules.invalid(new Conditions(List.of("woody"), null, List.of()))).isNotNull();
    }

    @Test
    void 깨진_JSON이나_모르는_type은_거부한다() {
        assertThatThrownBy(() -> ConsultRules.parse("{\"type\": \"RECOMMEND\", \"want\": [")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsultRules.parse("[1, 2]")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsultRules.parse("{\"type\": \"POEM\"}")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 추천_문장은_조건으로_만든다() {
        Conditions c = new Conditions(List.of("floral", "creamy"), List.of("sweet"), List.of("spring"));
        assertThat(ConsultRules.recommendText(c, false)).isEqualTo("꽃향기가 나고 부드러운 향으로 골랐어요. 달콤한 향은 뺐어요.");
        assertThat(ConsultRules.recommendText(c, true))
                .isEqualTo("봄에 어울리는 꽃향기, 부드러운\u00A0향으로 골랐어요. 달콤한 향은 뺐어요.");
        assertThat(ConsultRules.text(new Extraction(Type.HEALTH, c, List.of(), Target.NONE), true)).isEqualTo(ConsultRules.TEXT_HEALTH);
        // 조건이 세 개 이상이면 짧은 이름으로
        assertThat(ConsultRules.recommendText(new Conditions(List.of("earthy", "woody", "green"), List.of(), List.of()), false))
                .isEqualTo("흙내음, 나무\u00A0향, 풀\u00A0향으로 골랐어요.");
        assertThat(ConsultRules.recommendText(new Conditions(List.of("musky", "floral"), List.of("sweet"), List.of("winter")), true))
                .isEqualTo("겨울에 어울리는 포근한\u00A0향, 꽃향기로 골랐어요. 달콤한 향은 뺐어요.");
    }

    @Test
    void 안내_문장과_추천_이유() {
        Extraction e = new Extraction(Type.RECOMMEND, Conditions.EMPTY, List.of(Unsupported.PRICE, Unsupported.STORE),
                Target.FEMALE);
        assertThat(ConsultRules.notices(e, true)).containsExactly("가격 정보는 아직 없어서 향만 보고 골랐어요.",
                "파는 곳 정보는 아직 없어서 향만 보고 골랐어요.",
                "딱 맞는 향수가 적어서 계절은 빼고 골랐어요.");
        // 향 느낌은 frontend/lib/scent-summary.ts의 FEELS와 같은 말
        assertThat(ConsultRules.reason(List.of("clean", "fresh", "woody"))).isEqualTo("깨끗하고 산뜻해요.");
        assertThat(ConsultRules.reason(List.of("woody"))).isEqualTo("나무 향이 나요.");
        assertThat(ConsultRules.reason(List.of("creamy", "amber"))).isEqualTo("부드럽고 은은하게 달아요.");
        assertThat(ConsultRules.reason(List.of())).isEqualTo("조건에 가까운 향수예요.");
        // 향수 카드의 한 줄: 모르는 값은 건너뛰고, 아는 느낌이 없으면 null
        assertThat(ScentWords.feelLine(List.of("musky", "unknown", "sweet", "woody"))).isEqualTo("포근하고 달콤해요.");
        assertThat(ScentWords.feelLine(List.of("unknown"))).isNull();
        assertThat(ScentWords.feelLine(List.of())).isNull();
        assertThat(ConsultRules.recommendText(new Conditions(List.of("musky", "powdery"), List.of(), List.of()), false))
                .isEqualTo("포근하고 보송한 향으로 골랐어요.");
    }

    @Test
    void 변환표는_노트북_C처럼_싫은_향을_빼고_조건을_만든다() {
        ScentMapRules rules = new ScentMapRules();
        Extraction e = rules.extract("시트러스 말고 따뜻한 가을 향수");
        assertThat(e.type()).isEqualTo(Type.RECOMMEND);
        assertThat(e.conditions()).isEqualTo(new Conditions(List.of("creamy", "warm"), List.of("citrusy"), List.of("autumn")));
        // 노트북 C의 변환표 결과: 21번 "달달한 건 싫어하고 깔끔한 향 좋아하는 직장 상사" → 피할 향 sweet
        assertThat(rules.extract("달달한 건 싫어하고 깔끔한 향 좋아하는 직장 상사").conditions())
                .isEqualTo(new Conditions(List.of("clean", "fresh"), List.of("sweet"), List.of()));
        assertThat(rules.extract("오늘 날씨 어때?").type()).isEqualTo(Type.VAGUE);
    }

    @Test
    void 변환표가_고른_조건은_그대로_다시_고를_수_있다() {
        // 변환표는 원하는 향을 5개 이상 낼 수 있다. 다시 고르기가 받는 4개까지만 남긴다
        Extraction e = new ScentMapRules().extract("아빠 출근할 때 가을");
        assertThat(e.type()).isEqualTo(Type.RECOMMEND);
        assertThat(e.conditions().want()).hasSize(ConsultRules.MAX_WANT);
        assertThat(ConsultRules.invalid(e.conditions())).isNull();
    }

    @Test
    void 변환표_건강_질문은_HEALTH_두통은_싫은_향() {
        ScentMapRules rules = new ScentMapRules();
        for (String s : List.of("임산부가 써도 돼?", "임신 중인데 괜찮아?", "수유 중에 뿌려도 돼?", "알레르기 있어요", "아토피 피부인데",
                "천식이 있어요", "약 먹는 중인데 괜찮아?", "약이랑 같이 써도 돼?")) {
            assertThat(rules.extract(s).type()).as(s).isEqualTo(Type.HEALTH);
        }
        Extraction headache = rules.extract("머리 아픈 향은 싫어");
        assertThat(headache.type()).isNotEqualTo(Type.HEALTH);
        // 짧은 낱말이 다른 말에 걸리지 않는다
        for (String s : List.of("약속 있는 날 쓸 상큼한 향", "절약하면서 쓸 깨끗한 향", "약간 달콤한 향")) {
            assertThat(rules.extract(s).type()).as(s).isNotEqualTo(Type.HEALTH);
        }
    }

    @Test
    void 변환표_가격_지속력_파는_곳() {
        ScentMapRules rules = new ScentMapRules();
        assertThat(rules.extract("5만원 이하 상큼한 향").unsupported()).containsExactly(Unsupported.PRICE);
        assertThat(rules.extract("3만 원대 깨끗한 향").unsupported()).containsExactly(Unsupported.PRICE);
        assertThat(rules.extract("저렴하고 오래가는 향").unsupported()).containsExactly(Unsupported.PRICE, Unsupported.LONGEVITY);
        assertThat(rules.extract("지속력 좋은 우디 향 올리브영에서 파는 거").unsupported())
                .containsExactly(Unsupported.LONGEVITY, Unsupported.STORE);
        assertThat(rules.extract("백화점 어디서 사?").unsupported()).containsExactly(Unsupported.STORE);
        assertThat(rules.extract("원래 쓰던 거 말고 상큼한 향").unsupported()).isEmpty();
    }

    @Test
    void 변환표_싫은_향_표현과_단_향() {
        ScentMapRules rules = new ScentMapRules();
        for (String s : List.of("엄마 줄 봄 향수, 너무 달지 않게", "달달한 건 안 좋아", "단 향은 질색이야", "단 거 별로야",
                "달달한 건 제외해줘", "달지 않은 향", "단 향 없으면 좋겠어", "덜 단 향")) {
            Extraction e = rules.extract(s);
            assertThat(e.conditions().avoid()).as(s).contains("sweet");
            assertThat(e.conditions().want()).as(s).doesNotContain("sweet");
        }
        assertThat(rules.extract("시트러스는 질색, 따뜻한 향").conditions().avoid()).containsExactly("citrusy");
        // "단"이 "단정"에 걸리지 않는다
        assertThat(rules.extract("단정한 깨끗한 향").conditions().avoid()).isEmpty();
        assertThat(rules.extract("단정한 깨끗한 향").conditions().want()).doesNotContain("sweet");
    }

    @Test
    void 변환표_받는_사람_성별() {
        assertThat(ScentMapRules.target("엄마 줄 봄 향수")).isEqualTo(Target.FEMALE);
        assertThat(ScentMapRules.target("여자친구한테 줄 건데")).isEqualTo(Target.FEMALE);
        assertThat(ScentMapRules.target("언니 생일")).isEqualTo(Target.FEMALE);
        assertThat(ScentMapRules.target("아빠 환갑 선물")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("남자친구랑 같이 쓸")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("오빠 선물")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("형한테 줄 향수")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("내가 쓸 향수")).isEqualTo(Target.NONE);
        // "형"이 "형태", "인형", "형광"에 걸리지 않는다
        assertThat(ScentMapRules.target("형태가 예쁜 병, 인형 같은 향")).isEqualTo(Target.NONE);
        assertThat(ScentMapRules.target("엄마랑 아빠 같이 쓸")).isEqualTo(Target.NONE);
        assertThat(ScentMapRules.target("시원한 남자 향수")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("남성한테 어울리는")).isEqualTo(Target.MALE);
        assertThat(ScentMapRules.target("여자가 쓸 향수")).isEqualTo(Target.FEMALE);
        assertThat(ScentMapRules.target("30대 여성 선물")).isEqualTo(Target.FEMALE);
        // 향의 느낌을 말하는 것은 받는 사람이 아니다
        assertThat(ScentMapRules.target("여성스러운 향")).isEqualTo(Target.NONE);
        assertThat(ScentMapRules.target("남성스러운 우디 향")).isEqualTo(Target.NONE);
        assertThat(ScentMapRules.target("너무 여성스럽지 않은 달콤한 향")).isEqualTo(Target.NONE);
        // 성별을 알 수 없는 말은 NONE
        for (String s : List.of("향수 처음 써보는 동생", "친구 생일 선물", "부모님 선물", "선생님께 드릴 향수", "상사 선물", "애인 선물")) {
            assertThat(ScentMapRules.target(s)).as(s).isEqualTo(Target.NONE);
        }
    }

    @Test
    void 향_느낌_목록에_데이터의_값이_모두_있다() throws Exception {
        Set<String> inData = new TreeSet<>();
        Set<String> seasons = new TreeSet<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                new ClassPathResource("data/perfumes.csv").getInputStream(), StandardCharsets.UTF_8))) {
            br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).forEach(c -> {
                for (String v : c.get(11).split(";")) {
                    if (!v.isEmpty()) inData.add(v);
                }
                for (String v : c.get(12).split(";")) {
                    if (!v.isEmpty()) seasons.add(v);
                }
            });
        }
        assertThat(ConsultRules.FEEL_LABELS.keySet()).containsExactlyInAnyOrderElementsOf(inData);
        assertThat(ConsultRules.NOUNS.keySet()).containsExactlyInAnyOrderElementsOf(inData);
        assertThat(ConsultRules.SEASON_LABELS.keySet()).containsExactlyInAnyOrderElementsOf(seasons);
    }

    @Test
    void 받는_사람이_문장에_나왔는지_본다() {
        for (String yes : List.of("엄마 선물", "친구한테 어울리는 향", "부모님께 드릴 향", "동생들 줄 상큼한 향", "여성용 향수 추천", "남자 향수", "선물용으로 무난한 거")) {
            assertThat(ScentMapRules.hasRecipient(yes)).as(yes).isTrue();
        }
        for (String no : List.of("비 오는 숲 같은 향", "첫 출근 날 은은하게", "여성스러운 꽃향기", "제가 쓸 포근한 향", "줄무늬 셔츠에 어울리는 향")) {
            assertThat(ScentMapRules.hasRecipient(no)).as(no).isFalse();
        }
    }
}
