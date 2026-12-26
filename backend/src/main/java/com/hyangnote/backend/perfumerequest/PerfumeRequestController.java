package com.hyangnote.backend.perfumerequest;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeNames;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.user.Visitor;

/**
 * POST /api/perfume-requests  {"brand": "...", "name": "..."} 향수 추가 요청. 로그인 없이 쓸 수 있고, CSRF 토큰은 필요하다.
 * 이미 있는 향수면 저장하지 않고 existing에 담아 준다. 비었거나 길면(브랜드 50자, 이름 100자) 400, 하루 한도를 넘으면 429.
 */
@RestController
public class PerfumeRequestController {

    static final int MAX_BRAND = 50;
    static final int MAX_NAME = 100;

    public record PerfumeRequestBody(String brand, String name) {
    }

    /** existing: 이미 있는 향수. 비어 있으면 요청을 받은 것. */
    public record PerfumeRequestResponse(List<PerfumeSummary> existing) {
    }

    private final PerfumeRequestService service;

    public PerfumeRequestController(PerfumeRequestService service) {
        this.service = service;
    }

    @PostMapping("/api/perfume-requests")
    public PerfumeRequestResponse request(@RequestBody PerfumeRequestBody body,
            @CookieValue(name = Visitor.COOKIE, required = false) String anonymousCookie,
            @AuthenticationPrincipal OAuth2User principal, HttpServletRequest servletRequest,
            HttpServletResponse response) {
        String brand = PerfumeNames.clean(body.brand());
        String name = PerfumeNames.clean(body.name());
        if (brand.isEmpty() || brand.length() > MAX_BRAND || name.isEmpty() || name.length() > MAX_NAME) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "brand는 1~" + MAX_BRAND + "자, name은 1~" + MAX_NAME + "자여야 합니다.");
        }
        return new PerfumeRequestResponse(service.submit(brand, name, Visitor.of(principal, anonymousCookie, servletRequest, response).key()));
    }
}
