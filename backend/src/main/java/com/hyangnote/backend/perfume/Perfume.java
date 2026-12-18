package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 향수. "브랜드 + 이름 + 농도"가 같으면 같은 향수로 본다.
 * (같은 이름이라도 EDT와 EDP는 향이 달라서 다른 향수로 취급)
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Perfume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "brand_id")
    private Brand brand;

    @Column(nullable = false)
    private String name;

    private String concentration;

    private Integer releaseYear;

    @Column(length = 1000)
    private String sourceUrl;

    public Perfume(Brand brand, String name, String concentration, Integer releaseYear, String sourceUrl) {
        this.brand = brand;
        this.name = name;
        this.concentration = concentration;
        this.releaseYear = releaseYear;
        this.sourceUrl = sourceUrl;
    }
}
