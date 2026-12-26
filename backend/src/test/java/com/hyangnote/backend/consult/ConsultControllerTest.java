package com.hyangnote.backend.consult;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.mockito.Mockito.times;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import jakarta.servlet.http.Cookie;

import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultService.ConsultResponse;
import com.hyangnote.backend.user.LoginUserService;
import com.hyangnote.backend.user.Visitor;

/** 실제 보안 설정으로 로그인 없이 쓰기, CSRF, 글자 수, 조건 검사, 방문자 한도를 확인한다. */
@WebMvcTest(ConsultController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class ConsultControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ConsultService service;

    static final ConsultResponse VAGUE = new ConsultResponse("VAGUE", ConsultRules.TEXT_VAGUE, Conditions.EMPTY, List.of(),
            List.of(), Target.NONE);

    private static String body(String message) {
        return "{\"message\": \"" + message + "\"}";
    }

    private void verifyNoConsult() {
        verify(service, never()).consult(any(), any(), any());
        verify(service, never()).repick(any(), any(), any());
    }

    @Test
    void 로그인_없이_쓸_수_있다() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        given(service.consult("봄 향수", null, null)).willReturn(VAGUE);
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
        verifyNoConsult();
        given(service.consult(anyString(), any(), any())).willReturn(VAGUE);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("가".repeat(200))))
                .andExpect(status().isOk());
    }

    @Test
    void 방문자_한도를_넘으면_429와_안내() throws Exception {
        given(service.allowVisit(anyString())).willReturn(false);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("봄 향수")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.text").value(ConsultController.LIMIT_TEXT));
        verifyNoConsult();
    }

    @Test
    void 쿠키를_지워도_IP_한도를_넘으면_429() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        given(service.overIpLimit("127.0.0.1")).willReturn(true);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body("봄 향수")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.text").value(ConsultController.LIMIT_TEXT));
        verifyNoConsult();
    }

    @Test
    void 쿠키가_없는_두_사람은_따로_세고_받은_쿠키로_보내면_이어서_센다() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        given(service.consult(any(), any(), any())).willReturn(VAGUE);
        MockHttpServletRequestBuilder ask = post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body("봄 향수"));
        Cookie one = mockMvc.perform(ask).andExpect(status().isOk()).andReturn().getResponse().getCookie(Visitor.COOKIE);
        Cookie two = mockMvc.perform(ask).andExpect(status().isOk()).andReturn().getResponse().getCookie(Visitor.COOKIE);
        assertThat(one.getValue()).isNotEqualTo(two.getValue());
        mockMvc.perform(ask.cookie(one)).andExpect(status().isOk()).andExpect(cookie().doesNotExist(Visitor.COOKIE));
        verify(service, times(2)).allowVisit("v:" + one.getValue());   // 첫 요청부터 같은 번호
        verify(service).allowVisit("v:" + two.getValue());
    }

    @Test
    void 조건만_보내면_다시_고르기_한도로_센다() throws Exception {
        given(service.allowRepick(anyString())).willReturn(true);
        Conditions c = new Conditions(List.of("citrusy", "fresh"), List.of("sweet"), List.of("summer"));
        given(service.repick(eq(c), eq(Target.FEMALE), eq(Set.of(3L, 5L)))).willReturn(VAGUE);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"conditions": {"want": ["citrusy", "fresh"], "avoid": ["sweet"], "seasons": ["summer"]},
                 "target": "FEMALE", "excludeIds": [3, 5]}""")).andExpect(status().isOk());
        verify(service, never()).allowVisit(anyString());

        given(service.allowRepick(anyString())).willReturn(false);
        mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"conditions": {"want": ["citrusy"], "avoid": [], "seasons": []}}""")).andExpect(status().isTooManyRequests());
    }

    @Test
    void 잘못된_조건이나_너무_많은_excludeIds는_400() throws Exception {
        given(service.allowVisit(anyString())).willReturn(true);
        given(service.allowRepick(anyString())).willReturn(true);
        String ids31 = java.util.stream.IntStream.range(0, 31).mapToObj(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        for (String bad : List.of(
                "{\"conditions\": {\"want\": [\"unicorn\"], \"avoid\": [], \"seasons\": []}}",
                "{\"conditions\": {\"want\": [\"woody\"], \"avoid\": [], \"seasons\": [\"monsoon\"]}}",
                "{\"conditions\": {\"want\": [\"woody\", \"warm\", \"fresh\", \"clean\", \"sweet\"], \"avoid\": [], \"seasons\": []}}",
                "{\"conditions\": {\"want\": [\"woody\", \"sweet\"], \"avoid\": [\"sweet\"], \"seasons\": []}}",
                "{\"conditions\": {\"want\": [\"woody\"]}}",
                "{\"conditions\": {\"want\": [\"woody\"], \"avoid\": [], \"seasons\": []}, \"target\": \"KID\"}",
                "{\"conditions\": {\"want\": [\"woody\"], \"avoid\": [], \"seasons\": []}, \"excludeIds\": [" + ids31 + "]}",
                "{\"message\": \"봄 향수\", \"conditions\": {\"want\": [\"woody\"], \"avoid\": [], \"seasons\": []}}")) {
            mockMvc.perform(post("/api/consult").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isBadRequest());
        }
        verifyNoConsult();
    }
}
