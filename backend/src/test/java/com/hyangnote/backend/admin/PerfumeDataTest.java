package com.hyangnote.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.hyangnote.backend.BackendApplication;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultService;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.perfume.SimilarPerfumeScheduler;
import com.hyangnote.backend.perfumerequest.PerfumeRequestService;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.User;

import tools.jackson.databind.json.JsonMapper;

/**
 * DB가 향수 데이터의 기준인지: 처음 채우기, 원래 향수 고치기와 삭제, 비슷한 향수 바로 계산, 서버 다시 켜기.
 * 원래 480개를 바꾸므로 다른 테스트와 다른 DB를 쓰고, 테스트마다 서버가 처음 채운 상태로 되돌린다.
 */
@SpringBootTest(properties = "gemini.api-key=")
@AutoConfigureMockMvc
@ImportTestcontainers
class PerfumeDataTest {

    @ServiceConnection
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16");

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LoginUserService loginUserService;
    @Autowired AdminPerfumeService adminService;
    @Autowired ConsultService consultService;
    @Autowired TasteService tasteService;
    @Autowired PerfumeRequestService requestService;
    @Autowired SimilarPerfumeScheduler scheduler;
    Long adminId;

    @BeforeEach
    void setUp() throws Exception {
        waitForSimilar(scheduler);
        List<String> seeded = List.of("brand", "note", "perfume", "perfume_note", "similar_perfume");
        if (jdbc.queryForObject("select to_regclass('seed_perfume') is null", Boolean.class)) {
            for (String table : seeded) {   // 서버가 켜지면서 빈 DB에 넣은 그대로를 복사해 둔다
                jdbc.execute("create table seed_" + table + " as table " + table);
            }
        }
        jdbc.execute("truncate perfume, brand, note, perfume_note, similar_perfume, perfume_reaction, owned_perfume, perfume_view, perfume_request, users cascade");
        for (String table : seeded) {
            jdbc.execute("insert into " + table + " select * from seed_" + table);
        }
        tasteService.onPerfumesChanged(null);
        consultService.onPerfumesChanged(null);
        adminId = loginUserService.saveOrUpdate(User.Provider.KAKAO, "admin", "관리자").getId();
        jdbc.update("update users set role = 'ADMIN' where id = ?", adminId);
    }

    /** 뒤에서 하는 계산은 한 줄로 서서, 빈 일을 하나 넣고 기다리면 앞의 계산이 모두 끝난 것이다. */
    static void waitForSimilar(SimilarPerfumeScheduler scheduler) throws Exception {
        ((ExecutorService) ReflectionTestUtils.getField(scheduler, "worker")).submit(() -> { }).get(60, TimeUnit.SECONDS);
    }

    private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(oauth2Login().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .attributes(a -> a.put(LoginUserService.USER_ID, adminId))).with(csrf()).contentType(MediaType.APPLICATION_JSON));
    }

    private String form(Long id) throws Exception {
        return admin(get("/api/admin/perfumes/" + id)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
    }

    private void save(Long id, String form) throws Exception {
        admin(put("/api/admin/perfumes/" + id).content(form)).andExpect(status().isNoContent());
    }

    private Long idOf(String brand, String name) {
        return jdbc.queryForObject("select p.id from perfume p join brand b on b.id = p.brand_id where b.name = ? and p.name = ?"
                + " order by p.concentration limit 1", Long.class, brand, name);
    }

    private Map<String, Object> row(Long id) {
        return jdbc.queryForMap("select * from perfume where id = ?", id);
    }

    private int count(String from) {
        return jdbc.queryForObject("select count(*) from " + from, Integer.class);
    }

    private List<?> snapshot() {
        return List.of(jdbc.queryForList("select * from perfume order by id"), jdbc.queryForList("select * from perfume_note order by id"),
                jdbc.queryForList("select * from note order by id"), jdbc.queryForList("select * from brand order by id"));
    }

    private static List<Map<String, String>> csv(String name) throws Exception {
        try (var in = new InputStreamReader(new ClassPathResource("data/" + name).getInputStream(), StandardCharsets.UTF_8)) {
            return PerfumeCsvLoader.rows(in);
        }
    }

    @Test
    void 빈_DB에는_CSV의_480개가_모든_값과_함께_들어간다() throws Exception {
        assertThat(count("perfume")).isEqualTo(480);
        assertThat(count("note where material_family is null")).isZero();
        List<Map<String, Object>> rows = jdbc.queryForList("select b.name as brand, p.* from perfume p join brand b on b.id = p.brand_id order by p.id");
        List<Map<String, String>> perfumes = csv("perfumes.csv");
        List<Map<String, String>> pool = csv("consult_pool.csv");
        List<Map<String, String>> contains = csv("perfume_contains.csv");
        for (int i = 0; i < 480; i++) {
            Map<String, Object> row = rows.get(i);
            assertThat(row.get("brand")).isEqualTo(perfumes.get(i).get("brand")).isEqualTo(pool.get(i).get("brand"));
            assertThat(row.get("name")).isEqualTo(perfumes.get(i).get("name")).isEqualTo(contains.get(i).get("name"));
            assertThat(row.get("times_of_day")).isEqualTo(perfumes.get(i).get("times_of_day"));
            assertThat(row.get("gender")).isEqualTo(
                    pool.get(i).get("confidence").equals("high") ? pool.get(i).get("gender").toUpperCase() : "UNISEX");
            assertThat(row.get("priority")).isEqualTo(pool.get(i).get("priority").equals("1"));
            assertThat(row.get("contained_feels")).isEqualTo(contains.get(i).get("contains"));
        }
        // 브랜드 공식 사이트도 들어간다 (확실하지 않아 비워 둔 두 곳만 빼고 모두)
        assertThat(jdbc.queryForList("select name from brand where official_url is null order by name", String.class))
                .containsExactly("Cacharel", "Tommy Hilfiger");
        assertThat(jdbc.queryForObject("select official_url from brand where name = 'Dior'", String.class)).isEqualTo("https://www.dior.com/ko_kr");
        assertThat(jdbc.queryForList("select main_feels from perfume where main_feels is not null", String.class))
                .containsExactly("sweet;earthy;warm");
    }

    @Test
    void 이미_있는_브랜드에_채우는_주소는_CSV와_같다() throws Exception {
        String sql = new ClassPathResource("db/migration/V10__add_owned_perfume_and_official_url.sql").getContentAsString(StandardCharsets.UTF_8);
        String goutal = new ClassPathResource("db/migration/V11__fix_goutal_official_url.sql").getContentAsString(StandardCharsets.UTF_8);
        assertThat(goutal).contains("'https://www.annickgoutal.com/'", "'https://www.goutalparis.com/'");
        sql = sql.replace("https://www.annickgoutal.com/", "https://www.goutalparis.com/");   // V11이 바꾼 값
        List<Map<String, String>> urls = csv("brand_urls.csv");
        assertThat(urls).extracting(r -> r.get("brand")).contains("Chanel").doesNotHaveDuplicates();
        assertThat(sql.lines().filter(l -> l.startsWith("    ('")).map(l -> l.replaceAll(",$", "")))
                .containsExactlyElementsOf(urls.stream().map(r -> "    ('" + r.get("brand").replace("'", "''") + "', '" + r.get("official_url") + "')").toList());
    }

    @Test
    void 원래_향수를_열어서_그대로_저장하면_아무_값도_바뀌지_않는다() {
        List<?> before = snapshot();
        for (long id = 1; id <= 480; id++) {
            adminService.update(id, adminService.form(id));
        }
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void 원래_향수를_고치면_화면에_없는_값은_남고_들어_있는_향은_필요할_때만_다시_계산한다() throws Exception {
        Long angel = idOf("Mugler", "Angel");
        Map<String, Object> before = row(angel);
        // 손으로 더한 약한 향과 상담용 주된 향은 재료와 향 느낌이 그대로면 남는다
        save(angel, form(angel).replace("\"name\":\"Angel\"", "\"name\":\"Angel Two\"").replace("\"priority\":true", "\"priority\":false")
                .replaceFirst("\"timesOfDay\":\\[[^]]*]", "\"timesOfDay\":[\"night\",\"day\"]"));
        Map<String, Object> after = row(angel);
        assertThat(after.get("name")).isEqualTo("Angel Two");
        assertThat(after.get("times_of_day")).isEqualTo("day;night");
        assertThat(after.get("priority")).isEqualTo(false);
        for (String same : List.of("description", "secondary_family", "source_url", "contained_feels", "main_feels", "character", "seasons")) {
            assertThat(after.get(same)).as(same).isEqualTo(before.get(same));
        }
        mockMvc.perform(get("/api/perfumes/" + angel)).andExpect(jsonPath("$.timesOfDay", hasSize(2)));

        save(angel, form(angel).replaceFirst("\"character\":\\[[^]]*]", "\"character\":[\"salty\"]"));
        assertThat(row(angel).get("contained_feels").toString()).startsWith("salty;");
        assertThat(row(angel).get("main_feels")).isNull();   // 새로 고른 향 느낌이 상담에도 쓰인다
        assertThat(row(angel).get("description")).isEqualTo(before.get("description"));
    }

    @Test
    void 고치거나_지운_다음_서버를_다시_켜도_그대로다() throws Exception {
        Long santal = idOf("Le Labo", "Santal 33");
        save(santal, form(santal).replace("\"name\":\"Santal 33\"", "\"name\":\"Santal 34\"").replaceFirst("\"top\":\\[[^]]*]", "\"top\":[\"로즈\"]"));
        admin(delete("/api/admin/perfumes/" + idOf("Mugler", "Angel"))).andExpect(status().isNoContent());
        jdbc.update("update note set material_family = '시험' where name = '로즈'");
        waitForSimilar(scheduler);
        List<?> before = snapshot();
        List<?> similar = jdbc.queryForList("select * from similar_perfume order by id");

        // 같은 DB로 서버를 하나 더 켠다 (CSV 읽기, Flyway, 비슷한 향수 계산까지 실제로 돈다)
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(BackendApplication.class).run(
                "--server.port=0", "--spring.datasource.url=" + DB.getJdbcUrl(), "--spring.datasource.username=" + DB.getUsername(),
                "--spring.datasource.password=" + DB.getPassword(), "--gemini.api-key=")) {
            assertThat(restarted.getBean(TasteService.class).catalog().perfumes()).hasSize(479);
            assertThat(snapshot()).isEqualTo(before);
            assertThat(jdbc.queryForList("select * from similar_perfume order by id")).isEqualTo(similar);
        }
    }

    @Test
    void 지우면_모든_화면에서_빠지고_대표_향수여도_깨지지_않는다() throws Exception {
        Long santal = idOf("Le Labo", "Santal 33");   // 우디 유형의 대표 향수
        Long brandId = jdbc.queryForObject("select id from brand where name = 'Le Labo'", Long.class);
        admin(put("/api/me/reactions/" + santal).content("{\"reaction\": \"LIKE\"}")).andExpect(status().isNoContent());
        admin(put("/api/me/owned/" + santal)).andExpect(status().isNoContent());
        admin(post("/api/perfumes/" + santal + "/views").content("{}")).andExpect(status().isNoContent());
        jdbc.update("insert into perfume_request (request_key, brand, name, request_count, rejected, perfume_id, created_at)"
                + " values ('lelabo\tsantal33', 'Le Labo', 'Santal 33', 3, false, ?, now())", santal);
        Conditions like = new Conditions(List.of("woody"), List.of(), List.of());
        jdbc.update("update perfume set character = 'woody', contained_feels = 'woody' where id = ?", santal);
        consultService.onPerfumesChanged(null);
        admin(get("/api/admin/perfumes").param("q", "산탈 33").param("page", "0")).andExpect(status().isOk());
        admin(get("/api/admin/perfumes").param("q", "santal33")).andExpect(jsonPath("$.content[0].likes").value(1));
        admin(get("/api/admin/requests")).andExpect(jsonPath("$", hasSize(0)));
        assertThat(representatives("woody")).contains(santal);
        assertThat(count("similar_perfume where similar_perfume_id = " + santal)).isPositive();

        admin(delete("/api/admin/perfumes/" + santal)).andExpect(status().isNoContent());

        // 비슷한 향수는 다시 계산하기를 기다리지 않고 바로 빠진다
        for (String table : List.of("perfume_note", "similar_perfume", "perfume_reaction", "owned_perfume", "perfume_view")) {
            assertThat(count(table + " where perfume_id = " + santal)).as(table).isZero();
        }
        assertThat(count("similar_perfume where similar_perfume_id = " + santal)).isZero();
        mockMvc.perform(get("/api/perfumes/" + santal)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/perfumes/" + santal + "/similar")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/perfumes").param("q", "santal33")).andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/perfumes").param("brand", brandId.toString()).param("size", "100"))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(santal.intValue()))));
        assertThat(representatives("woody")).hasSize(4).doesNotContain(santal);
        assertThat(tasteService.catalog().indexById()).doesNotContainKey(santal);
        admin(get("/api/me/perfumes")).andExpect(status().isOk()).andExpect(jsonPath("$.liked", hasSize(0)));
        admin(get("/api/me/recent-views")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        admin(get("/api/me/recommendations?limit=10")).andExpect(status().isOk());
        Set<Long> seen = new java.util.HashSet<>();
        for (int i = 0; i < 10; i++) {
            consultService.repick(like, Target.NONE, seen).perfumes().forEach(p -> seen.add(p.perfume().id()));
        }
        assertThat(seen).hasSize(30).doesNotContain(santal);
        admin(delete("/api/admin/perfumes/" + santal)).andExpect(status().isNotFound());

        // 이 향수로 끝났던 요청은 목록에 다시 나오고, 손님도 다시 요청할 수 있다
        admin(get("/api/admin/requests")).andExpect(jsonPath("$[0].name").value("Santal 33"));
        assertThat(requestService.submit("르라보", "santal 33", "v:1")).isEmpty();
        admin(get("/api/admin/requests")).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].count").value(4));

        // 브랜드의 향수를 모두 지우면 브랜드 목록에서도 빠진다
        for (Long id : jdbc.queryForList("select id from perfume where brand_id = ?", Long.class, brandId)) {
            admin(delete("/api/admin/perfumes/" + id)).andExpect(status().isNoContent());
        }
        mockMvc.perform(get("/api/brands")).andExpect(jsonPath("$[*].id", not(hasItem(brandId.intValue()))));
        mockMvc.perform(get("/api/brands/" + brandId)).andExpect(status().isNotFound());
    }

    private List<Long> representatives(String type) {
        return tasteService.type(type).representatives().stream().map(p -> p.id()).toList();
    }

    @Test
    void 추가하면_비슷한_향수가_바로_생기고_다른_향수에도_나오고_지우면_빠진다() throws Exception {
        Long santal = idOf("Le Labo", "Santal 33");
        // 상탈 33과 재료가 같은 다른 브랜드 향수
        String form = form(santal).replaceFirst("\"brandId\":\\d+", "\"brandId\":null").replaceFirst("\"brandName\":null", "\"brandName\":\"Test House\"")
                .replace("\"name\":\"Santal 33\"", "\"name\":\"Twin\"");
        String created = admin(post("/api/admin/perfumes").content(form)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        Long twin = JsonMapper.shared().readTree(created).get("id").asLong();
        assertThat(count("similar_perfume where perfume_id = " + santal)).isEqualTo(20);   // 계산하는 동안에도 다른 향수의 결과는 있다
        waitForSimilar(scheduler);
        mockMvc.perform(get("/api/perfumes/" + twin + "/similar")).andExpect(jsonPath("$", hasSize(10)))
                .andExpect(jsonPath("$[0].id").value(santal));
        mockMvc.perform(get("/api/perfumes/" + santal + "/similar")).andExpect(jsonPath("$[0].id").value(twin));

        // 재료를 바꾸면 다시 계산하고, 계절만 바꾸면 하지 않는다
        Object last = jdbc.queryForObject("select max(id) from similar_perfume", Long.class);
        save(twin, form(twin).replaceFirst("\"seasons\":\\[[^]]*]", "\"seasons\":[\"summer\"]"));
        waitForSimilar(scheduler);
        assertThat(jdbc.queryForObject("select max(id) from similar_perfume", Long.class)).isEqualTo(last);
        save(twin, form(twin).replaceFirst("\"top\":\\[[^]]*]", "\"top\":[\"레몬\"]"));
        waitForSimilar(scheduler);
        assertThat(jdbc.queryForObject("select max(id) from similar_perfume", Long.class)).isNotEqualTo(last);

        admin(delete("/api/admin/perfumes/" + twin)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/perfumes/" + santal + "/similar?limit=20")).andExpect(jsonPath("$[*].id", not(hasItem(twin.intValue()))));
        waitForSimilar(scheduler);
        assertThat(count("similar_perfume where perfume_id = " + santal)).isEqualTo(20);   // 빈자리도 다시 채워진다
    }
}
