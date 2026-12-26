package com.hyangnote.backend.user;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.user.UserService.MeResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 로그인한 사람 자신의 정보. 로그인 안 했으면 SecurityConfig가 401을 돌려준다. 로그아웃은 POST /api/logout (SecurityConfig). */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final UserService userService;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    public MeController(UserService userService, FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.userService = userService;
        this.sessions = sessions;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal OAuth2User principal) {
        return userService.me(principal.getAttribute(LoginUserService.USER_ID));
    }

    public record PreferredGenderRequest(PreferredGender gender, Boolean ifEmpty) {
    }

    /** 찾는 향수 정하기: {"gender": "FEMALE" | "MALE" | "ANY"}. ifEmpty가 true면 이미 고른 값은 그대로 둔다. */
    @PutMapping("/preferred-gender")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void choosePreferredGender(@RequestBody PreferredGenderRequest request, @AuthenticationPrincipal OAuth2User principal) {
        if (request.gender() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "gender는 FEMALE, MALE, ANY 중 하나여야 합니다.");
        }
        userService.choosePreferredGender(principal.getAttribute(LoginUserService.USER_ID), request.gender(), Boolean.TRUE.equals(request.ifEmpty()));
    }

    /** 회원 탈퇴. 회원 정보를 지우고 세션도 끝낸다. DB에 남은 다른 기기의 세션도 함께 지운다. */
    @DeleteMapping
    public ResponseEntity<Void> withdraw(OAuth2AuthenticationToken authentication, HttpServletRequest request,
            HttpServletResponse response) {
        userService.withdraw(authentication.getPrincipal().getAttribute(LoginUserService.USER_ID),
                authentication.getAuthorizedClientRegistrationId(), authentication.getName());
        sessions.findByPrincipalName(authentication.getName()).keySet().forEach(sessions::deleteById);
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }
}
