package com.hyangnote.backend.perfume;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 비슷한 향수를 언제 계산할지 정한다. 어느 때든 한 번에 하나만 돌고, 계산은 한 트랜잭션이라 끝날 때까지 전 결과가 보인다.
 * - 서버 시작: 처음 향수를 넣은 다음(@Order 2), 비슷한 향수가 없는 향수가 있을 때만 계산
 * - 향수 추가·고치기·삭제: 저장이 끝난 뒤 뒤에서 바로. 계산 중에 또 바뀌면 끝난 뒤 한 번 더
 * - 매일 새벽 3시(한국 시간): 다시 계산
 */
@Component
@Order(2)
public class SimilarPerfumeScheduler implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SimilarPerfumeScheduler.class);

    private final SimilarPerfumeService similarPerfumeService;
    private final SimilarPerfumeRepository similarPerfumeRepository;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** 아직 시작하지 않은 계산이 줄에 있는지. 있으면 또 넣지 않는다. */
    private final AtomicBoolean queued = new AtomicBoolean();

    public SimilarPerfumeScheduler(SimilarPerfumeService similarPerfumeService,
            SimilarPerfumeRepository similarPerfumeRepository) {
        this.similarPerfumeService = similarPerfumeService;
        this.similarPerfumeRepository = similarPerfumeRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (similarPerfumeRepository.countPerfumesWithoutSimilar() > 0) {
            log.info("비슷한 향수가 없는 향수가 있어서 계산합니다.");
            recompute();
        }
    }

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Seoul")
    public void recomputeNightly() {
        recompute();
    }

    /** 커밋 뒤에 불린다. */
    @TransactionalEventListener
    public void onPerfumesChanged(PerfumesChanged event) {
        if (event.similarity() && queued.compareAndSet(false, true)) {
            worker.execute(() -> {
                try {
                    recompute();
                } catch (RuntimeException e) {
                    log.error("비슷한 향수 계산에 실패해서 전 결과를 그대로 둡니다.", e);
                }
            });
        }
    }

    private synchronized void recompute() {
        queued.set(false);   // 여기부터 바뀐 것은 이번 계산에 안 들어갈 수 있어서 한 번 더 한다
        similarPerfumeService.recompute();
    }

    @PreDestroy
    void stop() {
        worker.shutdown();
    }
}
