package com.hyangnote.backend.myperfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.taste.TasteCalculator;

/** 나를 위한 추천의 사용자 벡터: 좋아요가 쌓이면 추천이 바뀌고, 싫어요한 향수와 비슷한 향수는 내려가는지. */
class PersonalProfileTest {

    // 칸: [나무, 시트러스, 달콤]
    static final double[][] FEATURES = Arrays.stream(new double[][] {
            { 1, 0, 0 },        // 0 나무
            { 0.9, 0.1, 0 },    // 1 나무 쪽
            { 0, 1, 0 },        // 2 시트러스
            { 0.1, 0.9, 0 },    // 3 시트러스 쪽
            { 0.7, 0, 0.7 },    // 4 나무 + 달콤
            { 0.7, 0.7, 0 },    // 5 나무 + 시트러스
            { 0, 0, 1 },        // 6 달콤
    }).map(TasteCalculator::l2).toArray(double[][]::new);
    static final double[] CITRUS_TEST = { 0, 1, 0 };

    static RecommendConfig config() throws IOException {
        try (InputStream in = new ClassPathResource(MyPerfumeService.CONFIG_PATH).getInputStream()) {
            return RecommendConfig.read(in);
        }
    }

    private static double score(double[] profile, int perfume) {
        double[] u = TasteCalculator.l2(profile);
        double s = 0;
        for (int j = 0; j < u.length; j++) {
            s += u[j] * FEATURES[perfume][j];
        }
        return s;
    }

    private static List<Integer> ranking(double[] profile) {
        List<String> brands = List.of("a", "b", "c", "d", "e", "f", "g");
        return TasteCalculator.recommend(profile, FEATURES, brands, Set.of(), FEATURES.length, 1).stream()
                .map(TasteCalculator.Pick::index).toList();
    }

    @Test
    void 테스트_결과도_좋아요도_없으면_null() throws IOException {
        assertThat(PersonalProfile.of(null, FEATURES, Set.of(), Set.of(6), config())).isNull();
    }

    @Test
    void 테스트_결과만_있으면_테스트와_가까운_순() throws IOException {
        assertThat(ranking(PersonalProfile.of(CITRUS_TEST, FEATURES, Set.of(), Set.of(), config())).subList(0, 2))
                .containsExactly(2, 3);
    }

    @Test
    void 좋아요가_쌓일수록_테스트_비중이_줄어_좋아한_쪽이_올라온다() throws IOException {
        RecommendConfig config = config();
        double before = score(PersonalProfile.of(CITRUS_TEST, FEATURES, Set.of(), Set.of(), config), 1);
        double oneLike = score(PersonalProfile.of(CITRUS_TEST, FEATURES, Set.of(0), Set.of(), config), 1);
        assertThat(oneLike).isGreaterThan(before);

        // 나무 향수를 test_half_life의 3배만큼 좋아하면 테스트(시트러스)보다 나무 쪽이 먼저
        int n = (int) config.testHalfLife() * 3;
        double[][] many = Arrays.copyOf(FEATURES, FEATURES.length + n);
        Set<Integer> likes = new java.util.HashSet<>();
        for (int i = FEATURES.length; i < many.length; i++) {
            many[i] = FEATURES[0];
            likes.add(i);
        }
        double[] profile = PersonalProfile.of(CITRUS_TEST, many, likes, Set.of(), config);
        assertThat(score(profile, 1)).isGreaterThan(score(profile, 3));
    }

    @Test
    void 싫어요한_향수와_비슷한_향수는_점수가_내려간다() throws IOException {
        RecommendConfig config = config();
        double[] liked = PersonalProfile.of(null, FEATURES, Set.of(0), Set.of(), config);
        assertThat(score(liked, 4)).isEqualTo(score(liked, 5), org.assertj.core.api.Assertions.within(1e-12));

        double[] withDislike = PersonalProfile.of(null, FEATURES, Set.of(0), Set.of(6), config);   // 달콤을 싫어함
        assertThat(score(withDislike, 4)).isLessThan(score(withDislike, 5));
        assertThat(ranking(withDislike).indexOf(4)).isGreaterThan(ranking(withDislike).indexOf(5));
    }

    @Test
    void 잘못된_설정은_읽지_않는다() {
        String ok = "{\"dislike_weight\": 0.5, \"test_half_life\": 5, \"brand_cap\": 2, \"max_limit\": 20}";
        assertThat(read(ok).brandCap()).isEqualTo(2);
        assertThatThrownBy(() -> read(ok.replace("0.5", "-0.5"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> read(ok.replace("\"test_half_life\": 5", "\"test_half_life\": 0")))
                .isInstanceOf(IllegalStateException.class);
        // 값이 빠지면 Jackson이 먼저 거부한다
        assertThatThrownBy(() -> read(ok.replace("\"test_half_life\": 5, ", ""))).isInstanceOf(RuntimeException.class);
    }

    private static RecommendConfig read(String json) {
        return RecommendConfig.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }
}
