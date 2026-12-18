package com.hyangnote.backend.health;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 서버와 DB가 살아 있는지 확인하는 주소.
 * GET /api/health
 *  - DB 연결 성공: 200 OK, {"status":"UP","database":"UP"}
 *  - DB 연결 실패: 503 Service Unavailable, {"status":"DOWN","database":"DOWN"}
 * 나중에 AWS 로드밸런서나 모니터링이 이 주소를 주기적으로 호출해서 서버 상태를 판단할 수 있다.
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    // 생성자 주입: 스프링이 만들어 둔 JdbcTemplate을 넣어 준다.
    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        boolean dbUp = isDatabaseUp();

        Map<String, String> body = new LinkedHashMap<>();
        body.put("status", dbUp ? "UP" : "DOWN");
        body.put("database", dbUp ? "UP" : "DOWN");

        HttpStatus status = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(body);
    }

    // 가장 가벼운 쿼리(SELECT 1)를 보내 보고, 답이 오면 DB가 정상이라고 본다.
    private boolean isDatabaseUp() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return result != null && result == 1;
        } catch (Exception e) {
            return false;
        }
    }
}
