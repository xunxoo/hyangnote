package com.hyangnote.backend;

import static org.assertj.core.api.Assertions.assertThatNoException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.hyangnote.backend.consult.ConsultCleanup;
import com.hyangnote.backend.myperfume.PerfumeViewCleanup;

/** 스케줄러가 부르는 것처럼 트랜잭션 없이 deleteNightly()를 직접 부른다. */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import({ ConsultCleanup.class, PerfumeViewCleanup.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CleanupScheduleTest {

    @Autowired ConsultCleanup consultCleanup;
    @Autowired PerfumeViewCleanup viewCleanup;

    @Test
    void 트랜잭션_없이_불러도_지운다() {
        assertThatNoException().isThrownBy(consultCleanup::deleteNightly);
        assertThatNoException().isThrownBy(viewCleanup::deleteNightly);
    }
}
