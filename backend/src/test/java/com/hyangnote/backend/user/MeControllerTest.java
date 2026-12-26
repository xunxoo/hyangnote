package com.hyangnote.backend.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.user.UserService.MeResponse;

/** 실제 보안 설정으로 로그인 전후, 탈퇴, 로그아웃, CSRF 거부를 확인한다. 카카오·구글 로그인은 oauth2Login()으로 흉내 낸다. */
@WebMvcTest(MeController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class MeControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean UserService userService;
    @MockitoBean FindByIndexNameSessionRepository<Session> sessions;

    /** LoginUserService가 만드는 것과 같은 모양의 로그인: 우리 회원 id가 userId 속성에 들어 있다. */
    private static RequestPostProcessor loggedIn(long userId) {
        return oauth2Login().attributes(a -> a.put(LoginUserService.USER_ID, userId));
    }

    @Test
    void 로그인_안_했으면_내_정보는_401() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인했으면_내_정보를_돌려준다() throws Exception {
        given(userService.me(7L)).willReturn(new MeResponse("kakao", "향기", "USER", Instant.parse("2026-12-01T00:00:00Z"), null));

        mockMvc.perform(get("/api/me").with(loggedIn(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("kakao"))
                .andExpect(jsonPath("$.nickname").value("향기"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void 향수_조회는_로그인_없이_된다_401이_아님() throws Exception {
        // 컨트롤러가 없어서 404지만, 보안에서 막히지 않았다는 뜻
        mockMvc.perform(get("/api/perfumes/1")).andExpect(status().isNotFound());
    }

    @Test
    void CSRF_토큰_없는_탈퇴는_거부한다() throws Exception {
        mockMvc.perform(delete("/api/me").with(loggedIn(7L))).andExpect(status().isForbidden());
        verify(userService, never()).withdraw(anyLong(), anyString(), anyString());
    }

    @Test
    void 탈퇴하면_회원을_지우고_세션을_끝낸다() throws Exception {
        mockMvc.perform(delete("/api/me").with(loggedIn(7L)).with(csrf()))
                .andExpect(status().isNoContent());
        verify(userService).withdraw(eq(7L), any(), any());
    }

    @Test
    void 로그인_안_했으면_탈퇴도_401() throws Exception {
        mockMvc.perform(delete("/api/me").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void CSRF_토큰_없는_로그아웃은_거부하고_있으면_204() throws Exception {
        mockMvc.perform(post("/api/logout").with(loggedIn(7L))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/logout").with(loggedIn(7L)).with(csrf())).andExpect(status().isNoContent());
    }
}
