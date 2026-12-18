package com.hyangnote.backend.perfume;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 비슷한 향수를 언제 계산할지 정한다.
 * - 서버 시작: 향수 CSV를 넣은 다음(@Order 2), 테이블이 비어 있을 때만 계산
 * - 매일 새벽 3시(한국 시간): 다시 계산
 */
@Component
@Order(2)
public class SimilarPerfumeScheduler implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SimilarPerfumeScheduler.class);

    private final SimilarPerfumeService similarPerfumeService;
    private final SimilarPerfumeRepository similarPerfumeRepository;

    public SimilarPerfumeScheduler(SimilarPerfumeService similarPerfumeService,
            SimilarPerfumeRepository similarPerfumeRepository) {
        this.similarPerfumeService = similarPerfumeService;
        this.similarPerfumeRepository = similarPerfumeRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        long count = similarPerfumeRepository.count();
        if (count > 0) {
            log.info("비슷한 향수 {}줄이 이미 있어서 시작할 때는 계산하지 않습니다. (매일 새벽 3시에 다시 계산)", count);
            return;
        }
        log.info("비슷한 향수 테이블이 비어 있어서 계산합니다.");
        similarPerfumeService.recompute();
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void recomputeNightly() {
        similarPerfumeService.recompute();
    }
}
