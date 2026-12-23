package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 향수가 바뀌면 뒤에서 다시 계산하는 규칙: 한 번에 하나만, 계산 중에 또 바뀌면 한 번 더, 실패해도 다음 계산은 된다. */
class SimilarPerfumeSchedulerTest {

    final SimilarPerfumeService service = mock(SimilarPerfumeService.class);
    final SimilarPerfumeScheduler scheduler = new SimilarPerfumeScheduler(service, mock(SimilarPerfumeRepository.class));

    @AfterEach
    void stop() {
        scheduler.stop();
    }

    @Test
    void 계산_중에_여러_번_바뀌면_끝난_뒤_한_번만_더_하고_동시에_돌지_않는다() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger running = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        given(service.recompute()).willAnswer(call -> {
            most.accumulateAndGet(running.incrementAndGet(), Math::max);
            started.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            running.decrementAndGet();
            return 0;
        });
        scheduler.onPerfumesChanged(new PerfumesChanged(true));
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        for (int i = 0; i < 3; i++) {
            scheduler.onPerfumesChanged(new PerfumesChanged(true));
        }
        Thread nightly = new Thread(scheduler::recomputeNightly);   // 새벽 계산이 겹쳐도 기다린다
        nightly.start();
        release.countDown();
        nightly.join(10_000);
        verify(service, timeout(10_000).times(3)).recompute();   // 처음 + 한 번 더 + 새벽
        Thread.sleep(200);
        verifyNoMoreInteractions(service);
        assertThat(most).hasValue(1);
    }

    @Test
    void 실패해도_다음에_바뀌면_다시_계산하고_계절처럼_상관없는_값이_바뀌면_계산하지_않는다() {
        given(service.recompute()).willThrow(new IllegalStateException("시험")).willReturn(0);
        scheduler.onPerfumesChanged(new PerfumesChanged(true));
        verify(service, timeout(10_000)).recompute();
        scheduler.onPerfumesChanged(new PerfumesChanged(true));
        verify(service, timeout(10_000).times(2)).recompute();
        scheduler.onPerfumesChanged(new PerfumesChanged(false));
        verifyNoMoreInteractions(service);
    }
}
