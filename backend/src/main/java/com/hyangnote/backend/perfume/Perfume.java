package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

    public enum Gender { FEMALE, MALE, UNISEX }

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

    // 아래는 Scento 데이터의 향 정보. 목록 값(향 느낌, 계절, 시간대)은 ';'로 이어 붙여 저장한다.
    private String family;

    private String secondaryFamily;

    private String character;

    private String seasons;

    private String timesOfDay;

    @Column(length = 1000)
    private String description;

    /** Scento 인기 순위. 1이 가장 유명. 순위가 없는 향수가 많다(null). */
    private Integer popularityRank;

    /** 한글 이름 (예: 상탈 33). 국내에서 흔히 부르는 이름이 있으면 그것. 없으면 null. */
    private String nameKo;

    /** 관리자가 직접 추가한 향수. 이것만 관리자 화면에서 고칠 수 있고, perfumes.csv로 덮어쓰지 않는다. */
    private boolean addedByAdmin;

    /** 브랜드가 정한 성별. 직접 추가한 향수만 있고, 원래 향수는 null (consult_pool.csv에 있다). */
    @Enumerated(EnumType.STRING)
    private Gender gender;

    /** 들어 있는 향, ';' 구분. 직접 추가한 향수만 있고, 원래 향수는 null (perfume_contains.csv에 있다). */
    private String containedFeels;

    public Perfume(Brand brand, String name, String concentration, Integer releaseYear, String sourceUrl) {
        this.brand = brand;
        this.name = name;
        this.concentration = concentration;
        this.releaseYear = releaseYear;
        this.sourceUrl = sourceUrl;
    }

    /** 향 정보를 CSV 값으로 바꾼다. 이미 저장된 향수에도 새 열을 채우려고 쓴다. */
    public void updateProfile(String family, String secondaryFamily, String character, String seasons,
            String timesOfDay, String description, Integer popularityRank) {
        this.family = family;
        this.secondaryFamily = secondaryFamily;
        this.character = character;
        this.seasons = seasons;
        this.timesOfDay = timesOfDay;
        this.description = description;
        this.popularityRank = popularityRank;
    }

    /** 관리자 화면에서 추가하거나 고친 값으로 바꾼다. */
    public void fillByAdmin(Brand brand, String name, String nameKo, String concentration, Gender gender, String family,
            String character, String seasons, String containedFeels) {
        this.addedByAdmin = true;
        this.brand = brand;
        this.name = name;
        this.nameKo = nameKo;
        this.concentration = concentration;
        this.gender = gender;
        this.family = family;
        this.character = character;
        this.seasons = seasons;
        this.containedFeels = containedFeels;
    }

    public void changeNameKo(String nameKo) {
        this.nameKo = nameKo;
    }
}
