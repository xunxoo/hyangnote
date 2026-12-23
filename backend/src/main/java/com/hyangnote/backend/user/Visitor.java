package com.hyangnote.backend.user;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.oauth2.core.user.OAuth2User;

/** 로그인 없이 쓰는 기능(향 상담, 향수 추가 요청)의 하루 횟수를 셀 때 사람을 구분하는 값. */
public final class Visitor {

    private Visitor() {
    }

    /** 회원이면 회원 번호, 아니면 익명 번호 쿠키(hn_vid), 그것도 없으면 IP. 하루 횟수를 셀 때만 쓰고 저장하지 않는다. */
    public static String key(OAuth2User principal, String anonymousCookie, HttpServletRequest http) {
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
