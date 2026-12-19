package com.hyangnote.backend.health;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hyangnote.backend.SecurityConfig;
import com.hyangnote.backend.user.LoginUserService;

/**
 * 실제 DB 없이 HealthController만 떼어서 테스트한다.
 * JdbcTemplate을 가짜(mock)로 바꿔서 "DB가 살아 있을 때"와 "죽었을 때"를 흉내 낸다.
 */
@WebMvcTest(HealthController.class)
// 실제 보안 설정을 켜서, 로그인 없이도 이 API가 되는지 함께 확인한다
@Import(SecurityConfig.class)
@MockitoBean(types = LoginUserService.class)
class HealthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JdbcTemplate jdbcTemplate;

    @Test
    void DB가_정상이면_200과_UP을_돌려준다() throws Exception {
        given(jdbcTemplate.queryForObject(anyString(), eq(Integer.class))).willReturn(1);

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"));
    }

    @Test
    void DB에_연결할_수_없으면_503과_DOWN을_돌려준다() throws Exception {
        given(jdbcTemplate.queryForObject(anyString(), eq(Integer.class)))
                .willThrow(new DataAccessResourceFailureException("connection refused"));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.database").value("DOWN"));
    }
}
