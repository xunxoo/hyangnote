package com.hyangnote.backend.perfume;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/** 사람이 적은 브랜드와 이름이 같은 향수인지 본다. 영어와 한글 이름, 띄어쓰기와 대소문자를 구분하지 않는다. */
public final class PerfumeNames {

    private PerfumeNames() {
    }

    /** 화면에서 받은 글자 정리: 글자 모양을 하나로(NFKC), 보이지 않는 글자는 공백으로, 공백은 하나로. null이면 "". */
    public static String clean(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFKC).replaceAll("[\\p{C}\\s]+", " ").strip();
    }

    /** 공백을 빼고 소문자로 (르 라보 = 르라보) */
    public static String squash(String s) {
        return clean(s).replace(" ", "").toLowerCase(Locale.ROOT);
    }

    /** 같은 요청인지 볼 때 쓰는 값. 아는 브랜드면 영어 이름으로 맞춰서 "르라보"와 "Le Labo"가 같아진다. */
    public static String key(List<PerfumeSummary> perfumes, String brand, String name) {
        String b = squash(brand);
        List<String> brands = perfumes.stream().map(p -> forms(p.brand(), p.brandKo())).filter(f -> f.contains(b))
                .findFirst().orElse(List.of(b));
        return brands.get(0) + "\t" + withoutBrand(brands, name);
    }

    public static boolean same(PerfumeSummary p, String brand, String name) {
        List<String> brands = forms(p.brand(), p.brandKo());
        return brands.contains(squash(brand)) && forms(p.name(), p.nameKo()).stream()
                .anyMatch(n -> withoutBrand(brands, n).equals(withoutBrand(brands, name)));
    }

    /** 이름 앞에 브랜드까지 적었으면 뺀다 (검색어 "르라보 상탈 33"이 이름 칸에 그대로 들어온다) */
    private static String withoutBrand(List<String> brands, String name) {
        String n = squash(name);
        return brands.stream().filter(b -> n.startsWith(b) && n.length() > b.length()).findFirst()
                .map(b -> n.substring(b.length())).orElse(n);
    }

    private static List<String> forms(String english, String korean) {
        return Stream.of(english, korean).filter(s -> s != null).map(PerfumeNames::squash).toList();
    }
}
