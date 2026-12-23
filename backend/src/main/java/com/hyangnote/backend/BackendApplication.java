package com.hyangnote.backend;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling   // SimilarPerfumeScheduler(새벽 3시 재계산), PerfumeViewCleanup(새벽 4시 오래된 본 기록 삭제), ConsultCleanup(새벽 4시 10분 오래된 상담 기록 삭제)
public class BackendApplication {

	/** 날짜가 바뀌는 기준은 한국 시간. 테스트에서 날짜를 고정하려고 빈으로 둔다. */
	@Bean
	Clock clock() {
		return Clock.system(ZoneId.of("Asia/Seoul"));
	}

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}
