package com.hyangnote.backend.consult;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.springframework.core.io.ClassPathResource;

import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;

/**
 * 향 상담만 쓰는 향수 데이터 (다른 화면은 쓰지 않는다).
 * <ul>
 * <li>data/perfume_contains.csv: "들어 있는 향". 기존 태그에 노트로 찾은 약한 향까지 더한 것. 싫은 향을 뺄 때 쓴다 (analysis/retag/contains.py)</li>
 * <li>data/consult_pool.csv: 향수마다 먼저 추천 표시(국내 인기 목록), 브랜드가 정한 성별, 직접 고친 주된 향
 * (analysis/retag/consult_pool.py)</li>
 * </ul>
 */
final class ConsultData {

    static final String CONTAINS = "data/perfume_contains.csv";
    static final String POOL = "data/consult_pool.csv";

    private ConsultData() {
    }

    static String key(String brand, String name, String concentration) {
        return brand + "\t" + name + "\t" + concentration;
    }

    /** 브랜드 + 이름 + 농도 → 들어 있는 향 */
    static Map<String, Set<String>> contains() {
        Map<String, Set<String>> out = new HashMap<>();
        read(CONTAINS, c -> out.put(key(c.get(0), c.get(1), c.get(2)), c.get(3).isEmpty() ? Set.of() : Set.of(c.get(3).split(";"))));
        return out;
    }

    /** 향수 하나: 성별(공용이거나 확신이 낮으면 NONE), 먼저 추천, 직접 고친 주된 향(없으면 빈 집합) */
    record PoolEntry(Target gender, boolean priority, Set<String> mainFeels) {
        /** 파일에 없는 향수 (나중에 더한 것): 공용, 먼저 추천 아님 */
        static final PoolEntry NONE = new PoolEntry(Target.NONE, false, Set.of());
    }

    /** 브랜드 + 이름 + 농도 → PoolEntry */
    static Map<String, PoolEntry> pool(String path) {
        Map<String, PoolEntry> out = new HashMap<>();
        // 열: brand, name, concentration, reason, priority, gender, confidence, basis, main_feels
        read(path, c -> {
            Target gender = switch (c.get(5)) {
                case "male" -> Target.MALE;
                case "female" -> Target.FEMALE;
                case "unisex" -> Target.NONE;
                default -> throw new IllegalStateException(path + "의 성별 값이 잘못됐습니다: " + c.get(5));
            };
            if (!c.get(6).equals("high")) {
                gender = Target.NONE;   // 확신이 낮으면 공용처럼 다뤄 추천에서 빼지 않는다
            }
            out.put(key(c.get(0), c.get(1), c.get(2)), new PoolEntry(gender, c.get(4).equals("1"),
                    c.get(8).isEmpty() ? Set.of() : Set.of(c.get(8).split(";"))));
        });
        return out;
    }

    private static void read(String path, Consumer<List<String>> row) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new ClassPathResource(path).getInputStream(),
                StandardCharsets.UTF_8))) {
            br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).forEach(row);
        } catch (IOException e) {
            throw new UncheckedIOException(path + " 파일을 읽지 못했습니다.", e);
        }
    }
}
