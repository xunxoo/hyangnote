package com.hyangnote.backend.user;

import com.hyangnote.backend.perfume.Perfume;

/** 찾는 향수: 여성용, 남성용, 상관없음. 사람의 성별이 아니다. 고른 적 없으면 null로 둔다. */
public enum PreferredGender {
    FEMALE, MALE, ANY;

    /** 여성용이면 여성용과 공용, 남성용이면 남성용과 공용만 추천한다. */
    public boolean allows(Perfume.Gender gender) {
        return this == ANY || gender == Perfume.Gender.UNISEX || gender.name().equals(name());
    }
}
