package com.hyangnote.backend.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.User;
import com.hyangnote.backend.user.Visitor;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 찾는 향수(여성용, 남성용)와 추천 평가를 실제 482개 데이터와 실제 보안 설정으로 확인한다. Gemini 키가 없어 상담은 변환표로 고른다. */
@SpringBootTest(properties = { "gemini.api-key=", "app.feedback.visitor-daily-limit=3", "app.consult.visitor-daily-limit=1000" })
@AutoConfigureMockMvc
@ImportTestcontainers
class FeedbackAndPreferredGenderTest {

    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16");

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LoginUserService loginUserService;
    Long userId;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from recommendation_feedback");
        jdbc.update("delete from users");
        userId = loginUserService.saveOrUpdate(User.Provider.KAKAO, "1", "향기").getId();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions mine(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.with(oauth2Login().attributes(a -> a.put(LoginUserService.USER_ID, userId))), body);
    }

    private static JsonNode json(ResultActions r) throws Exception {
        return JsonMapper.shared().readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static List<Long> ids(JsonNode perfumes) {
        List<Long> out = new ArrayList<>();
        perfumes.forEach(p -> out.add((p.has("perfume") ? p.get("perfume") : p).get("id").asLong()));
        return out;
    }

    private Set<String> genders(List<Long> ids) {
        return Set.copyOf(ids.stream().map(id -> jdbc.queryForObject("select gender from perfume where id = ?", String.class, id)).toList());
    }

    private void prefer(String gender, boolean ifEmpty) throws Exception {
        mine(put("/api/me/preferred-gender"), "{\"gender\": \"" + gender + "\"" + (ifEmpty ? ", \"ifEmpty\": true" : "") + "}").andExpect(status().isNoContent());
    }

    private String saved() {
        return jdbc.queryForObject("select preferred_gender from users where id = ?", String.class, userId);
    }

    private static List<List<String>> examples() throws Exception {
        try (var in = new ClassPathResource("taste/taste_config.json").getInputStream()) {
            List<List<String>> out = new ArrayList<>();
            JsonMapper.shared().readTree(in).get("examples").forEach(e -> {
                List<String> answers = new ArrayList<>();
                e.get("answers").forEach(a -> answers.add(a.asString()));
                out.add(answers);
            });
            return out;
        }
    }

    private static String answers(List<String> ids, String gender) {
        return JsonMapper.shared().writeValueAsString(ids).transform(a -> "{\"answers\": " + a
                + (gender == null ? "" : ", \"preferredGender\": \"" + gender + "\"") + "}");
    }

    @Test
    void 취향_테스트의_대표와_추천은_찾는_향수와_공용만_나오고_유형은_바뀌지_않는다() throws Exception {
        Set<String> female = new HashSet<>();
        Set<String> male = new HashSet<>();
        for (List<String> example : examples()) {
            JsonNode plain = json(send(post("/api/taste-test/result"), answers(example, null)));
            JsonNode f = json(send(post("/api/taste-test/result"), answers(example, "FEMALE")));
            JsonNode m = json(send(post("/api/taste-test/result"), answers(example, "MALE")));
            assertThat(json(send(post("/api/taste-test/result"), answers(example, "ANY")))).isEqualTo(plain);
            assertThat(f.at("/type/id")).isEqualTo(plain.at("/type/id")).isEqualTo(m.at("/type/id"));
            // 고르지 않았으면 대표 향수는 누구나 보는 유형 소개와 같다
            assertThat(plain.get("type")).isEqualTo(json(send(get("/api/taste-test/types/" + plain.at("/type/id").asString()), "")));
            List<Long> all = ids(plain.at("/type/representatives"));
            for (JsonNode chosen : List.of(f, m)) {
                List<Long> representatives = ids(chosen.at("/type/representatives"));
                String other = chosen == f ? "MALE" : "FEMALE";
                List<Long> kept = all.stream().filter(id -> !genders(List.of(id)).contains(other)).toList();
                assertThat(genders(representatives)).doesNotContain(other);
                assertThat(representatives.subList(0, kept.size())).isEqualTo(kept);
                assertThat(representatives).hasSize(Math.max(4, kept.size())).doesNotHaveDuplicates()
                        .doesNotContainAnyElementsOf(ids(chosen.get("recommendations")));
            }
            assertThat(f.get("recommendations")).hasSize(10);
            female.addAll(genders(ids(f.get("recommendations"))));
            male.addAll(genders(ids(m.get("recommendations"))));
        }
        assertThat(female).containsExactlyInAnyOrder("FEMALE", "UNISEX");
        assertThat(male).containsExactlyInAnyOrder("MALE", "UNISEX");
        send(post("/api/taste-test/result"), answers(examples().get(0), "WOMAN")).andExpect(status().isBadRequest());
    }

    @Test
    void 나를_위한_추천과_로그인한_취향_테스트는_저장한_값을_쓴다() throws Exception {
        JsonNode before = json(mine(get("/api/me/recommendations?limit=20"), ""));
        assertThat(genders(ids(before.get("perfumes")))).hasSize(3);
        prefer("MALE", false);
        assertThat(genders(ids(json(mine(get("/api/me/recommendations?limit=20"), "")).get("perfumes")))).containsExactlyInAnyOrder("MALE", "UNISEX");
        List<Long> tested = ids(json(mine(post("/api/taste-test/result"), answers(examples().get(0), null))).get("recommendations"));
        assertThat(genders(tested)).doesNotContain("FEMALE");
        assertThat(ids(json(mine(get("/api/me/taste-result"), "")).get("recommendations"))).isEqualTo(tested);
        assertThat(genders(ids(json(mine(get("/api/me/recommendations?limit=20"), "")).get("perfumes")))).doesNotContain("FEMALE");   // 테스트 결과로 추천할 때도
        prefer("ANY", false);
        assertThat(jdbc.update("delete from taste_result")).isEqualTo(1);
        assertThat(json(mine(get("/api/me/recommendations?limit=20"), ""))).isEqualTo(before);
    }

    @Test
    void 로그인하면_브라우저_값을_옮기고_이미_있으면_덮어쓰지_않는다() throws Exception {
        assertThat(saved()).isNull();
        mine(get("/api/me"), "").andExpect(jsonPath("$.preferredGender").value(nullValue()));
        prefer("FEMALE", true);
        assertThat(saved()).isEqualTo("FEMALE");
        prefer("MALE", true);
        assertThat(saved()).isEqualTo("FEMALE");
        loginUserService.saveOrUpdate(User.Provider.KAKAO, "1", "다시 로그인");
        assertThat(saved()).isEqualTo("FEMALE");
        prefer("ANY", false);   // 화면에서 직접 고르면 바뀐다. "상관없어요"도 고른 값이라 덮어쓰지 않는다
        prefer("MALE", true);
        mine(get("/api/me"), "").andExpect(jsonPath("$.preferredGender").value("ANY"));
        mine(put("/api/me/preferred-gender"), "{}").andExpect(status().isBadRequest());
        send(put("/api/me/preferred-gender"), "{\"gender\": \"MALE\"}").andExpect(status().isUnauthorized());

    }

    private JsonNode consult(boolean login, String message, String browser) throws Exception {
        String body = "{\"message\": \"" + message + "\"" + (browser == null ? "" : ", \"preferredGender\": \"" + browser + "\"") + "}";
        return json(login ? mine(post("/api/consult"), body) : send(post("/api/consult"), body));
    }

    @Test
    void 상담은_문장의_받는_사람_저장한_값_브라우저_값_순서로_따른다() throws Exception {
        JsonNode plain = consult(false, "겨울에 뿌릴 포근한 나무 향", null);
        assertThat(plain.get("target").asString()).isEqualTo("NONE");
        assertThat(consult(false, "겨울에 뿌릴 포근한 나무 향", "ANY")).isEqualTo(plain);
        JsonNode female = consult(false, "겨울에 뿌릴 포근한 나무 향", "FEMALE");
        assertThat(female.get("target").asString()).isEqualTo("FEMALE");
        assertThat(genders(ids(female.get("perfumes")))).doesNotContain("MALE");

        prefer("MALE", false);
        JsonNode male = consult(true, "겨울에 뿌릴 포근한 나무 향", "FEMALE");   // 회원이 저장한 값이 먼저
        assertThat(male.get("target").asString()).isEqualTo("MALE");
        assertThat(genders(ids(male.get("perfumes")))).doesNotContain("FEMALE");
        // 문장에 받는 사람이 있으면 저장한 값보다 먼저. 성별을 알 수 없는 사람이면 저장한 값을 쓰지 않고 전과 같이 고른다
        assertThat(consult(true, "엄마 줄 포근한 향", null).get("target").asString()).isEqualTo("FEMALE");
        assertThat(consult(true, "친구 생일에 줄 포근한 나무 향", null)).isEqualTo(consult(false, "친구 생일에 줄 포근한 나무 향", null));

        // 화면에서 바꾸면 그 값으로 다시 고르고(전체 포함) 저장하지 않는다
        for (String target : List.of("NONE", "FEMALE")) {
            JsonNode repick = json(mine(post("/api/consult"), "{\"conditions\": " + male.get("conditions") + ", \"target\": \"" + target + "\"}"));
            assertThat(repick.get("target").asString()).isEqualTo(target);
        }
        assertThat(saved()).isEqualTo("MALE");
    }

    @Test
    void 향수_찾기의_성별은_누른_것만_정확히_나오고_다른_필터와_같이_쓴다() throws Exception {
        int sum = 0;
        for (String gender : List.of("FEMALE", "MALE", "UNISEX")) {
            JsonNode page = json(send(get("/api/perfumes?size=100&gender=" + gender), ""));
            assertThat(genders(ids(page.get("content")))).containsExactly(gender);
            assertThat(page.get("totalElements").asInt())
                    .isEqualTo(jdbc.queryForObject("select count(*) from perfume where gender = ?", Integer.class, gender));
            sum += page.get("totalElements").asInt();
        }
        assertThat(sum).isEqualTo(482);
        JsonNode both = json(send(get("/api/perfumes").param("size", "100").param("gender", "MALE").param("family", "Wood & Root"), ""));
        assertThat(both.get("totalElements").asInt()).isPositive().isEqualTo(jdbc.queryForObject(
                "select count(*) from perfume where gender = 'MALE' and family = 'Wood & Root'", Integer.class));
        send(get("/api/perfumes?gender=ANY"), "").andExpect(status().isBadRequest());
        long id = ids(both.get("content")).get(0);
        send(get("/api/perfumes/" + id), "").andExpect(jsonPath("$.gender").value("MALE"));
    }

    private ResultActions rate(UUID visitor, String body) throws Exception {
        return send(post("/api/feedback").cookie(new Cookie(Visitor.COOKIE, visitor.toString())), body);
    }

    private static String taste(String type, boolean good, String ids) {
        return "{\"feature\": \"TASTE\", \"good\": " + good + ", \"typeId\": \"" + type + "\", \"perfumeIds\": " + ids + "}";
    }

    private int count() {
        return jdbc.queryForObject("select count(*) from recommendation_feedback", Integer.class);
    }

    @Test
    void 같은_결과에는_한_번만_답하고_하루_한도를_넘으면_429이고_누구인지_남기지_않는다() throws Exception {
        UUID me = UUID.randomUUID();
        rate(me, taste("woody", true, "[1, 2]")).andExpect(status().isNoContent());
        rate(me, taste("woody", true, "[1, 2]")).andExpect(status().isNoContent());
        rate(me, taste("woody", false, "[1, 2]")).andExpect(status().isNoContent());   // 답을 바꿔 보내도 처음 답만
        assertThat(jdbc.queryForList("select good from recommendation_feedback", Boolean.class)).containsExactly(true);

        rate(me, taste("woody", false, "[3]")).andExpect(status().isNoContent());
        rate(me, taste("floral", false, "[3]")).andExpect(status().isNoContent());
        rate(me, taste("floral", false, "[4]")).andExpect(status().isTooManyRequests());
        rate(UUID.randomUUID(), taste("woody", true, "[1, 2]")).andExpect(status().isNoContent());
        assertThat(count()).isEqualTo(4);
        assertThat(jdbc.queryForList("select column_name from information_schema.columns where table_name = 'recommendation_feedback'", String.class))
                .containsExactlyInAnyOrder("id", "feature", "good", "perfume_ids", "type_id", "want", "avoid", "seasons", "target", "created_on");
    }

    @Test
    void 잘못된_답은_400이고_메인_추천은_로그인해야_한다() throws Exception {
        String consult = "{\"feature\": \"CONSULT\", \"good\": true, \"perfumeIds\": [1], \"conditions\": {\"want\": [\"%s\"], \"avoid\": [], \"seasons\": []}}";
        for (String bad : List.of("{}", taste("nope", true, "[1]"), taste("woody", true, "[]"), taste("woody", true, "[999999]"),
                taste("woody", true, "[1,2,3,4,5,6,7,8,9,10,11]"), taste("woody", true, "[null]"), consult.formatted("nice"),
                "{\"feature\": \"CONSULT\", \"good\": true, \"perfumeIds\": [1]}")) {
            rate(UUID.randomUUID(), bad).andExpect(status().isBadRequest());
        }
        String home = "{\"feature\": \"HOME\", \"good\": false, \"perfumeIds\": [1]}";
        rate(UUID.randomUUID(), home).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/feedback").contentType(MediaType.APPLICATION_JSON).content(home)).andExpect(status().isForbidden());
        assertThat(count()).isZero();
        mine(post("/api/taste-test/result"), answers(examples().get(0), null)).andExpect(status().isOk());
        mine(post("/api/feedback"), home).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select type_id from recommendation_feedback", String.class))
                .isEqualTo(jdbc.queryForObject("select type_id from taste_result", String.class));
    }

    @Test
    void 관리자는_기능마다_최근_30일과_전체_만족도와_최근_별로예요를_본다() throws Exception {
        send(get("/api/admin/feedback"), "").andExpect(status().isUnauthorized());
        mine(get("/api/admin/feedback"), "").andExpect(status().isForbidden());
        jdbc.update("update users set role = 'ADMIN' where id = ?", userId);

        // 취향 테스트: 최근 30일(29일 전 포함) 3개 중 2개 좋음, 30일 전 것까지 4개 중 2개 좋음
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        Object[][] rows = { { true, 0 }, { true, 29 }, { false, 1 }, { false, 30 } };
        for (Object[] r : rows) {
            jdbc.update("insert into recommendation_feedback (feature, good, perfume_ids, type_id, created_on) values ('TASTE', ?, '2;999999;1', 'woody', ?)",
                    r[0], today.minusDays((int) r[1]));
        }
        rate(UUID.randomUUID(), """
                {"feature": "CONSULT", "good": false, "perfumeIds": [5], "target": "MALE",
                 "conditions": {"want": ["woody"], "avoid": ["sweet"], "seasons": []}}""").andExpect(status().isNoContent());

        mine(get("/api/admin/feedback"), "").andExpect(status().isOk())
                .andExpect(jsonPath("$.scores[0].feature").value("TASTE"))
                .andExpect(jsonPath("$.scores[0].recent.count").value(3))
                .andExpect(jsonPath("$.scores[0].recent.satisfaction").value(67))
                .andExpect(jsonPath("$.scores[0].total.count").value(4))
                .andExpect(jsonPath("$.scores[0].total.satisfaction").value(50))
                .andExpect(jsonPath("$.scores[1].total.satisfaction").value(0))
                .andExpect(jsonPath("$.scores[2].feature").value("HOME"))
                .andExpect(jsonPath("$.scores[2].total.count").value(0))
                .andExpect(jsonPath("$.scores[2].total.satisfaction").value(nullValue()))
                .andExpect(jsonPath("$.recentBad", hasSize(3)))
                .andExpect(jsonPath("$.recentBad[0].conditions.avoid[0]").value("sweet"))
                .andExpect(jsonPath("$.recentBad[0].target").value("MALE"))
                .andExpect(jsonPath("$.recentBad[0].perfumes[0].id").value(5))
                .andExpect(jsonPath("$.recentBad[1].typeName").isNotEmpty())
                .andExpect(jsonPath("$.recentBad[1].perfumes[*].id", contains(2, 1)));   // 없는 향수는 빠진다
    }
}
