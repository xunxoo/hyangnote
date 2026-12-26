package com.hyangnote.backend.feedback;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.consult.ConsultRules;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.feedback.Feedback.Feature;
import com.hyangnote.backend.feedback.Feedback.Shown;
import com.hyangnote.backend.feedback.FeedbackService.Overview;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.user.Visitor;

/**
 * POST /api/feedback        추천이 마음에 들었는지. 로그인 없이 쓸 수 있고(HOME은 로그인 필요), CSRF 토큰은 필요하다. 204
 *      {"feature": "TASTE", "good": true, "perfumeIds": [1, 2], "typeId": "woody"}
 *      {"feature": "CONSULT", "good": false, "perfumeIds": [1], "conditions": {"want": [], "avoid": [], "seasons": []}, "target": "NONE"}
 *      {"feature": "HOME", "good": true, "perfumeIds": [1]}  (유형은 서버가 회원의 최근 결과에서 찾는다)
 *      같은 결과에 다시 보내면 처음 답만 남는다. 값이 잘못되면 400, 하루 한도를 넘으면 429
 * GET  /api/admin/feedback  관리자: 기능마다 답한 수와 만족도, 최근 "별로예요" 20개
 */
@RestController
public class FeedbackController {

    static final int MAX_PERFUMES = 10;

    public record FeedbackRequest(Feature feature, Boolean good, List<Long> perfumeIds, String typeId, Conditions conditions,
            Target target) {
    }

    private final FeedbackService service;
    private final TasteService tasteService;

    public FeedbackController(FeedbackService service, TasteService tasteService) {
        this.service = service;
        this.tasteService = tasteService;
    }

    @PostMapping("/api/feedback")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void submit(@RequestBody FeedbackRequest r,
            @CookieValue(name = Visitor.COOKIE, required = false) String anonymousCookie,
            @AuthenticationPrincipal OAuth2User principal, HttpServletRequest servletRequest,
            HttpServletResponse response) {
        require(r.feature() != null && r.good() != null, "feature와 good이 있어야 합니다.");
        List<Long> ids = r.perfumeIds();
        require(ids != null && !ids.isEmpty() && ids.size() <= MAX_PERFUMES
                && ids.stream().allMatch(id -> id != null && tasteService.catalog().indexById().containsKey(id)),
                "perfumeIds는 있는 향수 1~" + MAX_PERFUMES + "개여야 합니다.");
        if (r.feature() == Feature.HOME && principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Visitor visitor = Visitor.of(principal, anonymousCookie, servletRequest, response);
        Shown shown = switch (r.feature()) {
            case TASTE -> {
                require(r.typeId() != null && tasteService.typeName(r.typeId()).isPresent(), "없는 유형입니다.");
                yield new Shown(r.feature(), r.typeId(), null, null, ids);
            }
            case CONSULT -> {
                require(r.conditions() != null, "conditions가 있어야 합니다.");
                String why = ConsultRules.invalid(r.conditions());
                require(why == null, why);
                yield new Shown(r.feature(), null, distinct(r.conditions()), r.target() == null ? Target.NONE : r.target(), ids);
            }
            case HOME -> new Shown(r.feature(), tasteService.latestTypeId(visitor.userId()).orElse(null), null, null, ids);
        };
        service.submit(shown, r.good(), visitor.key());
    }

    @GetMapping("/api/admin/feedback")
    public Overview overview() {
        return service.overview();
    }

    private static Conditions distinct(Conditions c) {
        return new Conditions(c.want().stream().distinct().toList(), c.avoid().stream().distinct().toList(),
                c.seasons().stream().distinct().toList());
    }

    private static void require(boolean ok, String reason) {
        if (!ok) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
        }
    }
}
