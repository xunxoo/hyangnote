package com.hyangnote.backend.taste;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.hyangnote.backend.taste.TasteService.QuestionResponse;
import com.hyangnote.backend.taste.TasteService.ResultResponse;
import com.hyangnote.backend.taste.TasteService.TypeResponse;
import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.PreferredGender;

/**
 * GET  /api/taste-test/questions   질문과 답 목록
 * GET  /api/taste-test/types/{id}  유형 소개 (공유 페이지용). 없는 유형이면 404
 * POST /api/taste-test/result      {"answers": ["q1a2", ...], "preferredGender": "FEMALE"} → 유형과 추천 향수. 로그인했으면 저장. 답이 잘못됐으면 400
 *                                  preferredGender: 찾는 향수 (FEMALE, MALE, ANY). 추천 향수에만 쓴다. 없으면 회원이 저장한 값
 * GET  /api/me/taste-result        내 최근 결과 (로그인 필요). 없으면 404
 * 테스트는 로그인 없이 할 수 있다 (SecurityConfig). POST에는 다른 요청처럼 CSRF 토큰이 필요하다.
 */
@RestController
public class TasteTestController {

    public record ResultRequest(List<String> answers, PreferredGender preferredGender) {
    }

    private final TasteService tasteService;

    public TasteTestController(TasteService tasteService) {
        this.tasteService = tasteService;
    }

    @GetMapping("/api/taste-test/questions")
    public List<QuestionResponse> questions() {
        return tasteService.questions();
    }

    @GetMapping("/api/taste-test/types/{id}")
    public TypeResponse type(@PathVariable String id) {
        return tasteService.type(id);
    }

    /** principal: 로그인 안 했으면 null. */
    @PostMapping("/api/taste-test/result")
    public ResultResponse result(@RequestBody ResultRequest request, @AuthenticationPrincipal OAuth2User principal) {
        return tasteService.result(request.answers(), request.preferredGender(),
                principal == null ? null : principal.getAttribute(LoginUserService.USER_ID));
    }

    @GetMapping("/api/me/taste-result")
    public ResultResponse mine(@AuthenticationPrincipal OAuth2User principal) {
        return tasteService.latest(principal.getAttribute(LoginUserService.USER_ID));
    }
}
