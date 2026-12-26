package com.hyangnote.backend.user;

import java.time.Duration;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * 로그인 없이도 쓰는 기능(본 향수 기록, 향 상담, 향수 추가 요청, 추천이 마음에 드는지)을 쓰는 사람. 회원이면 userId, 아니면 anonymousId만 있다.
 * 익명 번호는 무작위이고 쿠키(hn_vid)로 준다. IP는 여러 사람이 같이 쓰기도 하고 로컬에서는 모두 같아서 쓰지 않는다.
 */
public record Visitor(Long userId, UUID anonymousId) {

    public static final String COOKIE = "hn_vid";
    private static final Duration COOKIE_AGE = Duration.ofDays(365);

    /** principal: 로그인 안 했으면 null. 회원이 아니고 쿠키가 없거나 이상하면 새 번호를 만들어 응답에 쿠키로 준다. */
    public static Visitor of(OAuth2User principal, String cookie, HttpServletRequest request,
            HttpServletResponse response) {
        if (principal != null) {
            return new Visitor(principal.getAttribute(LoginUserService.USER_ID), null);
        }
        UUID known = parse(cookie);
        if (known != null) {
            return new Visitor(null, known);
        }
        UUID fresh = UUID.randomUUID();
        // 무작위 번호만 담는다. 자바스크립트로 읽을 필요가 없어서 HttpOnly
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, fresh.toString())
                .httpOnly(true).secure(request.isSecure()).sameSite("Lax").path("/").maxAge(COOKIE_AGE).build().toString());
        return new Visitor(null, fresh);
    }

    /** 하루 횟수를 셀 때 쓰는 값. DB에는 남기지 않는다. */
    public String key() {
        return userId != null ? "u:" + userId : "v:" + anonymousId;
    }

    private static UUID parse(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
