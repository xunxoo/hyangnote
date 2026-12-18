package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 향 노트(예: 베르가못). 여러 향수가 같은 노트를 함께 쓴다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Note {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    /** 노트 묶음 (Scento materials.csv의 material_family, 예: Wood). 사전에 없는 노트는 null. */
    private String materialFamily;

    public Note(String name) {
        this.name = name;
    }

    public void changeMaterialFamily(String materialFamily) {
        this.materialFamily = materialFamily;
    }
}
