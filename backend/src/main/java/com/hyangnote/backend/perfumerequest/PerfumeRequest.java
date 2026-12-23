package com.hyangnote.backend.perfumerequest;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 향수 추가 요청. 같은 요청은 한 줄이고 횟수만 센다 (PerfumeRequestRepository.add). 누가 요청했는지는 남기지 않는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PerfumeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String requestKey;

    private String brand;

    private String name;

    private int requestCount;

    private boolean rejected;

    /** 이 요청으로 추가한 향수. 아직이면 null. */
    private Long perfumeId;

    private Instant createdAt;

    public void changeRejected(boolean rejected) {
        this.rejected = rejected;
    }

    public void added(Long perfumeId) {
        this.perfumeId = perfumeId;
    }
}
