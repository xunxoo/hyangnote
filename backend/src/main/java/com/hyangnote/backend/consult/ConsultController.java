package com.hyangnote.backend.consult;

import java.util.HashSet;
import java.util.List;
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

import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.myperfume.MyPerfumeController;
import com.hyangnote.backend.user.LoginUserService;

/**
 * POST /api/consult  향 상담. 로그인 없이 쓸 수 있고, CSRF 토큰은 필요하다.
 * 요청은 둘 중 하나: {"message": "엄마 줄 봄 향수, 너무 달지 않게"} 또는
 * {"conditions": {"want": [], "avoid": [], "seasons": []}, "target": "NONE", "excludeIds": [1, 2]}.
 * - message: 문장을 해석해 처음부터 고른다. conditions: Gemini 없이 그 조건으로 다시 고른다. 둘 다 있거나 둘 다 없으면 400
 * - message는 앞뒤 공백을 빼고 1~200자, conditions는 목록 안의 값·want 4개까지·want와 avoid 겹침 없음, excludeIds는 30개까지. 아니면 400
 * - 방문자 한 명당 하루 한도(문장 있는 요청, 조건만 다시 고르기 따로)를 넘으면 429와 안내 문장
 */
@RestController
public class ConsultController {

    static final int MAX_LENGTH = 200;
    static final int MAX_EXCLUDE = 30;
    static final String LIMIT_TEXT = "오늘은 여기까지 도와드릴 수 있어요. 내일 다시 찾아 주세요.";

    public record ConsultRequest(String message, Conditions conditions, String target, List<Long> excludeIds) {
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
        if (request == null || (request.message() == null) == (request.conditions() == null)) {
            throw badRequest("message와 conditions 중 하나만 보내야 합니다.");
        }
        String message = request.message() == null ? null : request.message().strip();
        if (message != null && (message.isEmpty() || message.length() > MAX_LENGTH)) {
            throw badRequest("message는 앞뒤 공백을 빼고 1~" + MAX_LENGTH + "자여야 합니다.");
        }
        if (request.conditions() != null) {
            String why = ConsultRules.invalid(request.conditions());
            if (why != null) {
                throw badRequest(why);
            }
        }
        Target target;
        try {
            target = request.target() == null ? Target.NONE : Target.valueOf(request.target());
        } catch (IllegalArgumentException e) {
            throw badRequest("target은 NONE, FEMALE, MALE 중 하나여야 합니다.");
        }
        List<Long> exclude = request.excludeIds() == null ? List.of() : request.excludeIds();
        if (exclude.size() > MAX_EXCLUDE || exclude.stream().anyMatch(id -> id == null)) {   // List.of().contains(null)은 예외라서
            throw badRequest("excludeIds는 " + MAX_EXCLUDE + "개까지입니다.");
        }
        String visitor = visitorKey(principal, anonymousCookie, http);
        if (message == null ? !service.allowRepick(visitor) : !service.allowVisit(visitor)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new LimitResponse(LIMIT_TEXT));
        }
        return ResponseEntity.ok(message != null ? service.consult(message) : service.repick(request.conditions(), target, new HashSet<>(exclude)));
    }

    private static ResponseStatusException badRequest(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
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
