package com.hyangnote.backend.perfume;

import static org.mockito.BDDMockito.given;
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
import com.hyangnote.backend.user.LoginUserService;

/** DB 없이 컨트롤러만: 로그인 없이 브랜드 목록·브랜드 하나를 돌려주는지 확인한다. 데이터는 테스트용 가짜 값. */
@WebMvcTest(BrandController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class BrandControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PerfumeService perfumeService;

    @Test
    void 브랜드_목록을_돌려준다() throws Exception {
        given(perfumeService.brands()).willReturn(List.of(new BrandSummary(1L, "Test House", "테스트 하우스", 12L, null)));

        mockMvc.perform(get("/api/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Test House"))
                .andExpect(jsonPath("$[0].nameKo").value("테스트 하우스"))
                .andExpect(jsonPath("$[0].perfumeCount").value(12));
    }

    @Test
    void 브랜드_하나를_돌려주고_없으면_404() throws Exception {
        given(perfumeService.brand(1L)).willReturn(new BrandSummary(1L, "Test House", null, 3L, null));
        given(perfumeService.brand(999L)).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/brands/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Test House"))
                .andExpect(jsonPath("$.perfumeCount").value(3));
        mockMvc.perform(get("/api/brands/999")).andExpect(status().isNotFound());
    }
}
