package com.hyangnote.backend.taste;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.taste.TasteService.AnswerResponse;
import com.hyangnote.backend.taste.TasteService.QuestionResponse;
import com.hyangnote.backend.taste.TasteService.ResultResponse;
import com.hyangnote.backend.taste.TasteService.TypeResponse;
import com.hyangnote.backend.user.LoginUserService;

/** 실제 보안 설정으로 취향 테스트 API의 로그인 전후 동작과 CSRF를 확인한다. */
@WebMvcTest(TasteTestController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class TasteTestControllerTest {

    static final String BODY = "{\"answers\": [\"q1a1\", \"q2a1\"]}";
    static final TypeResponse TYPE = new TypeResponse("woody", "원목 서재의 오후형", "설명", List.of());

    @Autowired MockMvc mockMvc;
    @MockitoBean TasteService tasteService;

    @Test
    void 질문과_유형은_로그인_없이_볼_수_있다() throws Exception {
        given(tasteService.questions()).willReturn(
                List.of(new QuestionResponse("q1", "질문", List.of(new AnswerResponse("q1a1", "답")))));
        given(tasteService.type("woody")).willReturn(TYPE);

        mockMvc.perform(get("/api/taste-test/questions")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].answers[0].id").value("q1a1"))
                .andExpect(jsonPath("$[0].answers[0].scores").doesNotExist());
        mockMvc.perform(get("/api/taste-test/types/woody")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("원목 서재의 오후형"));
    }

    @Test
    void 로그인_안_해도_결과를_받고_저장은_하지_않는다() throws Exception {
        given(tasteService.result(any(), isNull(), isNull())).willReturn(new ResultResponse(TYPE, List.of(), List.of(), false, null));

        mockMvc.perform(post("/api/taste-test/result").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type.id").value("woody"))
                .andExpect(jsonPath("$.saved").value(false));
        verify(tasteService).result(List.of("q1a1", "q2a1"), null, null);
    }

    @Test
    void 로그인했으면_회원_id로_저장한다() throws Exception {
        given(tasteService.result(any(), any(), any())).willReturn(
                new ResultResponse(TYPE, List.of(), List.of(), true, Instant.parse("2026-12-19T00:00:00Z")));

        mockMvc.perform(post("/api/taste-test/result").with(oauth2Login().attributes(a -> a.put(LoginUserService.USER_ID, 7L)))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true));
        verify(tasteService).result(List.of("q1a1", "q2a1"), null, 7L);
    }

    @Test
    void CSRF_토큰_없는_결과_요청은_거부한다() throws Exception {
        mockMvc.perform(post("/api/taste-test/result").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(tasteService, never()).result(any(), any(), any());
    }

    @Test
    void 내_결과는_로그인해야_볼_수_있다() throws Exception {
        given(tasteService.latest(7L)).willReturn(new ResultResponse(TYPE, List.of(), List.of(), true, Instant.now()));

        mockMvc.perform(get("/api/me/taste-result")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/taste-result").with(oauth2Login().attributes(a -> a.put(LoginUserService.USER_ID, 7L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type.id").value("woody"));
    }
}
