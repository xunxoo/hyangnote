package com.hyangnote.backend.consult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.GeminiClient.GeminiException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 진짜 Gemini 대신 내 컴퓨터에 띄운 가짜 서버로 요청 모양, 시간 초과, 429, 깨진 응답을 확인한다. */
class GeminiClientTest {

    static final String KEY = "test-key-123";
    HttpServer server;
    final AtomicReference<HttpExchange> last = new AtomicReference<>();
    final AtomicReference<String> lastBody = new AtomicReference<>();

    private GeminiClient start(int status, String body, long delayMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta", ex -> {
            last.set(ex);
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
        return new GeminiClient(KEY, "test-model", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta",
                Duration.ofSeconds(2), Duration.ofMillis(500));
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void 키는_헤더로_보내고_URL에는_넣지_않는다_답은_생각을_뺀_글() throws Exception {
        GeminiClient client = start(200, """
                {"candidates": [{"content": {"parts": [{"text": "생각", "thought": true}, {"text": "{\\"type\\": \\"VAGUE\\"}"}]}}]}""", 0);
        assertThat(client.extract("좋은 거 추천해줘")).isEqualTo("{\"type\": \"VAGUE\"}");
        HttpExchange ex = last.get();
        assertThat(ex.getRequestURI().toString()).isEqualTo("/v1beta/models/test-model:generateContent").doesNotContain(KEY);
        assertThat(ex.getRequestHeaders().getFirst("x-goog-api-key")).isEqualTo(KEY);
        // 문장과 값 목록, 정해진 JSON 형식만 보낸다
        assertThat(lastBody.get()).contains("좋은 거 추천해줘", "responseJsonSchema", "floral(플로럴)", "PERFUME_NAME")
                .doesNotContain("temperature");
    }

    @Test
    void 시간이_넘으면_실패() throws Exception {
        GeminiClient client = start(200, "{}", 1500);
        long t = System.nanoTime();
        assertThatThrownBy(() -> client.extract("봄 향수")).isInstanceOf(GeminiException.class)
                .hasMessage("시간 초과").matches(e -> !((GeminiException) e).rateLimited());
        assertThat(Duration.ofNanos(System.nanoTime() - t)).isLessThan(Duration.ofMillis(1400));
    }

    @Test
    void 한도_오류_429() throws Exception {
        GeminiClient client = start(429, "{\"error\": {}}", 0);
        assertThatThrownBy(() -> client.extract("봄 향수")).isInstanceOf(GeminiException.class)
                .matches(e -> ((GeminiException) e).rateLimited());
    }

    @Test
    void 깨진_응답과_서버_오류는_실패() throws Exception {
        GeminiClient client = start(200, "<html>oops", 0);
        assertThatThrownBy(() -> client.extract("봄 향수")).isInstanceOf(GeminiException.class).hasMessage("응답 형식 오류");
        stop();
        GeminiClient broken = start(500, "{}", 0);
        assertThatThrownBy(() -> broken.extract("봄 향수")).isInstanceOf(GeminiException.class).hasMessage("응답 상태 500")
                .matches(e -> ((GeminiException) e).retryable());   // 5xx는 한 번 더 불러 볼 만하다
    }

    @Test
    void 프롬프트의_값_목록과_답_형식이_서버_목록과_같다() throws Exception {
        GeminiClient client = new GeminiClient(KEY, "m", "http://127.0.0.1:1", Duration.ofSeconds(1), Duration.ofSeconds(1));
        String prompt = client.prompt("봄 향수");
        assertThat(prompt).endsWith("문장: <<<봄 향수>>>\n")
                .contains("향 느낌: " + String.join(", ", ConsultRules.FEEL_LABELS.entrySet().stream()
                        .map(e -> e.getKey() + "(" + e.getValue() + ")").toList()) + "\n")
                .contains("계절: " + String.join(", ", ConsultRules.SEASON_LABELS.entrySet().stream()
                        .map(e -> e.getKey() + "(" + e.getValue() + ")").toList()) + "\n");
        JsonNode schema;
        try (InputStream in = new ClassPathResource(GeminiClient.SCHEMA_PATH).getInputStream()) {
            schema = new ObjectMapper().readTree(in);
        }
        List<String> types = new ArrayList<>();
        for (JsonNode branch : schema.get("anyOf")) {
            JsonNode p = branch.get("properties");
            p.get("type").get("enum").forEach(t -> types.add(t.asString()));
            assertThat(strings(p.get("avoid").get("items").get("enum"))).containsExactlyElementsOf(ConsultRules.FEEL_LABELS.keySet());
            assertThat(strings(p.get("want").get("items").get("enum"))).containsExactlyElementsOf(ConsultRules.FEEL_LABELS.keySet());
            assertThat(strings(p.get("seasons").get("items").get("enum"))).containsExactlyElementsOf(ConsultRules.SEASON_LABELS.keySet());
            assertThat(strings(p.get("unsupported").get("items").get("enum")))
                    .containsExactlyElementsOf(Arrays.stream(ConsultRules.Unsupported.values()).map(Enum::name).toList());
            assertThat(strings(p.get("target").get("enum")))
                    .containsExactlyElementsOf(Arrays.stream(ConsultRules.Target.values()).map(Enum::name).toList());
            assertThat(strings(p.get("clues").get("items").get("enum"))).containsExactlyInAnyOrderElementsOf(ConsultRules.CLUES);
            assertThat(strings(branch.get("required"))).contains("clues");
            // RECOMMEND면 want 2~4개, 아니면 빈 목록
            boolean recommend = p.get("type").get("enum").get(0).asString().equals("RECOMMEND");
            assertThat(p.get("want").path("minItems").asInt(0)).isEqualTo(recommend ? 2 : 0);
            assertThat(p.get("want").get("maxItems").asInt()).isEqualTo(recommend ? 4 : 0);
        }
        assertThat(types).containsExactlyInAnyOrderElementsOf(Arrays.stream(ConsultRules.Type.values()).map(Enum::name).toList());
    }

    private static List<String> strings(JsonNode node) {
        List<String> out = new ArrayList<>();
        node.forEach(n -> out.add(n.asString()));
        return out;
    }

    @Test
    void 키가_없으면_쓰지_않는다() {
        assertThat(new GeminiClient("  ", "m", "http://127.0.0.1:1", Duration.ofSeconds(1), Duration.ofSeconds(1)).enabled())
                .isFalse();
    }
}
