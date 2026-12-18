package com.hyangnote.backend.perfume;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.hyangnote.backend.perfume.PerfumeNote.Position;
import com.hyangnote.backend.perfume.SimilarityConfig.Feature;

/**
 * 비슷한 향수 계산. analysis/02_similarity.ipynb(F)와 03_learned_similarity.ipynb(G)의 numpy 계산을 그대로 옮겼다.
 * DB와 상관없는 순수 계산이라, 테스트에서 CSV만으로 파이썬 결과와 비교한다.
 *
 * 순서: 점수가 큰 순, 점수가 같으면 items 순서(= CSV 순서 = DB id 순서)가 앞선다 (numpy의 stable 정렬과 같게).
 */
public final class SimilarityCalculator {

    /** 향수 하나. notes는 단계별 노트 이름(한글). */
    public record Item(String brand, String name, String family, String secondaryFamily,
            Map<Position, List<String>> notes) {
    }

    /** index: items 안의 번호. overlapNotes: 두 향수에 함께 있는 노트 (드문 노트 먼저). */
    public record Match(int index, double score, List<String> overlapNotes) {
    }

    private static final Position[] TIERS = { Position.TOP, Position.MIDDLE, Position.BASE };

    private final List<Item> items;
    private final SimilarityConfig config;
    private final int n;
    private final List<String> noteNames = new ArrayList<>();
    private final boolean[][] has;        // [향수][노트] 단계 상관없이 노트가 있는지
    private final double[] idf;           // 노트별
    private final double[][] score;       // [향수][향수]
    private final String[] normalizedNames;

    private SimilarityCalculator(List<Item> items, Map<String, String> groupByNote, SimilarityConfig config) {
        this.items = items;
        this.config = config;
        this.n = items.size();
        this.normalizedNames = items.stream().map(it -> normalize(it.name())).toArray(String[]::new);

        Map<String, Integer> noteIndex = new LinkedHashMap<>();
        Map<String, Integer> groupIndex = new LinkedHashMap<>();
        for (Item item : items) {
            for (List<String> names : item.notes().values()) {
                for (String note : names) {
                    if (noteIndex.putIfAbsent(note, noteIndex.size()) == null) {
                        noteNames.add(note);
                    }
                    String group = groupByNote.get(note);
                    if (group != null) {
                        groupIndex.putIfAbsent(group, groupIndex.size());
                    }
                }
            }
        }
        int noteCount = noteIndex.size();
        int[] groupOfNote = new int[noteCount];
        for (String note : noteNames) {
            String group = groupByNote.get(note);
            groupOfNote[noteIndex.get(note)] = group == null ? -1 : groupIndex.get(group);
        }

        // 노트 값: F는 단계 가중치(한 노트가 여러 단계에 있으면 큰 값), G는 있으면 1
        has = new boolean[n][noteCount];
        double[][] weight = new double[n][noteCount];
        boolean[][][] tier = new boolean[TIERS.length][n][noteCount];
        for (int i = 0; i < n; i++) {
            for (Map.Entry<Position, List<String>> e : items.get(i).notes().entrySet()) {
                double w = "F".equals(config.method())
                        ? config.noteWeight().get(e.getKey().name().toLowerCase(Locale.ROOT)) : 1.0;
                for (String note : e.getValue()) {
                    int j = noteIndex.get(note);
                    has[i][j] = true;
                    weight[i][j] = Math.max(weight[i][j], w);
                    int t = Arrays.asList(TIERS).indexOf(e.getKey());
                    if (t >= 0) {
                        tier[t][i][j] = true;
                    }
                }
            }
        }
        idf = idf(has);

        // 노트 묶음: 묶음별로 노트 값을 더한 개수 벡터, 묶음 IDF는 그 묶음 노트가 하나라도 든 향수 수로
        double[][] groupRaw = new double[n][groupIndex.size()];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < noteCount; j++) {
                if (has[i][j] && groupOfNote[j] >= 0) {
                    groupRaw[i][groupOfNote[j]] += weight[i][j];
                }
            }
        }
        double[] groupIdf = idf(groupRaw);
        double[][] groupVec = l2(multiply(groupRaw, groupIdf));

        score = new double[n][n];
        if ("F".equals(config.method())) {
            double alpha = config.familyGroup().alpha();
            double[][] noteVec = l2(multiply(weight, idf));
            double[][] joined = new double[n][];
            for (int i = 0; i < n; i++) {
                double[] row = Arrays.copyOf(noteVec[i], noteCount + groupVec[i].length);
                for (int g = 0; g < groupVec[i].length; g++) {
                    row[noteCount + g] = alpha * groupVec[i][g];
                }
                joined[i] = row;
            }
            double[][] combined = l2(joined);
            double same = config.familyBonus().sameMainFamily();
            double any = config.familyBonus().anyFamilyOverlap();
            fillSymmetric((i, j) -> dot(combined[i], combined[j])
                    + (sameMainFamily(i, j) ? same : anyFamilyOverlap(i, j) ? any : 0.0));
        } else {
            double[][] binary = new double[n][noteCount];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < noteCount; j++) {
                    binary[i][j] = has[i][j] ? 1 : 0;
                }
            }
            Map<String, double[][]> vectors = new HashMap<>();
            vectors.put("all_note_overlap", l2(multiply(binary, idf)));
            vectors.put("group_overlap", groupVec);
            for (int t = 0; t < TIERS.length; t++) {
                double[][] m = new double[n][noteCount];
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < noteCount; j++) {
                        m[i][j] = tier[t][i][j] ? 1 : 0;
                    }
                }
                vectors.put(TIERS[t].name().toLowerCase(Locale.ROOT) + "_overlap", l2(multiply(m, idf)));
            }
            int[] distinctNotes = new int[n];
            for (int i = 0; i < n; i++) {
                for (boolean b : has[i]) {
                    distinctNotes[i] += b ? 1 : 0;
                }
            }
            fillSymmetric((i, j) -> {
                double s = config.intercept();
                for (Feature f : config.features()) {
                    double x = switch (f.name()) {
                        case "same_main_family" -> sameMainFamily(i, j) ? 1 : 0;
                        case "secondary_family_overlap" -> !sameMainFamily(i, j) && anyFamilyOverlap(i, j) ? 1 : 0;
                        case "note_count_diff" -> Math.abs(distinctNotes[i] - distinctNotes[j]);
                        default -> dot(vectors.get(f.name())[i], vectors.get(f.name())[j]);
                    };
                    s += f.weight() * x;
                }
                return s;
            });
        }
    }

    /** 향수마다 비슷한 향수 k개 (자기 자신, 설정에 따라 다른 버전 제외, 같은 브랜드 최대 brand_cap개). */
    public static List<List<Match>> topMatches(List<Item> items, Map<String, String> groupByNote,
            SimilarityConfig config, int k) {
        SimilarityCalculator calc = new SimilarityCalculator(items, groupByNote, config);
        List<List<Match>> result = new ArrayList<>(calc.n);
        for (int i = 0; i < calc.n; i++) {
            result.add(calc.topFor(i, k));
        }
        return result;
    }

    private List<Match> topFor(int i, int k) {
        List<Integer> candidates = new ArrayList<>();
        for (int j = 0; j < n; j++) {
            boolean variant = items.get(i).brand().equals(items.get(j).brand())
                    && isVariant(normalizedNames[i], normalizedNames[j]);
            if (j != i && !(config.excludeVariants() && variant)) {
                candidates.add(j);
            }
        }
        double[] row = score[i];
        candidates.sort(Comparator.<Integer>comparingDouble(j -> -row[j]).thenComparingInt(j -> j));

        List<Match> picked = new ArrayList<>();
        Map<String, Integer> perBrand = new HashMap<>();
        for (int j : candidates) {
            String brand = items.get(j).brand();
            if (perBrand.getOrDefault(brand, 0) < config.brandCap()) {
                perBrand.merge(brand, 1, Integer::sum);
                picked.add(new Match(j, row[j], overlapNotes(i, j)));
                if (picked.size() == k) {
                    break;
                }
            }
        }
        return picked;
    }

    private List<String> overlapNotes(int i, int j) {
        List<Integer> common = new ArrayList<>();
        for (int note = 0; note < noteNames.size(); note++) {
            if (has[i][note] && has[j][note]) {
                common.add(note);
            }
        }
        common.sort(Comparator.<Integer>comparingDouble(note -> -idf[note]).thenComparing(noteNames::get));
        return common.stream().map(noteNames::get).toList();
    }

    private boolean sameMainFamily(int i, int j) {
        String a = items.get(i).family();
        return a != null && a.equals(items.get(j).family());
    }

    /** 주·보조 계열 중 하나라도 겹치는지 (주 계열이 같으면 당연히 true). */
    private boolean anyFamilyOverlap(int i, int j) {
        List<String> a = families(items.get(i));
        for (String f : families(items.get(j))) {
            if (a.contains(f)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> families(Item item) {
        List<String> out = new ArrayList<>(2);
        if (item.family() != null) {
            out.add(item.family());
        }
        if (item.secondaryFamily() != null) {
            out.add(item.secondaryFamily());
        }
        return out;
    }

    /** 이름 정규화: 악센트 제거 → 영문·숫자만 → 소문자, 아포스트로피는 지우고 나머지 기호는 공백. */
    static String normalize(String name) {
        String s = Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("[^\\x00-\\x7F]", "")
                .toLowerCase(Locale.ROOT).replace("'", "");
        return s.replaceAll("[^a-z0-9]+", " ").strip();
    }

    /** 같은 브랜드에서 이름이 같거나 한쪽이 "다른 쪽 + 단어"이면 같은 향수의 다른 버전. */
    static boolean isVariant(String a, String b) {
        return a.equals(b) || a.startsWith(b + " ") || b.startsWith(a + " ");
    }

    private interface PairScore {
        double apply(int i, int j);
    }

    private void fillSymmetric(PairScore f) {
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                score[i][j] = score[j][i] = f.apply(i, j);
            }
        }
    }

    /** IDF = ln((1 + 향수 수) / (1 + 값이 있는 향수 수)) + 1 */
    private static double[] idf(boolean[][] m) {
        double[] df = new double[m.length == 0 ? 0 : m[0].length];
        for (boolean[] row : m) {
            for (int j = 0; j < row.length; j++) {
                df[j] += row[j] ? 1 : 0;
            }
        }
        return Arrays.stream(df).map(d -> Math.log((1.0 + m.length) / (1.0 + d)) + 1).toArray();
    }

    private static double[] idf(double[][] m) {
        boolean[][] present = new boolean[m.length][];
        for (int i = 0; i < m.length; i++) {
            present[i] = new boolean[m[i].length];
            for (int j = 0; j < m[i].length; j++) {
                present[i][j] = m[i][j] > 0;
            }
        }
        return idf(present);
    }

    private static double[][] multiply(double[][] m, double[] columnWeight) {
        double[][] out = new double[m.length][];
        for (int i = 0; i < m.length; i++) {
            out[i] = new double[m[i].length];
            for (int j = 0; j < m[i].length; j++) {
                out[i][j] = m[i][j] * columnWeight[j];
            }
        }
        return out;
    }

    /** 각 줄을 길이 1로 (0인 줄은 그대로 0). */
    private static double[][] l2(double[][] m) {
        double[][] out = new double[m.length][];
        for (int i = 0; i < m.length; i++) {
            double norm = Math.sqrt(dot(m[i], m[i]));
            double d = norm == 0 ? 1 : norm;
            out[i] = Arrays.stream(m[i]).map(v -> v / d).toArray();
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
