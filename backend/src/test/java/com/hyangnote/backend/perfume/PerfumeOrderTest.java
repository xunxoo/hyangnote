package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.io.StringReader;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.hyangnote.backend.PostgresTestContainer;
import com.hyangnote.backend.perfume.PerfumeOrder.Row;
import com.hyangnote.backend.perfume.PerfumeService.PageResponse;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/** 향수 순서: 찜 5개 이상 → 먼저 추천 → 한국 날짜마다 바뀌는 섞기. 날짜는 고정한다. */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import({ PerfumeService.class, PerfumeOrder.class })
class PerfumeOrderTest {

    static final LocalDate DAY = LocalDate.of(2026, 1, 1);

    @Autowired PerfumeService service;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean Clock clock;

    @BeforeEach
    void setUp() throws Exception {
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        now("2026-01-01T03:00:00Z");
        StringBuilder csv = new StringBuilder("brand,name\n");
        for (int i = 1; i <= 30; i++) {
            csv.append("House,P").append(i).append('\n');
        }
        new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository, perfumeNoteRepository)
                .load(new StringReader(csv.toString()));
        jdbc.update("update perfume set priority = true where name in ('P11', 'P12')");
    }

    private void now(String utc) {
        given(clock.instant()).willReturn(Instant.parse(utc));
    }

    private PageResponse<PerfumeSummary> page(int page, int size) {
        return service.search(null, null, null, null, null, page, size);
    }

    private List<String> names() {
        return page(0, 100).content().stream().map(PerfumeSummary::name).toList();
    }

    private void react(String perfume, int from, int to, String reaction) {
        for (int i = from; i <= to; i++) {
            jdbc.update("insert into users (provider, provider_id, nickname, role, created_at) values ('KAKAO', ?, 'n', 'USER', now())"
                    + " on conflict do nothing", "u" + i);
            jdbc.update("insert into perfume_reaction (user_id, perfume_id, reaction, created_at) select u.id, p.id, ?, now()"
                    + " from users u, perfume p where u.provider_id = ? and p.name = ?", reaction, "u" + i, perfume);
        }
    }

    @Test
    void 찜이_4개면_그대로이고_5개면_앞으로_오고_먼저_추천이_그다음이다() {
        List<String> before = names();
        assertThat(before.subList(0, 2)).containsExactlyInAnyOrder("P11", "P12");

        react("P20", 1, 4, "LIKE");
        react("P21", 1, 9, "DISLIKE");   // 관심 없음은 세지 않는다
        assertThat(names()).isEqualTo(before);
        assertThat(page(0, 1).popular()).isFalse();

        react("P20", 5, 5, "LIKE");
        react("P22", 1, 6, "LIKE");
        List<String> after = names();
        assertThat(after.subList(0, 2)).containsExactly("P22", "P20");
        assertThat(after.subList(2, 4)).isEqualTo(before.subList(0, 2));
        assertThat(page(0, 2).popular()).isTrue();    // 나온 향수가 모두 찜 5개 이상
        assertThat(page(0, 3).popular()).isFalse();
        assertThat(service.search("없는 향수", null, null, null, null, 0, 10).popular()).isFalse();
    }

    @Test
    void 찜을_취소하거나_탈퇴하면_그_찜은_빠진다() {
        List<String> before = names();
        react("P20", 1, 5, "LIKE");
        react("P21", 1, 5, "LIKE");
        assertThat(names().subList(0, 2)).containsExactlyInAnyOrder("P20", "P21");
        jdbc.update("delete from perfume_reaction r using perfume p where p.id = r.perfume_id and p.name = 'P20'"
                + " and r.user_id = (select id from users where provider_id = 'u1')");
        assertThat(names().get(0)).isEqualTo("P21");
        jdbc.update("delete from users where provider_id = 'u2'");
        assertThat(names()).isEqualTo(before);
    }

    @Test
    void 한국_날짜가_같으면_순서가_같아_페이지가_겹치지_않고_날짜가_바뀌면_바뀐다() {
        List<String> all = names();
        now("2026-01-01T14:59:59Z");   // 한국 1월 1일 23:59:59
        List<String> paged = new ArrayList<>();
        for (int p = 0; p < 5; p++) {
            page(p, 7).content().forEach(s -> paged.add(s.name()));
        }
        assertThat(paged).isEqualTo(all).doesNotHaveDuplicates().hasSize(30);
        now("2026-01-01T15:00:00Z");   // 한국 1월 2일 0시
        assertThat(names()).isNotEqualTo(all).containsExactlyInAnyOrderElementsOf(all);
    }

    @Test
    void 나중에_넣은_향수도_똑같이_섞인다() {
        List<Row> rows = LongStream.rangeClosed(1, 483).mapToObj(id -> new Row(id, false, 0)).toList();
        double total = 0;
        int front = 0;
        for (int d = 0; d < 1000; d++) {
            List<Long> ids = PerfumeOrder.sort(rows, 5, DAY.plusDays(d)).stream().map(Row::id).toList();
            total += ids.indexOf(483L);
            front += ids.indexOf(483L) < 241 ? 1 : 0;
        }
        assertThat(total / 1000).isBetween(211.0, 271.0);   // 고르게 섞이면 평균 241 (표준 오차 4.4)
        assertThat(front).isBetween(420, 580);
    }
}
