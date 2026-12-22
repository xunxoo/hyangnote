package com.hyangnote.backend.consult;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultService.ConsultResponse;
import com.hyangnote.backend.user.LoginUserService;

/** 실제 보안 설정으로 로그인 없이 쓰기, CSRF, 글자 수, 방문자 한도를 확인한다. */
@WebMvcTest(ConsultController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class ConsultControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ConsultService service;

    private static String body(String message) {
        return "{\"message\": \"" + message + "\"}";
    }

    @Test
    void 로그인_없이_쓸_수_있다() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        given(service.consult("봄 향수")).willReturn(new ConsultResponse("VAGUE", ConsultRules.TEXT_VAGUE, Conditions.EMPTY,
                List.of(), List.of()));
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("  봄 향수 ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("VAGUE"))
                .andExpect(jsonPath("$.text").value(ConsultRules.TEXT_VAGUE));
    }

    @Test
    void CSRF_토큰이_없으면_403() throws Exception {
        mockMvc.perform(post("/api/consult").contentType(MediaType.APPLICATION_JSON).content(body("봄 향수")))
                .andExpect(status().isForbidden());
    }

    @Test
    void 비었거나_200자를_넘으면_400() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        for (String bad : List.of(body("   "), body("가".repeat(201)), "{}")) {
            mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isBadRequest());
        }
        verify(service, never()).consult(anyString());
        given(service.consult(anyString())).willReturn(new ConsultResponse("VAGUE", "", Conditions.EMPTY, List.of(), List.of()));
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("가".repeat(200))))
                .andExpect(status().isOk());
    }

    @Test
    void 방문자_한도를_넘으면_429와_안내() throws Exception {
        given(service.allowVisit(anyString())).willReturn(false);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("봄 향수")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.text").value(ConsultController.LIMIT_TEXT));
        verify(service, never()).consult(anyString());
    }
}
