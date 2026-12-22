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
import com.hyangnote.backend.perfume.PerfumeService.Notes;
import com.hyangnote.backend.perfume.PerfumeService.PageResponse;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.user.LoginUserService;

/** DB 없이 컨트롤러만: 주소와 JSON 모양이 맞는지 확인한다. 데이터는 테스트용 가짜 값. */
@WebMvcTest(PerfumeController.class)
// 실제 보안 설정을 켜서, 로그인 없이도 이 API가 되는지 함께 확인한다
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class PerfumeControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PerfumeService perfumeService;

    @Test
    void 목록을_페이지로_돌려준다_기본값은_0페이지_20개() throws Exception {
        given(perfumeService.search(null, null, null, null, false, 0, 20)).willReturn(new PageResponse<>(List.of(
                new PerfumeSummary(1L, "테스트브랜드", "향수A", "EDP", 2020, "우디", "Wood & Root", "테스트 브랜드", "향수 에이", 7L,
                        List.of("만다린", "네롤리", "머스크"), "꽃향기가 나고 부드러워요.")),
                0, 20, 1, 1));

        mockMvc.perform(get("/api/perfumes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].brand").value("테스트브랜드"))
                .andExpect(jsonPath("$.content[0].name").value("향수A"))
                .andExpect(jsonPath("$.content[0].feel").value("꽃향기가 나고 부드러워요."))
                .andExpect(jsonPath("$.content[0].family").value("우디"))
                .andExpect(jsonPath("$.content[0].familyCode").value("Wood & Root"))
                .andExpect(jsonPath("$.content[0].brandKo").value("테스트 브랜드"))
                .andExpect(jsonPath("$.content[0].nameKo").value("향수 에이"))
                .andExpect(jsonPath("$.content[0].brandId").value(7))
                .andExpect(jsonPath("$.content[0].notes[0]").value("만다린"))
                .andExpect(jsonPath("$.content[0].notes[1]").value("네롤리"))
                .andExpect(jsonPath("$.content[0].notes[2]").value("머스크"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void 검색어_계열_계절_브랜드_정렬_페이지를_서비스에_넘긴다() throws Exception {
        given(perfumeService.search("santal", "Wood & Root", "autumn", 3L, true, 2, 5))
                .willReturn(new PageResponse<>(List.of(), 2, 5, 0, 0));

        mockMvc.perform(get("/api/perfumes").param("q", "santal").param("family", "Wood & Root")
                        .param("season", "autumn").param("brand", "3").param("sort", "popular").param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(5));
    }

    @Test
    void 잘못된_page_size_sort는_400() throws Exception {
        mockMvc.perform(get("/api/perfumes").param("page", "-1")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes").param("size", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes").param("size", "101")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes").param("sort", "name")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/perfumes").param("brand", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void 상세를_노트와_함께_돌려준다() throws Exception {
        given(perfumeService.findById(1L)).willReturn(new PerfumeDetail(1L, "테스트브랜드", "향수A", "EDP", 2020,
                "https://example.com/a", new Notes(List.of("노트1"), List.of("노트2"), List.of("노트3"), List.of("노트4")),
                "우디", "머스크", List.of("woody", "warm"), List.of("autumn"), List.of("evening"), "가짜 설명",
                "Wood & Root", "테스트 브랜드", "향수 에이", 7L));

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
                .andExpect(jsonPath("$.description").value("가짜 설명"))
                .andExpect(jsonPath("$.nameKo").value("향수 에이"));
    }

    @Test
    void 없는_향수는_404() throws Exception {
        given(perfumeService.findById(999L)).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/perfumes/999"))
                .andExpect(status().isNotFound());
    }
}
