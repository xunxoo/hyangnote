package com.hyangnote.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.hyangnote.backend.user.LoginUserService;

/**
 * 로그인·권한 설정.
 * - 향수 조회(GET /api/perfumes/**), 취향 테스트(/api/taste-test/**), 향 상담(POST /api/consult), 향수 추가 요청(POST /api/perfume-requests), 추천 평가(POST /api/feedback)와 상태 확인은 로그인 없이, 나머지는 로그인해야 한다.
 *   로그인 안 했으면 401. 관리자 API(/api/admin/**)는 관리자가 아니면 403.
 * - 로그인 상태는 세션(HttpOnly 쿠키 JSESSIONID)으로 유지하고, 세션은 DB에 있다 (Spring Session JDBC).
 * - 상태를 바꾸는 요청(POST, DELETE 등)은 CSRF 토큰이 있어야 한다. 토큰은 XSRF-TOKEN 쿠키로 주고,
 *   프론트가 X-XSRF-TOKEN 헤더로 돌려보낸다 (csrf.spa()).
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, LoginUserService loginUserService,
            @Value("${app.frontend-url}") String frontendUrl) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // 관리자: 로그인 안 했으면 401, 관리자가 아니면 403. 세션의 권한이 아니라 요청마다 DB의 role을 본다
                .requestMatchers("/api/admin/**").access((authentication, context) -> new AuthorizationDecision(
                        authentication.get().getPrincipal() instanceof OAuth2User user
                                && loginUserService.isAdmin(user.getAttribute(LoginUserService.USER_ID))))
                .requestMatchers(HttpMethod.GET, "/api/perfumes/**", "/api/brands/**", "/api/health",
                        "/api/taste-test/**").permitAll()
                // 취향 테스트는 로그인 없이 할 수 있다 (로그인했으면 결과를 저장). CSRF 검사는 그대로 한다.
                .requestMatchers(HttpMethod.POST, "/api/taste-test/result").permitAll()
                // 본 향수 기록도 로그인 없이 (익명 번호 쿠키로)
                .requestMatchers(HttpMethod.POST, "/api/perfumes/*/views").permitAll()
                // 향 상담도 로그인 없이 (CSRF 검사는 그대로)
                .requestMatchers(HttpMethod.POST, "/api/consult").permitAll()
                // 향수 추가 요청도 로그인 없이 (CSRF 검사는 그대로)
                .requestMatchers(HttpMethod.POST, "/api/perfume-requests").permitAll()
                // 추천이 마음에 드는지도 로그인 없이 (CSRF 검사는 그대로)
                .requestMatchers(HttpMethod.POST, "/api/feedback").permitAll()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated())
            // 로그인 시작: /oauth2/authorization/{kakao|google}, 돌아오는 주소: /login/oauth2/code/{kakao|google}
            .oauth2Login(oauth2 -> oauth2
                .loginPage(frontendUrl + "/login")
                .userInfoEndpoint(userInfo -> userInfo.userService(loginUserService))
                .defaultSuccessUrl(frontendUrl + "/", true)
                .failureUrl(frontendUrl + "/login?error"))
            // API는 로그인 화면으로 보내지 않고 401만 돌려준다
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            // 로그인 후엔 항상 홈으로 가므로 "돌아갈 요청"을 세션에 저장하지 않는다 (안 그러면 401마다 빈 세션이 생긴다)
            .requestCache(cache -> cache.disable())
            .logout(logout -> logout
                .logoutUrl("/api/logout")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .csrf(csrf -> csrf.spa());
        return http.build();
    }
}
