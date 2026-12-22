package com.hyangnote.backend.consult;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.myperfume.MyPerfumeController;
import com.hyangnote.backend.user.LoginUserService;

/**
 * POST /api/consult  {"message": "엄마 줄 봄 향수, 너무 달지 않게"}  향 상담. 로그인 없이 쓸 수 있고, CSRF 토큰은 필요하다.
 * 문장은 앞뒤 공백을 빼고 1~200자, 아니면 400. 방문자 한 명당 하루 한도를 넘으면 429와 안내 문장.
 */
@RestController
public class ConsultController {

    static final int MAX_LENGTH = 200;
    static final String LIMIT_TEXT = "오늘은 여기까지 도와드릴 수 있어요. 내일 다시 찾아 주세요.";

    public record ConsultRequest(String message) {
    }

    public record LimitResponse(String text) {
    }

    private final ConsultService service;

    public ConsultController(ConsultService service) {
        this.service = service;
    }

    @PostMapping("/api/consult")
    public ResponseEntity<?> consult(@RequestBody(required = false) ConsultRequest request,
            @CookieValue(name = MyPerfumeController.ANONYMOUS_COOKIE, required = false) String anonymousCookie,
            @AuthenticationPrincipal OAuth2User principal, HttpServletRequest http) {
        String message = request == null || request.message() == null ? "" : request.message().strip();
        if (message.isEmpty() || message.length() > MAX_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message는 앞뒤 공백을 빼고 1~" + MAX_LENGTH + "자여야 합니다.");
        }
        if (!service.allowVisit(visitorKey(principal, anonymousCookie, http))) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new LimitResponse(LIMIT_TEXT));
        }
        return ResponseEntity.ok(service.consult(message));
    }

    /** 회원이면 회원 번호, 아니면 익명 번호 쿠키(hn_vid), 그것도 없으면 IP. 하루 횟수를 셀 때만 쓰고 저장하지 않는다. */
    private static String visitorKey(OAuth2User principal, String anonymousCookie, HttpServletRequest http) {
        if (principal != null) {
            return "u:" + principal.getAttribute(LoginUserService.USER_ID);
        }
        try {
            if (anonymousCookie != null) {
                return "v:" + UUID.fromString(anonymousCookie);
            }
        } catch (IllegalArgumentException e) {
            // 이상한 쿠키는 없는 것으로 본다
        }
        return "ip:" + http.getRemoteAddr();
    }
}
