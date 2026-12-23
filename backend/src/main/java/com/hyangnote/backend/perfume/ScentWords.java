package com.hyangnote.backend.perfume;

import java.util.List;
import java.util.Map;

/**
 * 향 느낌(Scento character)을 한국어 문장으로 쓰는 말. 향수 카드의 느낌 줄(PerfumeSummary.feel)과 향 상담 문장(consult.ConsultRules)이 함께 쓴다.
 */
public final class ScentWords {

    /**
     * 향 느낌 → {이어 쓰는 꼴, 꾸미는 꼴, 끝맺는 꼴}. 앞의 두 꼴은 frontend/lib/scent-summary.ts의 FEELS와 같은 말이다.
     * 예) 깨끗하고 산뜻한 향 / 깨끗하고 산뜻해요
     */
    private static final Map<String, String[]> PHRASES = Map.ofEntries(
            Map.entry("floral", new String[] { "꽃향기가 나고", "꽃향기가 나는", "꽃향기가 나요" }),
            Map.entry("warm", new String[] { "따뜻하고", "따뜻한", "따뜻해요" }),
            Map.entry("citrusy", new String[] { "상큼하고", "상큼한", "상큼해요" }),
            Map.entry("fresh", new String[] { "산뜻하고", "산뜻한", "산뜻해요" }),
            Map.entry("sweet", new String[] { "달콤하고", "달콤한", "달콤해요" }),
            Map.entry("spicy", new String[] { "알싸하고", "알싸한", "알싸해요" }),
            Map.entry("woody", new String[] { "나무 향이 나고", "나무 향이 나는", "나무 향이 나요" }),
            Map.entry("fruity", new String[] { "과일처럼 싱그럽고", "과일처럼 싱그러운", "과일처럼 싱그러워요" }),
            Map.entry("earthy", new String[] { "흙내음이 나고", "흙내음이 나는", "흙내음이 나요" }),
            Map.entry("creamy", new String[] { "부드럽고", "부드러운", "부드러워요" }),
            Map.entry("herbal", new String[] { "허브 향이 나고", "허브 향이 나는", "허브 향이 나요" }),
            Map.entry("powdery", new String[] { "보송하고", "보송한", "보송해요" }),
            Map.entry("resinous", new String[] { "그윽하고", "그윽한", "그윽해요" }),
            Map.entry("musky", new String[] { "포근하고", "포근한", "포근해요" }),
            Map.entry("green", new String[] { "풀잎처럼 푸릇하고", "풀잎처럼 푸릇한", "풀잎처럼 푸릇해요" }),
            Map.entry("amber", new String[] { "은은하게 달고", "은은하게 단", "은은하게 달아요" }),
            Map.entry("smoky", new String[] { "스모키하고", "스모키한", "스모키해요" }),
            Map.entry("clean", new String[] { "깨끗하고", "깨끗한", "깨끗해요" }),
            Map.entry("salty", new String[] { "짭짤하고", "짭짤한", "짭짤해요" }),
            Map.entry("leathery", new String[] { "가죽 향이 나고", "가죽 향이 나는", "가죽 향이 나요" }),
            Map.entry("rich", new String[] { "진하고", "진한", "진해요" }));

    private ScentWords() {
    }

    /** 아는 향 느낌인지 */
    public static boolean knows(String feel) {
        return PHRASES.containsKey(feel);
    }

    /** 이어 쓰는 꼴 (예: 깨끗하고) */
    public static String connecting(String feel) {
        return PHRASES.get(feel)[0];
    }

    /** 꾸미는 꼴 (예: 깨끗한) */
    public static String modifying(String feel) {
        return PHRASES.get(feel)[1];
    }

    /** 향 느낌 앞의 두 개로 만든 한 줄 (예: 포근하고 달콤해요.). 상담 카드 이유와 향수 카드가 함께 쓴다. 모르는 값은 건너뛰고, 아는 느낌이 없으면 null. */
    public static String feelLine(List<String> feels) {
        List<String> known = feels.stream().filter(PHRASES::containsKey).limit(2).toList();
        if (known.size() == 2) {
            return PHRASES.get(known.get(0))[0] + " " + PHRASES.get(known.get(1))[2] + ".";
        }
        return known.size() == 1 ? PHRASES.get(known.get(0))[2] + "." : null;
    }
}
