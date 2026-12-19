package com.hyangnote.backend.user;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hyangnote.backend.user.UserService.MeResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 로그인한 사람 자신의 정보. 로그인 안 했으면 SecurityConfig가 401을 돌려준다. 로그아웃은 POST /api/logout (SecurityConfig). */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final UserService userService;

    public MeController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public MeResponse me(@AuthenticationPrincipal OAuth2User principal) {
        return userService.me(principal.getAttribute(LoginUserService.USER_ID));
    }

    /** 회원 탈퇴. 회원 정보를 지우고 세션도 끝낸다. */
    @DeleteMapping
    public ResponseEntity<Void> withdraw(OAuth2AuthenticationToken authentication, HttpServletRequest request,
            HttpServletResponse response) {
        userService.withdraw(authentication.getPrincipal().getAttribute(LoginUserService.USER_ID),
                authentication.getAuthorizedClientRegistrationId(), authentication.getName());
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }
}
