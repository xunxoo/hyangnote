package com.hyangnote.backend.taste;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hyangnote.backend.taste.TasteConfig.Answer;
import com.hyangnote.backend.taste.TasteConfig.Question;

/**
 * 취향 테스트 계산. analysis/04_taste_types.ipynb의 features, user_features, assign과 추천(취향 점수)을 그대로 옮겼다.
 * DB와 상관없는 순수 계산이라, 테스트에서 config의 예시로 파이썬 결과와 비교한다.
 *
 * - 특징: 덩어리(family, character, season)마다 길이 1로 맞추고(0이면 그대로) block_weights를 곱해 이어 붙인다.
 * - 유형: 사용자 특징과 유형 중심값의 코사인 유사도가 가장 큰 유형 (같으면 앞 유형).
 * - 추천: 사용자 특징과 향수 특징의 코사인 유사도가 큰 순 (같으면 앞 향수), 같은 브랜드는 최대 brandCap개.
 */
public final class TasteCalculator {

    private final TasteConfig config;
    private final Map<String, Map<String, Integer>> columnIndex = new LinkedHashMap<>();
    private final Map<String, Answer> answerById = new HashMap<>();
    private final Map<String, Question> questionOfAnswer = new HashMap<>();
    private final double[][] centroids;   // 길이 1로 맞춘 유형 중심값

    public TasteCalculator(TasteConfig config) {
        this.config = config;
        for (String block : TasteConfig.BLOCKS) {
            Map<String, Integer> index = new HashMap<>();
            List<String> columns = config.features().get(block);
            for (int i = 0; i < columns.size(); i++) {
                index.put(columns.get(i), i);
            }
            columnIndex.put(block, index);
        }
        for (Question q : config.questions()) {
            for (Answer a : q.answers()) {
                answerById.put(a.id(), a);
                questionOfAnswer.put(a.id(), q);
            }
        }
        centroids = config.types().stream().map(t -> l2(t.centroid())).toArray(double[][]::new);
    }

    /**
     * 답 id 목록 → 사용자 특징. 질문마다 답이 정확히 하나여야 한다 (아니면 IllegalArgumentException).
     * 노트북처럼 질문 순서대로 더한다 (보낸 순서가 달라도 같은 값이 나오게).
     */
    public double[] userFeatures(Collection<String> answerIds) {
        Map<String, Answer> chosen = new HashMap<>();   // 질문 id → 고른 답
        for (String id : answerIds) {
            Answer a = answerById.get(id);
            if (a == null) {
                throw new IllegalArgumentException("모르는 답입니다: " + id);
            }
            if (chosen.put(questionOfAnswer.get(id).id(), a) != null) {
                throw new IllegalArgumentException("한 질문에 답이 둘 이상입니다: " + questionOfAnswer.get(id).id());
            }
        }
        if (chosen.size() != config.questions().size()) {
            throw new IllegalArgumentException("모든 질문에 답해야 합니다: " + chosen.size() + " / " + config.questions().size());
        }
        Map<String, double[]> blocks = emptyBlocks();
        for (Question q : config.questions()) {
            Answer a = chosen.get(q.id());
            for (Map.Entry<String, Map<String, Double>> e : a.scores().entrySet()) {
                double[] block = blocks.get(e.getKey());
                for (Map.Entry<String, Double> s : e.getValue().entrySet()) {
                    block[columnIndex.get(e.getKey()).get(s.getKey())] += s.getValue() * a.weight();
                }
            }
        }
        return features(blocks);
    }

    /**
     * 향수 특징: family는 노트 묶음별 노트 개수, character·season은 있으면 1. 설정에 없는 칸은 버린다.
     * @param familyCounts 노트 묶음(material_family) → 그 묶음에 속한 노트 수 (단계마다 따로 센다)
     */
    public double[] perfumeFeatures(Map<String, Integer> familyCounts, Collection<String> characters,
            Collection<String> seasons) {
        Map<String, double[]> blocks = emptyBlocks();
        familyCounts.forEach((family, count) -> put(blocks, "family", family, count));
        characters.forEach(c -> put(blocks, "character", c, 1));
        seasons.forEach(s -> put(blocks, "season", s, 1));
        return features(blocks);
    }

    /** 유형 번호 (config.types() 안의 순서). */
    public int typeIndex(double[] userFeatures) {
        double[] u = l2(userFeatures);
        int best = 0;
        for (int t = 1; t < centroids.length; t++) {
            if (dot(u, centroids[t]) > dot(u, centroids[best])) {
                best = t;
            }
        }
        return best;
    }

    /** 유형 중심값 (길이 1). typeIndex: config.types() 안의 번호 */
    public double[] centroid(int typeIndex) {
        return centroids[typeIndex];
    }

    /** index: perfumes 안의 번호, score: 취향 점수 (코사인 유사도). */
    public record Pick(int index, double score) {
    }

    /**
     * 취향 점수 상위 k개 향수 (exclude는 빼고, 같은 브랜드 최대 brandCap개).
     * @param perfumes 길이 1로 맞춘 향수 특징
     * @param brands 향수마다 브랜드
     * @param exclude 뺄 향수 번호 (결과 유형의 대표 향수)
     */
    public static List<Pick> recommend(double[] userFeatures, double[][] perfumes, List<String> brands,
            Set<Integer> exclude, int k, int brandCap) {
        double[] u = l2(userFeatures);
        double[] score = new double[perfumes.length];
        List<Integer> order = new ArrayList<>(perfumes.length);
        for (int i = 0; i < perfumes.length; i++) {
            score[i] = dot(u, perfumes[i]);
            order.add(i);
        }
        order.sort(Comparator.<Integer>comparingDouble(i -> -score[i]).thenComparingInt(i -> i));
        List<Pick> picked = new ArrayList<>();
        Map<String, Integer> perBrand = new HashMap<>();
        for (int i : order) {
            if (!exclude.contains(i) && perBrand.merge(brands.get(i), 1, Integer::sum) <= brandCap) {
                picked.add(new Pick(i, score[i]));
                if (picked.size() == k) {
                    break;
                }
            }
        }
        return picked;
    }

    /** 질문 순서대로 답 id. 저장할 때 쓴다. */
    public List<String> sorted(Collection<String> answerIds) {
        Set<String> set = new HashSet<>(answerIds);
        List<String> out = new ArrayList<>();
        for (Question q : config.questions()) {
            q.answers().stream().map(Answer::id).filter(set::contains).forEach(out::add);
        }
        return out;
    }

    private Map<String, double[]> emptyBlocks() {
        Map<String, double[]> blocks = new LinkedHashMap<>();
        for (String block : TasteConfig.BLOCKS) {
            blocks.put(block, new double[config.features().get(block).size()]);
        }
        return blocks;
    }

    private void put(Map<String, double[]> blocks, String block, String column, double value) {
        Integer j = columnIndex.get(block).get(column);
        if (j != null) {
            blocks.get(block)[j] += value;
        }
    }

    private double[] features(Map<String, double[]> blocks) {
        double[] out = new double[config.width()];
        int offset = 0;
        for (String block : TasteConfig.BLOCKS) {
            double[] v = l2(blocks.get(block));
            double w = config.blockWeights().get(block);
            for (int j = 0; j < v.length; j++) {
                out[offset + j] = w * v[j];
            }
            offset += v.length;
        }
        return out;
    }

    /** 길이 1로 (0이면 그대로 0). */
    public static double[] l2(double[] v) {
        double norm = Math.sqrt(dot(v, v));
        double d = norm == 0 ? 1 : norm;
        double[] out = new double[v.length];
        for (int i = 0; i < v.length; i++) {
            out[i] = v[i] / d;
        }
        return out;
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += a[i] * b[i];
        }
        return s;
    }
}
