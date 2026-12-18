package com.hyangnote.backend.perfume;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeService.Notes;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/** DB 없이 컨트롤러만: 주소와 JSON 모양이 맞는지 확인한다. 데이터는 테스트용 가짜 값. */
@WebMvcTest(PerfumeController.class)
class PerfumeControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PerfumeService perfumeService;

    @Test
    void 목록을_돌려준다() throws Exception {
        given(perfumeService.findAll()).willReturn(List.of(
                new PerfumeSummary(1L, "테스트브랜드", "향수A", "EDP", 2020)));

        mockMvc.perform(get("/api/perfumes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].brand").value("테스트브랜드"))
                .andExpect(jsonPath("$[0].name").value("향수A"));
    }

    @Test
    void 상세를_노트와_함께_돌려준다() throws Exception {
        given(perfumeService.findById(1L)).willReturn(new PerfumeDetail(1L, "테스트브랜드", "향수A", "EDP", 2020,
                "https://example.com/a", new Notes(List.of("노트1"), List.of("노트2"), List.of("노트3"), List.of("노트4")),
                "우디", "머스크", List.of("woody", "warm"), List.of("autumn"), List.of("evening"), "가짜 설명"));

        mockMvc.perform(get("/api/perfumes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes.top[0]").value("노트1"))
                .andExpect(jsonPath("$.notes.middle[0]").value("노트2"))
                .andExpect(jsonPath("$.notes.base[0]").value("노트3"))
                .andExpect(jsonPath("$.notes.unstaged[0]").value("노트4"))
                .andExpect(jsonPath("$.family").value("우디"))
                .andExpect(jsonPath("$.secondaryFamily").value("머스크"))
                .andExpect(jsonPath("$.character[1]").value("warm"))
                .andExpect(jsonPath("$.seasons[0]").value("autumn"))
                .andExpect(jsonPath("$.timesOfDay[0]").value("evening"))
                .andExpect(jsonPath("$.description").value("가짜 설명"));
    }

    @Test
    void 없는_향수는_404() throws Exception {
        given(perfumeService.findById(999L)).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/perfumes/999"))
                .andExpect(status().isNotFound());
    }
}
