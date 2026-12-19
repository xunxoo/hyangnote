package com.hyangnote.backend.perfume;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 브랜드. 이름이 같은 브랜드는 하나만 존재한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Brand {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    /** 한국에서 쓰는 한글 이름 (예: 르라보). 없으면 null. */
    private String nameKo;

    public Brand(String name) {
        this.name = name;
    }

    public void changeNameKo(String nameKo) {
        this.nameKo = nameKo;
    }
}
