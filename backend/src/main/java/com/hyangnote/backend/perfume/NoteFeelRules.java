package com.hyangnote.backend.perfume;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 재료마다 묶음과 향 느낌을 정한 규칙표. analysis/retag/note_feel_rules.csv의 복사본 (테스트가 원본과 같은지 확인한다). */
@Component
public class NoteFeelRules {

    static final String PATH = "data/note_feel_rules.csv";
    private static final int MAIN_FEELS = 4;

    public record Rule(String name, String english, String materialFamily, List<String> feels) {
    }

    private final Map<String, Rule> rules = new LinkedHashMap<>();

    public NoteFeelRules() {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new ClassPathResource(PATH).getInputStream(),
                StandardCharsets.UTF_8))) {
            // 열: korean, english, material_family, feels, source
            br.lines().skip(1).filter(l -> !l.isBlank()).map(PerfumeCsvLoader::splitCsvLine).forEach(
                    c -> rules.put(c.get(0), new Rule(c.get(0), c.get(1), c.get(2), List.of(c.get(3).split(";")))));
        } catch (IOException e) {
            throw new UncheckedIOException(PATH + " 파일을 읽지 못했습니다.", e);
        }
    }

    public List<Rule> all() {
        return List.copyOf(rules.values());
    }

    /** 규칙표에 없는 재료면 null */
    public Rule find(String note) {
        return rules.get(note);
    }

    /** 재료들의 향 느낌 전부 */
    public Set<String> feels(List<String> notes) {
        Set<String> out = new LinkedHashSet<>();
        notes.forEach(n -> out.addAll(rules.get(n).feels()));
        return out;
    }

    /** 주된 향 느낌 제안. analysis/retag/retag.py와 같은 점수: 재료의 첫 느낌 1점, 나머지 0.5점, 같으면 먼저 나온 것. 네 개까지. */
    public List<String> mainFeels(List<String> notes) {
        Map<String, Double> score = new LinkedHashMap<>();
        for (String note : notes) {
            List<String> feels = rules.get(note).feels();
            for (int i = 0; i < feels.size(); i++) {
                score.merge(feels.get(i), i == 0 ? 1 : 0.5, Double::sum);
            }
        }
        return score.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(MAIN_FEELS).map(Map.Entry::getKey).toList();
    }
}
