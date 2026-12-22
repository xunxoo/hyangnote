package com.hyangnote.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling   // SimilarPerfumeScheduler(새벽 3시 재계산), PerfumeViewCleanup(새벽 4시 오래된 본 기록 삭제), ConsultCleanup(새벽 4시 10분 오래된 상담 기록 삭제)
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}
