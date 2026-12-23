package com.hyangnote.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.hyangnote.backend.BackendApplication;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultService;
import com.hyangnote.backend.perfume.PerfumeService;
import com.hyangnote.backend.perfume.SimilarPerfumeScheduler;
import com.hyangnote.backend.perfumerequest.PerfumeRequestRepository;
import com.hyangnote.backend.perfumerequest.PerfumeRequestService;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.User;
import com.hyangnote.backend.user.Visitor;

import tools.jackson.databind.json.JsonMapper;

/**
 * 향수 추가 요청과 관리자 화면을 실제 480개 데이터와 실제 보안 설정으로 확인한다.
 * 커밋한 다음의 동작을 봐야 해서 롤백하지 않는다. 그래서 다른 테스트와 다른 DB를 띄우고, 넣은 것은 테스트마다 지운다.
 */
@SpringBootTest(properties = { "gemini.api-key=", "app.perfume-request.visitor-daily-limit=5",
        "app.perfume-request.daily-limit=1000" })
@AutoConfigureMockMvc
@ImportTestcontainers
class PerfumeRequestAndAdminTest {

    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16");

    /** 어디에도 없는 재료 조합: 압생트(DB에 없는 재료), 샌달우드(woody, creamy), 바닐라(sweet, warm) */
    static final String FORM = """
            {"brandName": "Test House", "brandNameKo": "테스트 하우스", "name": "Green Night", "nameKo": "그린 나이트",
             "concentration": "EDP", "notes": {"top": ["압생트"], "middle": [], "base": ["샌달우드", "바닐라"], "unstaged": []},
             "gender": "MALE", "family": "Oud Court", "character": ["salty", "smoky", "leathery", "rich"], "seasons": ["winter"],
             "timesOfDay": ["evening"], "priority": false}""";

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LoginUserService loginUserService;
    @Autowired ConsultService consultService;
    @Autowired TasteService tasteService;
    @Autowired PerfumeService perfumeService;
    @Autowired SimilarPerfumeScheduler similarPerfumeScheduler;
    @Autowired PerfumeRequestRepository requestRepository;
    Long adminId;

    @BeforeEach
    void setUp() {
        adminId = loginUserService.saveOrUpdate(User.Provider.KAKAO, "admin", "관리자").getId();
        jdbc.update("update users set role = 'ADMIN' where id = ?", adminId);
    }

    @AfterEach
    void cleanUp() throws Exception {
        PerfumeDataTest.waitForSimilar(similarPerfumeScheduler);
        jdbc.update("delete from perfume_request");
        jdbc.update("delete from similar_perfume");
        jdbc.update("delete from perfume where id > 480");   // 빈 DB에 넣은 원래 향수는 1~480번
        jdbc.update("delete from brand b where not exists (select 1 from perfume p where p.brand_id = b.id)");
        jdbc.update("delete from users");
        tasteService.onPerfumesChanged(null);
        consultService.onPerfumesChanged(null);
    }

    /** 세션에 남은 권한은 role, 회원 번호는 userId인 로그인 */
    private static RequestPostProcessor login(Long userId, String role) {
        return oauth2Login().authorities(new SimpleGrantedAuthority(role)).attributes(a -> a.put(LoginUserService.USER_ID, userId));
    }

    private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(login(adminId, "ROLE_ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions ask(UUID visitor, String brand, String name) throws Exception {
        return mockMvc.perform(post("/api/perfume-requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie(Visitor.COOKIE, visitor.toString()))
                .content(JsonMapper.shared().writeValueAsString(Map.of("brand", brand, "name", name))));
    }

    private Long create(String form) throws Exception {
        String body = admin(post("/api/admin/perfumes").content(form)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return JsonMapper.shared().readTree(body).get("id").asLong();
    }

    private Set<Long> consult(List<String> avoid, Target target) {
        return Set.copyOf(consultService.repick(new Conditions(List.of("salty", "smoky", "leathery", "rich"), avoid,
                List.of("winter")), target, Set.of()).perfumes().stream().map(p -> p.perfume().id()).toList());
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    @Test
    void 같은_요청은_한_줄로_합치고_한_사람은_하루에_한_번만_센다() throws Exception {
        UUID one = UUID.randomUUID();
        ask(one, "Unknown House", "Blue Moon").andExpect(status().isOk()).andExpect(jsonPath("$.existing", hasSize(0)));
        ask(one, "unknownhouse", " blue  moon ").andExpect(status().isOk());   // 같은 사람, 같은 요청
        ask(UUID.randomUUID(), "UNKNOWN HOUSE", "BlueMoon").andExpect(status().isOk());
        ask(UUID.randomUUID(), "Unknown House", "Red Moon").andExpect(status().isOk());
        // 아는 브랜드는 한글로 적어도 같은 요청
        ask(UUID.randomUUID(), "르라보", "없는 향").andExpect(status().isOk());
        ask(UUID.randomUUID(), "Le Labo", "르라보 없는향").andExpect(status().isOk());

        admin(get("/api/admin/requests")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].name").value("Blue Moon")).andExpect(jsonPath("$[0].count").value(2))
                .andExpect(jsonPath("$[1].brand").value("르라보")).andExpect(jsonPath("$[1].count").value(2))
                .andExpect(jsonPath("$[2].count").value(1));
        // 누가 요청했는지는 남기지 않는다
        assertThat(jdbc.queryForList("select column_name from information_schema.columns where table_name = 'perfume_request'",
                String.class)).containsExactlyInAnyOrder("id", "request_key", "brand", "name", "request_count", "rejected",
                        "perfume_id", "created_at");
    }

    @Test
    void 한_사람은_하루_5개까지이고_글자_수도_막는다() throws Exception {
        UUID one = UUID.randomUUID();
        for (int i = 1; i <= 5; i++) {
            ask(one, "Unknown House", "Moon " + i).andExpect(status().isOk());
        }
        ask(one, "Unknown House", "Moon 6").andExpect(status().isTooManyRequests());
        ask(one, "Unknown House", "Moon 1").andExpect(status().isOk());   // 이미 보낸 것은 다시 세지 않는다
        ask(UUID.randomUUID(), "Unknown House", "Moon 6").andExpect(status().isOk());
        assertThat(count("perfume_request")).isEqualTo(6);

        for (String[] bad : new String[][] { { "", "a" }, { "a", " \u200b " }, { "a".repeat(51), "a" }, { "a", "a".repeat(101) } }) {
            ask(UUID.randomUUID(), bad[0], bad[1]).andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/perfume-requests").contentType(MediaType.APPLICATION_JSON)
                .content("{\"brand\": \"a\", \"name\": \"b\"}")).andExpect(status().isForbidden());   // CSRF
    }

    private ResultActions askWithoutCookie(String name) throws Exception {
        return mockMvc.perform(post("/api/perfume-requests").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.shared().writeValueAsString(Map.of("brand", "Unknown House", "name", name))));
    }

    @Test
    void 쿠키가_없는_두_사람은_따로_세고_받은_쿠키로_보내면_이어서_센다() throws Exception {
        UUID one = UUID.fromString(askWithoutCookie("Moon 1").andExpect(status().isOk()).andReturn().getResponse()
                .getCookie(Visitor.COOKIE).getValue());
        askWithoutCookie("Moon 1").andExpect(status().isOk());   // 다른 사람이라 횟수가 올라간다
        ask(one, "Unknown House", "Moon 1").andExpect(status().isOk()).andExpect(cookie().doesNotExist(Visitor.COOKIE));
        assertThat(jdbc.queryForObject("select request_count from perfume_request", Integer.class)).isEqualTo(2);
        for (int i = 2; i <= 5; i++) {   // 첫 요청부터 세었으니 네 번 더
            ask(one, "Unknown House", "Moon " + i).andExpect(status().isOk());
        }
        ask(one, "Unknown House", "Moon 6").andExpect(status().isTooManyRequests());
        askWithoutCookie("Moon 6").andExpect(status().isOk());
    }

    @Test
    void 서버_전체_하루_한도를_넘으면_다른_사람도_막는다() {
        PerfumeRequestService small = new PerfumeRequestService(requestRepository, tasteService, Clock.systemUTC(), 5, 2);
        small.submit("Unknown House", "Moon 1", "v:1");
        small.submit("Unknown House", "Moon 2", "v:2");
        assertThatThrownBy(() -> small.submit("Unknown House", "Moon 3", "v:3")).isInstanceOfSatisfying(
                ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(count("perfume_request")).isEqualTo(2);
    }

    @Test
    void 이미_있는_향수면_저장하지_않고_알려_준다() throws Exception {
        for (String[] same : new String[][] { { "Le Labo", "Santal 33" }, { "lelabo", "SANTAL33" }, { "르 라보", "상탈33" },
                { "르라보", "Santal 33" }, { "르라보", "르라보 상탈 33" } }) {
            ask(UUID.randomUUID(), same[0], same[1]).andExpect(status().isOk())
                    .andExpect(jsonPath("$.existing[0].brand").value("Le Labo"))
                    .andExpect(jsonPath("$.existing[0].name").value("Santal 33"));
        }
        assertThat(count("perfume_request")).isZero();
    }

    @Test
    void 관리자_API는_로그인_안_했으면_401_관리자가_아니면_403() throws Exception {
        Long userId = loginUserService.saveOrUpdate(User.Provider.GOOGLE, "user", "회원").getId();
        for (String path : List.of("/requests", "/notes", "/suggestions?notes=로즈", "/requests?rejected=true", "/perfumes", "/perfumes/1")) {
            mockMvc.perform(get("/api/admin" + path)).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/admin" + path).with(login(userId, "ROLE_USER"))).andExpect(status().isForbidden());
        }
        for (MockHttpServletRequestBuilder write : List.of(post("/api/admin/perfumes"), put("/api/admin/perfumes/1"),
                delete("/api/admin/perfumes/1"), post("/api/admin/requests/1/reject"), post("/api/admin/requests/1/restore"))) {
            mockMvc.perform(write.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(FORM))
                    .andExpect(status().isUnauthorized());
        }
        for (MockHttpServletRequestBuilder write : List.of(post("/api/admin/perfumes"), put("/api/admin/perfumes/1"),
                delete("/api/admin/perfumes/1"), post("/api/admin/requests/1/reject"), post("/api/admin/requests/1/restore"))) {
            mockMvc.perform(write.with(login(userId, "ROLE_USER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(FORM))
                    .andExpect(status().isForbidden());
        }
        assertThat(count("perfume")).isEqualTo(480);
    }

    @Test
    void 권한을_뺏으면_세션에_ADMIN이_남아_있어도_바로_막힌다() throws Exception {
        admin(get("/api/admin/requests")).andExpect(status().isOk());
        jdbc.update("update users set role = 'USER' where id = ?", adminId);
        admin(get("/api/admin/requests")).andExpect(status().isForbidden());
        // 반대로 주면 다시 로그인하지 않아도 된다
        jdbc.update("update users set role = 'ADMIN' where id = ?", adminId);
        mockMvc.perform(get("/api/admin/requests").with(login(adminId, "ROLE_USER"))).andExpect(status().isOk());
    }

    @Test
    void 빈_칸이나_목록에_없는_값은_저장하지_않는다() throws Exception {
        for (String[] change : new String[][] {
                { "[\"압생트\"], \"middle\": [], \"base\": [\"샌달우드\", \"바닐라\"]", "[], \"middle\": [], \"base\": []" },   // 재료
                { "\"압생트\"", "\"없는 재료\"" }, { "\"Oud Court\"", "null" }, { "\"Oud Court\"", "\"Nope\"" },
                { "[\"salty\", \"smoky\", \"leathery\", \"rich\"]", "[]" }, { "\"salty\"", "\"nope\"" },
                { "[\"winter\"]", "[]" }, { "[\"evening\"]", "[]" }, { "[\"evening\"]", "[\"noon\"]" }, { "\"MALE\"", "null" }, { "\"Green Night\"", "\"  \"" }, { "\"Test House\"", "\"\"" },
                { "\"EDP\"", "\"XXX\"" } }) {
            assertThat(FORM).contains(change[0]);
            admin(post("/api/admin/perfumes").content(FORM.replace(change[0], change[1]))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.text").isNotEmpty());
        }
        assertThat(count("perfume")).isEqualTo(480);
    }

    @Test
    void 추가한_향수가_검색_상담_테스트에_바로_나오고_싫은_향으로_빠진다() throws Exception {
        assertThat(consult(List.of(), Target.NONE)).isNotEmpty();   // 목록을 먼저 메모리에 올려 둔다
        int before = tasteService.catalog().perfumes().size();
        ask(UUID.randomUUID(), "테스트하우스", "그린나이트").andExpect(status().isOk());

        Long id = create(FORM);

        mockMvc.perform(get("/api/perfumes").param("q", "그린나이트")).andExpect(jsonPath("$.content[0].id").value(id));
        mockMvc.perform(get("/api/perfumes/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.notes.base", hasSize(2)));
        assertThat(tasteService.catalog().perfumes()).hasSize(before + 1);
        assertThat(tasteService.catalog().indexById()).containsKey(id);
        assertThat(consult(List.of(), Target.NONE)).contains(id);
        assertThat(consult(List.of("sweet"), Target.NONE)).isNotEmpty().doesNotContain(id);   // 바닐라에서 나온 약한 향
        assertThat(consult(List.of("herbal"), Target.NONE)).doesNotContain(id);               // 압생트
        assertThat(consult(List.of(), Target.FEMALE)).doesNotContain(id);                     // DB의 성별(남성용)
        // DB에 없던 재료는 규칙표의 묶음으로 만든다
        assertThat(jdbc.queryForObject("select material_family from note where name = '압생트'", String.class))
                .isEqualTo("Aromatic herb");
        // 같은 향수를 찾던 요청은 목록에서 빠지고, 다시 요청하면 이미 있다고 알려 준다
        admin(get("/api/admin/requests")).andExpect(jsonPath("$", hasSize(0)));
        ask(UUID.randomUUID(), "Test House", "green night").andExpect(jsonPath("$.existing[0].id").value(id));
    }

    @Test
    void 공식_주소는_향수_다음_브랜드_순서이고_https만_받는다() throws Exception {
        Long id = create(FORM.replace("\"priority\"", "\"brandOfficialUrl\": \"https://test.example/ko\", \"priority\""));
        mockMvc.perform(get("/api/perfumes/" + id)).andExpect(jsonPath("$.officialUrl").value("https://test.example/ko"));
        String form = admin(get("/api/admin/perfumes/" + id)).andExpect(jsonPath("$.officialUrl").isEmpty()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String none = "\"officialUrl\":null";
        assertThat(form).contains(none, "\"brandOfficialUrl\":\"https://test.example/ko\"");
        for (String bad : List.of("http://test.example", "javascript:alert(1)", "https://", "https://a b.example", "https://user@test.example",
                "//test.example", "https://test.example/" + "a".repeat(500))) {
            admin(put("/api/admin/perfumes/" + id).content(form.replace(none, "\"officialUrl\":\"" + bad + "\"")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.text").isNotEmpty());
            admin(put("/api/admin/perfumes/" + id).content(form.replace("https://test.example/ko", bad))).andExpect(status().isBadRequest());
        }
        admin(put("/api/admin/perfumes/" + id).content(form.replace(none, "\"officialUrl\":\" https://test.example/green \"")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/perfumes/" + id)).andExpect(jsonPath("$.officialUrl").value("https://test.example/green"));
        // 브랜드 주소를 보내지 않으면 그대로 두고, 빈칸으로 보내면 지운다
        create(FORM.replace("\"EDP\"", "\"EDT\""));
        assertThat(jdbc.queryForObject("select official_url from brand where name = 'Test House'", String.class)).isEqualTo("https://test.example/ko");
        admin(put("/api/admin/perfumes/" + id).content(form.replace("https://test.example/ko", ""))).andExpect(status().isNoContent());
        assertThat(perfumeService.findById(id).officialUrl()).isNull();
    }

    @Test
    void 추가한_향수를_고칠_수_있고_같은_향수는_막는다() throws Exception {
        Long id = create(FORM);
        String form = admin(get("/api/admin/perfumes/" + id)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // 재료 하나는 그대로 두고 바꾼다 (지우고 다시 넣어도 unique 제약에 걸리지 않는지)
        admin(put("/api/admin/perfumes/" + id).content(form.replace("\"바닐라\"", "\"머스크\"").replace("Green Night", "Green Day")))
                .andExpect(status().isNoContent());
        assertThat(perfumeService.findById(id).name()).isEqualTo("Green Day");
        assertThat(perfumeService.findById(id).notes().base()).containsExactly("샌달우드", "머스크");
        assertThat(consult(List.of("sweet"), Target.NONE)).contains(id);   // 바닐라가 빠져서 달지 않다

        admin(post("/api/admin/perfumes").content(FORM.replace("Green Night", "greenday").replace("그린 나이트", "")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.text").isNotEmpty());
        create(FORM.replace("Green Night", "Green Day").replace("\"EDP\"", "\"EDT\""));   // 종류가 다르면 된다
    }

    @Test
    void 요청에서_이름을_고쳐_추가하거나_거절하면_목록에서_빠진다() throws Exception {
        ask(UUID.randomUUID(), "Test Haus", "그린 나잇").andExpect(status().isOk());
        ask(UUID.randomUUID(), "Unknown House", "Blue Moon").andExpect(status().isOk());
        Long first = jdbc.queryForObject("select id from perfume_request where name = '그린 나잇'", Long.class);
        Long second = jdbc.queryForObject("select id from perfume_request where name = 'Blue Moon'", Long.class);

        Long id = create(FORM.replaceFirst("\\{", "{\"requestId\": " + first + ","));
        admin(post("/api/admin/requests/" + second + "/reject")).andExpect(status().isNoContent());

        admin(get("/api/admin/requests")).andExpect(jsonPath("$", hasSize(0)));
        // 거절한 요청은 따로 볼 수 있고, 되돌리면 목록에 다시 나온다
        admin(get("/api/admin/requests?rejected=true")).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].id").value(second));
        admin(post("/api/admin/requests/" + second + "/restore")).andExpect(status().isNoContent());
        admin(get("/api/admin/requests?rejected=true")).andExpect(jsonPath("$", hasSize(0)));
        admin(get("/api/admin/requests")).andExpect(jsonPath("$[0].id").value(second));
        ask(UUID.randomUUID(), "Test Haus", "그린 나잇").andExpect(jsonPath("$.existing[0].id").value(id));
    }

    @Test
    void 재료로_향_느낌과_계열과_계절과_시간대를_제안한다() throws Exception {
        admin(get("/api/admin/suggestions").param("notes", "바닐라", "샌달우드")).andExpect(status().isOk())
                .andExpect(jsonPath("$.character", contains("sweet", "woody", "warm", "creamy")))
                .andExpect(jsonPath("$.family").isNotEmpty())
                .andExpect(jsonPath("$.seasons", hasItem("autumn")))
                .andExpect(jsonPath("$.timesOfDay", contains("day", "evening")));
        admin(get("/api/admin/suggestions").param("notes", "없는 재료")).andExpect(status().isBadRequest());
        admin(get("/api/admin/notes")).andExpect(jsonPath("$", hasSize(420))).andExpect(jsonPath("$[*].name", not(hasItem(""))));
    }

    @Test
    void 규칙표는_analysis의_원본과_같다() throws Exception {
        assertThat(new ClassPathResource("data/note_feel_rules.csv").getContentAsString(StandardCharsets.UTF_8).lines())
                .as("analysis/retag/note_feel_rules.csv를 다시 복사하세요")
                .containsExactlyElementsOf(Files.readAllLines(Path.of("../analysis/retag/note_feel_rules.csv")));
    }
}
