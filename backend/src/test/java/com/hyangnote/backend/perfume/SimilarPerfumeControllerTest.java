package com.hyangnote.backend.perfume;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.perfume.SimilarPerfumeService.SimilarPerfumeResponse;
import com.hyangnote.backend.user.LoginUserService;

/** DB 없이 컨트롤러만: 주소, limit 처리, JSON 모양을 확인한다. 데이터는 테스트용 가짜 값. */
@WebMvcTest(SimilarPerfumeController.class)
// 실제 보안 설정을 켜서, 로그인 없이도 이 API가 되는지 함께 확인한다
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class SimilarPerfumeControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    SimilarPerfumeService similarPerfumeService;

    static final SimilarPerfumeResponse BETA = new SimilarPerfumeResponse(2L, "다른브랜드", "향수B", "우디", 0.6,
            List.of("로즈", "바닐라"), "로즈·바닐라가 겹치고 같은 우디 계열이에요", "Wood & Root", "다른 브랜드",
            "향수 비", 3L, List.of("로즈", "바닐라", "머스크"));

    @Test
    void 비슷한_향수를_이유와_함께_돌려준다_limit_기본값은_10() throws Exception {
        given(similarPerfumeService.findSimilar(1L, 10)).willReturn(List.of(BETA));

        mockMvc.perform(get("/api/perfumes/1/similar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].brand").value("다른브랜드"))
                .andExpect(jsonPath("$[0].name").value("향수B"))
                .andExpect(jsonPath("$[0].nameKo").value("향수 비"))
                .andExpect(jsonPath("$[0].family").value("우디"))
                .andExpect(jsonPath("$[0].score").value(0.6))
                .andExpect(jsonPath("$[0].overlapNotes[1]").value("바닐라"))
                .andExpect(jsonPath("$[0].reason").value("로즈·바닐라가 겹치고 같은 우디 계열이에요"))
                .andExpect(jsonPath("$[0].familyCode").value("Wood & Root"))
                .andExpect(jsonPath("$[0].notes[2]").value("머스크"));
    }

    @Test
    void limit을_서비스에_그대로_넘긴다() throws Exception {
        given(similarPerfumeService.findSimilar(1L, 3)).willReturn(List.of(BETA));

        mockMvc.perform(get("/api/perfumes/1/similar").param("limit", "3")).andExpect(status().isOk());
        verify(similarPerfumeService).findSimilar(1L, 3);
    }

    @Test
    void limit이_1보다_작거나_20보다_크면_400() throws Exception {
        mockMvc.perform(get("/api/perfumes/1/similar").param("limit", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes/1/similar").param("limit", "21")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes/1/similar").param("limit", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void 없는_향수는_404() throws Exception {
        given(similarPerfumeService.findSimilar(999L, 10))
                .willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/perfumes/999/similar")).andExpect(status().isNotFound());
    }
}
