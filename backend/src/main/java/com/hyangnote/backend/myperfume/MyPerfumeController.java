package com.hyangnote.backend.myperfume;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.myperfume.MyPerfumeService.MyPerfumes;
import com.hyangnote.backend.myperfume.MyPerfumeService.Recommendations;
import com.hyangnote.backend.myperfume.PerfumeReaction.Reaction;
import com.hyangnote.backend.myperfume.PerfumeView.Source;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.user.LoginUserService;

/**
 * 로그인 필요 (SecurityConfig):
 * GET    /api/me/perfumes                    좋아요한(하트) 향수와 관심 없다고(×) 한 향수 목록
 * PUT    /api/me/reactions/{perfumeId}       {"reaction": "LIKE" | "DISLIKE"} 반응 정하기 (있으면 바꿈). 204
 * DELETE /api/me/reactions/{perfumeId}       반응 취소. 204
 * GET    /api/me/recommendations?limit=10    나를 위한 추천
 * GET    /api/me/recent-views?limit=10       최근 본 향수
 * 로그인 없이도:
 * POST   /api/perfumes/{id}/views            {"source": "SEARCH" | ..., "position": 3} 본 향수 기록. 204.
 *        로그인 안 했으면 익명 번호 쿠키(hn_vid)를 쓰고, 없으면 새로 준다.
 * 없는 향수면 404, 상태를 바꾸는 요청은 CSRF 토큰 필요.
 */
@RestController
public class MyPerfumeController {

    public static final String ANONYMOUS_COOKIE = "hn_vid";
    static final Duration ANONYMOUS_COOKIE_AGE = Duration.ofDays(365);
    static final int MAX_POSITION = 10_000;

    public record ReactionRequest(Reaction reaction) {
    }

    public record ViewRequest(Source source, Integer position) {
    }

    private final MyPerfumeService service;

    public MyPerfumeController(MyPerfumeService service) {
        this.service = service;
    }

    @GetMapping("/api/me/perfumes")
    public MyPerfumes myPerfumes(@AuthenticationPrincipal OAuth2User principal) {
        return service.myPerfumes(userId(principal));
    }

    @PutMapping("/api/me/reactions/{perfumeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void react(@PathVariable Long perfumeId, @RequestBody ReactionRequest request,
            @AuthenticationPrincipal OAuth2User principal) {
        if (request.reaction() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "reaction은 LIKE 또는 DISLIKE여야 합니다.");
        }
        service.react(userId(principal), perfumeId, request.reaction());
    }

    @DeleteMapping("/api/me/reactions/{perfumeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unreact(@PathVariable Long perfumeId, @AuthenticationPrincipal OAuth2User principal) {
        service.unreact(userId(principal), perfumeId);
    }

    @GetMapping("/api/me/recommendations")
    public Recommendations recommendations(@RequestParam(defaultValue = "10") int limit,
            @AuthenticationPrincipal OAuth2User principal) {
        return service.recommend(userId(principal), checkLimit(limit));
    }

    @GetMapping("/api/me/recent-views")
    public List<PerfumeSummary> recentViews(@RequestParam(defaultValue = "10") int limit,
            @AuthenticationPrincipal OAuth2User principal) {
        return service.recentViews(userId(principal), checkLimit(limit));
    }

    /** principal: 로그인 안 했으면 null. 위치가 이상하면(1~10000 밖) 버린다. */
    @PostMapping("/api/perfumes/{id}/views")
    public ResponseEntity<Void> view(@PathVariable Long id, @RequestBody(required = false) ViewRequest request,
            @CookieValue(name = ANONYMOUS_COOKIE, required = false) String anonymousCookie,
            @AuthenticationPrincipal OAuth2User principal) {
        Source source = request == null ? null : request.source();
        Integer position = request == null || request.position() == null || request.position() < 1
                || request.position() > MAX_POSITION ? null : request.position();
        if (principal != null) {
            service.recordView(userId(principal), null, id, source, position);
            return ResponseEntity.noContent().build();
        }
        UUID anonymousId = parse(anonymousCookie);
        boolean fresh = anonymousId == null;
        if (fresh) {
            anonymousId = UUID.randomUUID();
        }
        service.recordView(null, anonymousId, id, source, position);
        ResponseEntity.HeadersBuilder<?> response = ResponseEntity.noContent();
        if (fresh) {
            // 무작위 번호만 담는다. 자바스크립트로 읽을 필요가 없어서 HttpOnly
            response.header(HttpHeaders.SET_COOKIE, ResponseCookie.from(ANONYMOUS_COOKIE, anonymousId.toString())
                    .httpOnly(true).sameSite("Lax").path("/").maxAge(ANONYMOUS_COOKIE_AGE).build().toString());
        }
        return response.build();
    }

    private int checkLimit(int limit) {
        if (limit < 1 || limit > service.maxLimit()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit은 1~" + service.maxLimit() + " 사이여야 합니다.");
        }
        return limit;
    }

    private static Long userId(OAuth2User principal) {
        return principal.getAttribute(LoginUserService.USER_ID);
    }

    private static UUID parse(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
