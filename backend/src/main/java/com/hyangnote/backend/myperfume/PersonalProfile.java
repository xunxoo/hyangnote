package com.hyangnote.backend.myperfume;

import java.util.Set;

import com.hyangnote.backend.taste.TasteCalculator;

/**
 * 나를 위한 추천의 사용자 벡터. DB와 상관없는 순수 계산이라 테스트에서 바로 확인한다.
 * u = a × l2(취향 테스트 특징) + (1 - a) × l2(Σ 좋아한 향수 특징) - dislike_weight × l2(Σ 싫어한 향수 특징)
 * a = test_half_life / (test_half_life + 좋아한 향수 수). 테스트 결과가 없으면 0, 좋아한 향수가 없으면 1.
 * 향수 점수는 이 벡터와 향수 특징(길이 1)의 내적.
 */
public final class PersonalProfile {

    private PersonalProfile() {
    }

    /**
     * @param test 취향 테스트의 사용자 특징 (없으면 null)
     * @param features 길이 1로 맞춘 향수 특징
     * @param positive 좋아한(하트) 향수 번호
     * @param negative 싫어한 향수 번호
     * @return 사용자 벡터. 테스트 결과도 좋아한 향수도 없으면 null (PerfumeOrder 순서로 대신한다)
     */
    public static double[] of(double[] test, double[][] features, Set<Integer> positive, Set<Integer> negative,
            RecommendConfig config) {
        if (test == null && positive.isEmpty()) {
            return null;
        }
        int dim = features.length == 0 ? 0 : features[0].length;
        double a = test == null ? 0 : config.testHalfLife() / (config.testHalfLife() + positive.size());
        double[] u = new double[dim];
        if (test != null) {
            add(u, TasteCalculator.l2(test), a);
        }
        add(u, TasteCalculator.l2(sum(features, positive, dim)), 1 - a);
        add(u, TasteCalculator.l2(sum(features, negative, dim)), -config.dislikeWeight());
        return u;
    }

    private static double[] sum(double[][] features, Set<Integer> perfumes, int dim) {
        double[] s = new double[dim];
        perfumes.forEach(i -> add(s, features[i], 1));
        return s;
    }

    private static void add(double[] target, double[] v, double scale) {
        for (int j = 0; j < target.length; j++) {
            target[j] += scale * v[j];
        }
    }
}
