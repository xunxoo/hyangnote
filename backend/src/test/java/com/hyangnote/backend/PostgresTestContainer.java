package com.hyangnote.backend;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * DB 테스트용 PostgreSQL. 운영(docker-compose.yml)과 같은 버전을 Docker로 띄우고, 테이블은 Flyway SQL로 만든다.
 * 테스트 클래스에 @ImportTestcontainers(PostgresTestContainer.class)를 붙이면 접속 정보가 자동으로 연결된다.
 * static이라 테스트 전체에서 컨테이너 하나를 같이 쓴다. 데이터는 @DataJpaTest가 테스트마다 롤백한다.
 */
public interface PostgresTestContainer {

    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");
}
