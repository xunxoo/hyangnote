package com.hyangnote.backend.myperfume;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.myperfume.MyPerfumeService.Recommendations;
import com.hyangnote.backend.myperfume.PerfumeReaction.Reaction;
import com.hyangnote.backend.myperfume.PerfumeView.Source;
import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.Visitor;

/** 실제 보안 설정으로 로그인 안 한 요청 거부, CSRF, 본 향수 기록의 익명 쿠키를 확인한다. */
@WebMvcTest(MyPerfumeController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class MyPerfumeControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean MyPerfumeService service;

    private static RequestPostProcessor loggedIn() {
        return oauth2Login().attributes(a -> a.put(LoginUserService.USER_ID, 7L));
    }

    @BeforeEach
    void setUp() {
        given(service.maxLimit()).willReturn(20);
    }

    @Test
    void 로그인_안_했으면_내_향수_API는_모두_401() throws Exception {
        String like = "{\"reaction\": \"LIKE\"}";
        mockMvc.perform(get("/api/me/perfumes")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/recommendations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/recent-views")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/reactions/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(like))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/reactions/1").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/me/owned/1").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/me/owned/1").with(csrf())).andExpect(status().isUnauthorized());
        verify(service, never()).react(any(), any(), any());
        verify(service, never()).own(any(), any());
    }

    @Test
    void 로그인했으면_반응을_바꾼다() throws Exception {
        mockMvc.perform(put("/api/me/reactions/3").with(loggedIn()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reaction\": \"DISLIKE\"}")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/me/reactions/3").with(loggedIn()).with(csrf())).andExpect(status().isNoContent());
        verify(service).react(7L, 3L, Reaction.DISLIKE);
        verify(service).unreact(7L, 3L);
        mockMvc.perform(put("/api/me/owned/3").with(loggedIn()).with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/me/owned/3").with(loggedIn()).with(csrf())).andExpect(status().isNoContent());
        verify(service).own(7L, 3L);
        verify(service).unown(7L, 3L);
    }

    @Test
    void CSRF_토큰이_없거나_값이_잘못되면_거부한다() throws Exception {
        mockMvc.perform(put("/api/me/reactions/3").with(loggedIn()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reaction\": \"LIKE\"}")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/me/reactions/3").with(loggedIn()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reaction\": \"LOVE\"}")).andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/me/reactions/3").with(loggedIn()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/me/recommendations?limit=21").with(loggedIn())).andExpect(status().isBadRequest());
        verify(service, never()).react(any(), any(), any());
    }

    @Test
    void 추천을_돌려준다() throws Exception {
        given(service.recommend(7L, 10)).willReturn(new Recommendations("NONE", List.of()));
        mockMvc.perform(get("/api/me/recommendations").with(loggedIn()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.basis").value("NONE"));
    }

    @Test
    void 로그인_안_하고_본_향수는_익명_번호_쿠키로_남기고_쿠키가_있으면_그대로_쓴다() throws Exception {
        String body = "{\"source\": \"SEARCH\", \"position\": 3}";
        mockMvc.perform(post("/api/perfumes/5/views").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNoContent())
                .andExpect(cookie().exists(Visitor.COOKIE))
                .andExpect(cookie().httpOnly(Visitor.COOKIE, true));
        verify(service).recordView(isNull(), any(UUID.class), eq(5L), eq(Source.SEARCH), eq(3));

        UUID known = UUID.randomUUID();
        mockMvc.perform(post("/api/perfumes/6/views").with(csrf())
                .cookie(new Cookie(Visitor.COOKIE, known.toString()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"position\": 0}"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist(Visitor.COOKIE));
        verify(service).recordView(null, known, 6L, null, null);   // 이상한 위치는 버린다
    }

    @Test
    void 로그인했으면_회원으로_남기고_익명_쿠키를_주지_않는다() throws Exception {
        mockMvc.perform(post("/api/perfumes/5/views").with(loggedIn()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"source\": \"HOME\"}"))
                .andExpect(status().isNoContent())
                .andExpect(cookie().doesNotExist(Visitor.COOKIE));
        verify(service).recordView(7L, null, 5L, Source.HOME, null);
        verify(service, never()).recordView(isNull(), any(), anyLong(), any(), anyInt());
    }
}
