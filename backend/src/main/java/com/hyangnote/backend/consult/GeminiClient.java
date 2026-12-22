package com.hyangnote.backend.consult;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;


import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemini에 문장과 고를 수 있는 값 목록만 보내고, 정해진 JSON 형식(structured output)으로만 답을 받는다.
 * 키는 gemini.api-key (application-secret.yml 또는 환경변수 GEMINI_API_KEY). URL이 아니라 헤더로 보내고, 로그에 남기지 않는다.
 */
@Component
public class GeminiClient {

    /** 프롬프트나 답 형식을 바꾸면 올린다. 올리면 저장해 둔 답을 쓰지 않고 새로 받는다. */
    static final String PROMPT_VERSION = "consult-v3";

    /** rateLimited: 429. retryable: 503처럼 바로 실패해서 한 번 더 불러 볼 만한 것 (5xx, 연결 실패). 키는 메시지에 넣지 않는다. */
    public static class GeminiException extends Exception {
        private final boolean rateLimited;
        private final boolean retryable;

        public GeminiException(String message, boolean rateLimited) {
            this(message, rateLimited, false);
        }

        public GeminiException(String message, boolean rateLimited, boolean retryable) {
            super(message);
            this.rateLimited = rateLimited;
            this.retryable = retryable;
        }

        public boolean rateLimited() {
            return rateLimited;
        }

        public boolean retryable() {
            return retryable;
        }
    }

    /** 프롬프트와 답 형식. analysis/05_gift_search.ipynb도 같은 파일을 읽어 채점한다. 고치면 PROMPT_VERSION을 올린다 */
    static final String PROMPT_PATH = "consult/prompt.txt";
    static final String SCHEMA_PATH = "consult/schema.json";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient http;
    private final Map<String, Object> generationConfig;
    private final String prompt;

    public GeminiClient(@Value("${gemini.api-key:}") String apiKey, @Value("${app.consult.model}") String model,
            @Value("${app.consult.base-url}") String baseUrl, @Value("${app.consult.connect-timeout}") Duration connectTimeout,
            @Value("${app.consult.timeout}") Duration timeout) {
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.model = model;
        this.baseUrl = baseUrl;
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        this.prompt = read(PROMPT_PATH).replace("\r", "");   // git이 줄바꿈을 CRLF로 바꿔도 같은 글을 보낸다
        this.generationConfig = Map.of("responseMimeType", "application/json",
                "responseJsonSchema", MAPPER.readTree(read(SCHEMA_PATH)),
                "thinkingConfig", Map.of("thinkingLevel", "minimal"));   // 생각 단계는 가장 짧게. temperature는 이 모델이 무시해서 보내지 않는다
    }

    private static String read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(path + " 파일을 읽지 못했습니다.", e);
        }
    }

    public Duration timeout() {
        return timeout;
    }

    /** 키가 있어야 부른다. 없으면 서버는 그대로 켜지고 변환표로만 동작한다. */
    public boolean enabled() {
        return !apiKey.isEmpty();
    }

    public String model() {
        return model;
    }

    /** Gemini가 낸 JSON 글 (아직 검사 전). 실패·시간 초과·429면 GeminiException. */
    public String extract(String message) throws GeminiException {
        return extract(message, timeout);
    }

    /** timeout: 이번 호출에 쓸 수 있는 시간 (다시 부를 때는 남은 시간) */
    public String extract(String message, Duration timeout) throws GeminiException {
        String body = MAPPER.writeValueAsString(Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt(message))))),
                "generationConfig", generationConfig));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/models/" + model + ":generateContent"))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        CompletableFuture<HttpResponse<String>> future = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> response;
        try {
            response = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);   // 답을 다 받을 때까지 전체 시간 제한
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new GeminiException("시간 초과", false);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof HttpTimeoutException) {   // 요청의 시간 제한이 먼저 걸린 경우
                throw new GeminiException("시간 초과", false);
            }
            throw new GeminiException("연결 실패: " + e.getCause().getClass().getSimpleName(), false, true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeminiException("중단됨", false);
        }
        if (response.statusCode() == 429) {
            throw new GeminiException("한도 초과(429)", true);
        }
        if (response.statusCode() != 200) {
            throw new GeminiException("응답 상태 " + response.statusCode(), false, response.statusCode() >= 500);
        }
        try {
            StringBuilder text = new StringBuilder();
            for (JsonNode part : MAPPER.readTree(response.body()).path("candidates").path(0).path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asString(""));
                }
            }
            if (text.isEmpty()) {
                throw new GeminiException("답이 비어 있음", false);
            }
            return text.toString();
        } catch (RuntimeException e) {
            throw new GeminiException("응답 형식 오류", false);
        }
    }

    String prompt(String message) {
        return prompt.replace("{message}", message);
    }
}
