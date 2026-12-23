package com.hyangnote.backend.myperfume;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원이 가지고 있는 향수. 찜과 별개다. 테이블은 V10__add_owned_perfume_and_official_url.sql */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OwnedPerfume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long perfumeId;

    @Column(nullable = false)
    private Instant createdAt;
}
