package com.hyangnote.backend.consult;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 상담 기록은 app.consult.log-retention-days(90일), 저장한 Gemini 답은 app.consult.cache-days(30일)만 둔다. 매일 새벽 4시 10분(한국 시간)에 지운다. */
@Component
public class ConsultCleanup {

    private static final Logger log = LoggerFactory.getLogger(ConsultCleanup.class);

    private final ConsultLogRepository logRepository;
    private final ConsultCacheRepository cacheRepository;
    private final Duration logRetention;
    private final Duration cacheRetention;

    public ConsultCleanup(ConsultLogRepository logRepository, ConsultCacheRepository cacheRepository,
            @Value("${app.consult.log-retention-days}") int logDays, @Value("${app.consult.cache-days}") int cacheDays) {
        if (logDays < 1 || cacheDays < 1) {
            throw new IllegalStateException("app.consult.log-retention-days와 cache-days는 1 이상이어야 합니다.");
        }
        this.logRepository = logRepository;
        this.cacheRepository = cacheRepository;
        this.logRetention = Duration.ofDays(logDays);
        this.cacheRetention = Duration.ofDays(cacheDays);
    }

    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    @Transactional   // 같은 클래스 안에서 부르면 아래 메서드의 @Transactional은 적용되지 않는다
    public void deleteNightly() {
        deleteOld(Instant.now());
    }

    @Transactional
    public int deleteOld(Instant now) {
        int logs = logRepository.deleteCreatedBefore(now.minus(logRetention));
        int caches = cacheRepository.deleteCreatedBefore(now.minus(cacheRetention));
        log.info("{}일 지난 상담 기록 {}줄, {}일 지난 Gemini 답 {}줄을 지웠습니다.", logRetention.toDays(), logs,
                cacheRetention.toDays(), caches);
        return logs;
    }
}
