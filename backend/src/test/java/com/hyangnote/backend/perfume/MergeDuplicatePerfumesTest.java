package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** V12: 이미 향수가 있는 DB에서 겹친 향수를 합칠 때 회원 기록이 남기는 향수로 옮겨지는지. 빈 DB는 서버를 켜는 모든 테스트가 지나간다. */
class MergeDuplicatePerfumesTest {

    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:16");

    @BeforeAll
    static void start() {
        DB.start();
    }

    @AfterAll
    static void stop() {
        DB.stop();
    }

    @Test
    void 기록을_남기는_향수로_옮기고_이미_있으면_겹치지_않는다() {
        var source = new DriverManagerDataSource(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        Flyway.configure().dataSource(source).target("11").load().migrate();
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                insert into brand (id, name) values (1, 'Le Labo'), (2, 'Jean Paul Gaultier'), (3, 'Marc Jacobs');
                insert into perfume (id, brand_id, name, concentration, gender, contained_feels) values
                    (1, 1, 'Thé Noir 29', 'EDP', 'UNISEX', ''), (2, 1, 'Noir 29', 'EDP', 'UNISEX', ''),
                    (3, 2, 'Divine', 'EDP', 'FEMALE', ''), (4, 3, 'Divine', 'EDP', 'FEMALE', '');
                insert into users (id, provider, provider_id, nickname, role, created_at) values
                    (1, 'KAKAO', '1', '가', 'USER', now()), (2, 'KAKAO', '2', '나', 'USER', now());
                insert into perfume_reaction (user_id, perfume_id, reaction, created_at) values
                    (1, 2, 'LIKE', now()), (2, 2, 'LIKE', now()), (2, 1, 'DISLIKE', now());
                insert into owned_perfume (user_id, perfume_id, created_at) values (1, 1, now()), (1, 2, now()), (2, 2, now());
                insert into perfume_view (user_id, perfume_id, created_at) values (1, 1, now()), (1, 2, now());
                insert into perfume_request (request_key, brand, name, request_count, rejected, perfume_id, created_at)
                    values ('a', 'Le Labo', 'Noir 29', 1, false, 2, now());
                """);

        Flyway.configure().dataSource(source).load().migrate();

        // 남기는 향수(Gaultier Divine)가 없으면 지우지 않고, 다른 브랜드의 같은 이름도 그대로다
        assertThat(jdbc.queryForList("select id from perfume order by id", Long.class)).containsExactly(1L, 3L, 4L);
        assertThat(jdbc.queryForList("select user_id || ' ' || perfume_id || ' ' || reaction from perfume_reaction order by user_id", String.class))
                .containsExactly("1 1 LIKE", "2 1 DISLIKE");
        assertThat(jdbc.queryForList("select user_id || ' ' || perfume_id from owned_perfume order by user_id", String.class))
                .containsExactly("1 1", "2 1");
        assertThat(jdbc.queryForList("select perfume_id from perfume_view", Long.class)).containsExactly(1L, 1L);
        assertThat(jdbc.queryForObject("select perfume_id from perfume_request", Long.class)).isEqualTo(1L);
    }
}
