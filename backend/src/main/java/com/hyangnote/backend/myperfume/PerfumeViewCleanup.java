package com.hyangnote.backend.myperfume;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 본 향수 기록은 app.view-retention-days(90일)만 보관한다. 매일 새벽 4시(한국 시간)에 그보다 오래된 기록을 지운다. */
@Component
public class PerfumeViewCleanup {

    private static final Logger log = LoggerFactory.getLogger(PerfumeViewCleanup.class);

    private final PerfumeViewRepository viewRepository;
    private final Duration retention;

    public PerfumeViewCleanup(PerfumeViewRepository viewRepository,
            @Value("${app.view-retention-days}") int retentionDays) {
        if (retentionDays < 1) {
            throw new IllegalStateException("app.view-retention-days는 1 이상이어야 합니다.");
        }
        this.viewRepository = viewRepository;
        this.retention = Duration.ofDays(retentionDays);
    }

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    @Transactional   // 같은 클래스 안에서 부르면 아래 메서드의 @Transactional은 적용되지 않는다
    public void deleteNightly() {
        deleteOlderThanRetention(Instant.now());
    }

    @Transactional
    public int deleteOlderThanRetention(Instant now) {
        int deleted = viewRepository.deleteCreatedBefore(now.minus(retention));
        log.info("{}일 지난 본 향수 기록 {}줄을 지웠습니다.", retention.toDays(), deleted);
        return deleted;
    }
}
