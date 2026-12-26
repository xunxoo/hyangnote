package com.hyangnote.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.sun.net.httpserver.HttpServer;

/**
 * 서버를 진짜로 껐다 켜며 로그인 유지, 로그아웃, 탈퇴와 쿠키 속성을 확인한다.
 * 카카오는 이 테스트 안의 작은 HTTP 서버가 대신한다 (로그인한 사람은 언제나 같은 회원).
 */
class LoginSessionTest {

    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16");
    static HttpServer kakao;
    static JdbcTemplate jdbc;
    final HttpClient http = HttpClient.newHttpClient();   // 리다이렉트를 따라가지 않는다

    @BeforeAll
    static void start() throws IOException {
        DB.start();
        DriverManagerDataSource dataSource = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        // 향수가 하나라도 있으면 CSV 480개를 넣지 않아서 빨리 켜진다
        jdbc.update("insert into brand (id, name) values (1, 'Test')");
        jdbc.update("insert into perfume (id, brand_id, name, gender, contained_feels) values (1, 1, 'Test', 'UNISEX', '')");

        kakao = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        answer("/token", "{\"access_token\": \"t\", \"token_type\": \"bearer\", \"expires_in\": 3600}");
        answer("/me", "{\"id\": 1, \"properties\": {\"nickname\": \"향기\"}}");
        kakao.start();
    }

    @AfterAll
    static void stop() {
        kakao.stop(0);
        DB.stop();
    }

    private static void answer(String path, String json) {
        kakao.createContext(path, exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private static ConfigurableApplicationContext run(String profile) {
        String provider = "http://localhost:" + kakao.getAddress().getPort();
        return new SpringApplicationBuilder(BackendApplication.class).profiles(profile).run("--server.port=0",
                "--DB_URL=" + DB.getJdbcUrl(), "--DB_USERNAME=" + DB.getUsername(), "--DB_PASSWORD=" + DB.getPassword(),
                "--FRONTEND_URL=https://hyangnote.test", "--GEMINI_API_KEY=not-used",
                "--spring.security.oauth2.client.provider.kakao.token-uri=" + provider + "/token",
                "--spring.security.oauth2.client.provider.kakao.user-info-uri=" + provider + "/me");
    }

    /** 브라우저 하나: 받은 쿠키를 기억했다가 다시 보낸다. setCookies: 이름 → 마지막 Set-Cookie 전체 */
    private class Browser {
        final Map<String, String> setCookies = new TreeMap<>();
        final String[] headers;
        String server;

        Browser(ConfigurableApplicationContext app, String... headers) {
            move(app);
            this.headers = headers;
        }

        void move(ConfigurableApplicationContext app) {
            server = "http://localhost:" + app.getEnvironment().getProperty("local.server.port");
        }

        String value(String cookie) {
            return setCookies.containsKey(cookie) ? setCookies.get(cookie).split(";")[0].split("=", 2)[1] : "";
        }

        HttpResponse<String> send(String method, String path) throws Exception {
            List<String> cookies = new ArrayList<>();
            setCookies.keySet().forEach(name -> cookies.add(name + "=" + value(name)));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(server + path))
                    .method(method, HttpRequest.BodyPublishers.noBody())
                    .header("Cookie", String.join("; ", cookies)).header("X-XSRF-TOKEN", value("XSRF-TOKEN"));
            if (headers.length > 0) {
                request.headers(headers);
            }
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            response.headers().allValues("Set-Cookie").forEach(c -> setCookies.put(c.split("=")[0], c));
            return response;
        }

        void login() throws Exception {
            String location = send("GET", "/oauth2/authorization/kakao").headers().firstValue("Location").orElseThrow();
            String state = location.replaceAll(".*[?&]state=([^&]+).*", "$1");
            assertThat(send("GET", "/login/oauth2/code/kakao?code=c&state=" + state).headers().firstValue("Location"))
                    .contains("https://hyangnote.test/");
            assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
        }
    }

    private static int sessions() {
        return jdbc.queryForObject("select count(*) from spring_session where principal_name is not null", Integer.class);
    }

    @Test
    void 껐다_켜도_로그인이_유지되고_로그아웃과_탈퇴_때_지워진다() throws Exception {
        Browser phone;
        try (ConfigurableApplicationContext app = run("local")) {
            phone = new Browser(app);
            phone.login();
            // 로컬 http: 지금처럼 Secure 없이
            assertThat(phone.setCookies.get("JSESSIONID"))
                    .contains("Max-Age=1209600", "Path=/", "HttpOnly", "SameSite=Lax").doesNotContain("Secure");
            phone.send("POST", "/api/perfumes/1/views");
            assertThat(phone.setCookies.get("XSRF-TOKEN")).doesNotContain("Secure");
        }

        try (ConfigurableApplicationContext app = run("prod")) {
            phone.move(app);
            assertThat(phone.send("GET", "/api/me").statusCode()).isEqualTo(200);   // 껐다 켠 뒤

            assertThat(phone.send("POST", "/api/logout").statusCode()).isEqualTo(204);
            assertThat(sessions()).isZero();
            assertThat(phone.send("GET", "/api/me").statusCode()).isEqualTo(401);

            // nginx가 https라고 알려 준 요청
            Browser pc = new Browser(app, "X-Forwarded-Proto", "https", "X-Forwarded-For", "203.0.113.7");
            assertThat(pc.send("GET", "/api/health").statusCode()).isEqualTo(200);
            assertThat(pc.send("POST", "/api/perfumes/1/views").statusCode()).isEqualTo(204);
            pc.login();
            assertThat(pc.setCookies).containsOnlyKeys("JSESSIONID", "XSRF-TOKEN", "hn_vid")
                    .allSatisfy((name, cookie) -> assertThat(cookie).contains("Secure"));

            // 한 기기에서 탈퇴하면 다른 기기의 로그인도 DB에서 지운다
            phone.login();
            assertThat(sessions()).isEqualTo(2);
            assertThat(pc.send("DELETE", "/api/me").statusCode()).isEqualTo(204);
            assertThat(sessions()).isZero();
            assertThat(phone.send("GET", "/api/me").statusCode()).isEqualTo(401);
        }
    }

    @Test
    void prod는_필요한_환경변수가_없으면_뜨지_않는다() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(BackendApplication.class).profiles("prod")
                .run("--server.port=0", "--DB_URL=" + DB.getJdbcUrl(), "--DB_USERNAME=u", "--DB_PASSWORD="))
                .hasStackTraceContaining("DB_PASSWORD, FRONTEND_URL");
    }
}
