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

    /** 한글 이름 (예: 상탈 33). 국내에서 흔히 부르는 이름이 있으면 그것. 없으면 null. */
    private String nameKo;

    /** 브랜드가 정한 성별. 확신이 낮으면 공용. */
    @Enumerated(EnumType.STRING)
    private Gender gender = Gender.UNISEX;

    /** 들어 있는 향, ';' 구분. 주된 향(character)에 재료로 찾은 약한 향까지 더한 것. 향 상담이 싫은 향을 뺄 때 쓴다. */
    private String containedFeels = "";

    /** 먼저 추천 (PerfumeOrder) */
    private boolean priority;

    /** 향 상담에서 character 대신 쓰는 주된 향, ';' 구분. 직접 고친 향수만 있고 나머지는 null. */
    private String mainFeels;

    /** 공식 사이트의 이 향수 주소 (https). 없으면 null이고 브랜드 주소를 쓴다. sourceUrl(Scento)과 다르다. */
    private String officialUrl;

    public Perfume(Brand brand, String name, String concentration, Integer releaseYear, String sourceUrl) {
        this.brand = brand;
        this.name = name;
        this.concentration = concentration;
        this.releaseYear = releaseYear;
        this.sourceUrl = sourceUrl;
    }

    /** 향 정보를 CSV 값으로 채운다. */
    public void updateProfile(String family, String secondaryFamily, String character, String seasons,
            String timesOfDay, String description) {
        this.family = family;
        this.secondaryFamily = secondaryFamily;
        this.character = character;
        this.seasons = seasons;
        this.timesOfDay = timesOfDay;
        this.description = description;
    }

    /** 향 상담과 순서에 쓰는 값을 CSV 값으로 채운다. */
    public void updateConsultValues(Gender gender, boolean priority, String mainFeels) {
        this.gender = gender;
        this.priority = priority;
        this.mainFeels = mainFeels;
    }

    public void changeContainedFeels(String containedFeels) {
        this.containedFeels = containedFeels;
    }

    /** 관리자 화면의 값으로 바꾼다. 화면에 없는 값(설명, 보조 계열, 출시 연도, 출처)은 그대로 둔다. */
    public void edit(Brand brand, String name, String nameKo, String concentration, Gender gender, String family,
            String character, String seasons, String timesOfDay, boolean priority, String containedFeels, String mainFeels,
            String officialUrl) {
        this.brand = brand;
        this.name = name;
        this.nameKo = nameKo;
        this.concentration = concentration;
        this.gender = gender;
        this.family = family;
        this.character = character;
        this.seasons = seasons;
        this.timesOfDay = timesOfDay;
        this.priority = priority;
        this.containedFeels = containedFeels;
        this.mainFeels = mainFeels;
        this.officialUrl = officialUrl;
    }

    public void changeNameKo(String nameKo) {
        this.nameKo = nameKo;
    }
}
