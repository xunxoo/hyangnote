package com.hyangnote.backend.perfume;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeNote.Position;
import com.hyangnote.backend.perfume.SimilarityCalculator.Item;
import com.hyangnote.backend.perfume.SimilarityCalculator.Match;

/** 비슷한 향수를 미리 계산해 similar_perfume 테이블에 저장하고, 저장된 결과를 조회한다. */
@Service
public class SimilarPerfumeService {

    private static final Logger log = LoggerFactory.getLogger(SimilarPerfumeService.class);

    /** 가중치 파일. analysis/의 F(similarity_config.json)나 G(similarity_config_learned.json)를 복사해 둔다. */
    static final String CONFIG_PATH = "similarity/similarity_config.json";
    /** 향수마다 저장하는 추천 수 = API limit의 최댓값 */
    public static final int STORED = 20;

    /** 추천 이유에 쓰는 향 계열 이름 (Scento 계열 → 한글). 없는 계열은 원래 이름을 쓴다. */
    public static final Map<String, String> FAMILY_KO = Map.ofEntries(
            Map.entry("White Bloom", "화이트 플로럴"), Map.entry("Petal Garden", "플로럴"),
            Map.entry("Spice Route", "스파이시"), Map.entry("Orchard Fruit", "프루티"),
            Map.entry("Wood & Root", "우디"), Map.entry("Green Leaf", "그린"),
            Map.entry("Velvet Sweet", "구르망"), Map.entry("Sunlit Citrus", "시트러스"),
            Map.entry("Powder Veil", "파우더리"), Map.entry("Skin Musk", "머스크"),
            Map.entry("Salt & Mineral", "미네랄"), Map.entry("Amber & Resin", "앰버"),
            Map.entry("Smoke & Leather", "레더"), Map.entry("Oud Court", "오우드"));

    public record SimilarPerfumeResponse(Long id, String brand, String name, String family, double score,
            List<String> overlapNotes, String reason, String familyCode, String brandKo, String nameKo, Long brandId,
            List<String> notes) { // notes: 전체 노트 (목록과 같은 순서, 향수 사진용)
    }

    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;
    private final SimilarPerfumeRepository similarPerfumeRepository;
    private final JdbcTemplate jdbcTemplate;
    private final SimilarityConfig config;

    public SimilarPerfumeService(PerfumeRepository perfumeRepository, PerfumeNoteRepository perfumeNoteRepository,
            SimilarPerfumeRepository similarPerfumeRepository, JdbcTemplate jdbcTemplate) {
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
        this.similarPerfumeRepository = similarPerfumeRepository;
        this.jdbcTemplate = jdbcTemplate;
        try (InputStream in = new ClassPathResource(CONFIG_PATH).getInputStream()) {
            this.config = SimilarityConfig.read(in);   // 파일이 잘못됐으면 서버가 뜨지 않는다
        } catch (IOException e) {
            throw new UncheckedIOException(CONFIG_PATH + " 파일을 읽지 못했습니다.", e);
        }
    }

    /** 전체 향수의 추천을 다시 계산해서 테이블을 통째로 바꾸고, 저장한 줄 수를 돌려준다. */
    @Transactional
    public int recompute() {
        long start = System.nanoTime();
        List<Perfume> perfumes = perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc();
        Map<Long, Map<Position, List<String>>> notesByPerfume = new HashMap<>();
        Map<String, String> groupByNote = new HashMap<>();
        for (PerfumeNote pn : perfumeNoteRepository.findAllByOrderByIdAsc()) {
            Note note = pn.getNote();
            notesByPerfume.computeIfAbsent(pn.getPerfume().getId(), id -> new EnumMap<>(Position.class))
                    .computeIfAbsent(pn.getPosition(), p -> new ArrayList<>()).add(note.getName());
            if (note.getMaterialFamily() != null) {
                groupByNote.put(note.getName(), note.getMaterialFamily());
            }
        }
        List<Item> items = perfumes.stream().map(p -> new Item(p.getBrand().getName(), p.getName(), p.getFamily(),
                p.getSecondaryFamily(), notesByPerfume.getOrDefault(p.getId(), Map.of()))).toList();
        long loaded = System.nanoTime();

        List<List<Match>> top = SimilarityCalculator.topMatches(items, groupByNote, config, STORED);
        long computed = System.nanoTime();

        List<Object[]> rows = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            for (int r = 0; r < top.get(i).size(); r++) {
                Match m = top.get(i).get(r);
                rows.add(new Object[] { perfumes.get(i).getId(), perfumes.get(m.index()).getId(), r + 1, m.score(),
                        String.join(";", m.overlapNotes()) });
            }
        }
        // 엔티티로 약 1만 줄을 하나씩 넣으면 느려서 JDBC로 한꺼번에 넣는다 (같은 트랜잭션이라 실패하면 예전 결과가 남는다)
        jdbcTemplate.update("delete from similar_perfume");
        jdbcTemplate.batchUpdate("insert into similar_perfume (perfume_id, similar_perfume_id, rank_no, score,"
                + " overlap_notes) values (?, ?, ?, ?, ?)", rows);
        long saved = System.nanoTime();

        log.info("비슷한 향수 계산 완료 (방식 {}): 향수 {}개, 저장 {}줄 / 읽기 {}ms, 계산 {}ms, 저장 {}ms, 합계 {}ms",
                config.method(), perfumes.size(), rows.size(), ms(start, loaded), ms(loaded, computed),
                ms(computed, saved), ms(start, saved));
        return rows.size();
    }

    @Transactional(readOnly = true)
    public List<SimilarPerfumeResponse> findSimilar(Long perfumeId, int limit) {
        Perfume perfume = perfumeRepository.findById(perfumeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "향수를 찾을 수 없습니다: " + perfumeId));
        List<SimilarPerfume> similar = similarPerfumeRepository.findByPerfumeIdOrderByRankAsc(perfumeId, Limit.of(limit));
        // 비슷한 향수들의 노트를 쿼리 한 번으로
        Map<Long, List<PerfumeNote>> notesById = perfumeNoteRepository
                .findByPerfumeIdInOrderByIdAsc(similar.stream().map(sp -> sp.getSimilar().getId()).toList()).stream()
                .collect(Collectors.groupingBy(pn -> pn.getPerfume().getId()));
        return similar.stream()
                .map(sp -> {
                    Perfume s = sp.getSimilar();
                    List<String> overlap = sp.getOverlapNotes().isEmpty() ? List.of()
                            : List.of(sp.getOverlapNotes().split(";"));
                    return new SimilarPerfumeResponse(s.getId(), s.getBrand().getName(), s.getName(),
                            familyKo(s.getFamily()), sp.getScore(), overlap,
                            reason(overlap, perfume.getFamily(), s.getFamily()), s.getFamily(),
                            s.getBrand().getNameKo(), s.getNameKo(), s.getBrand().getId(),
                            PerfumeService.noteNames(notesById.getOrDefault(s.getId(), List.of())));
                }).toList();
    }

    /** 예: "로즈·바닐라·머스크가 겹치고 같은 우디 계열이에요". 겹치는 노트는 드문 것부터 3개까지. */
    static String reason(List<String> overlapNotes, String family, String otherFamily) {
        boolean sameFamily = family != null && family.equals(otherFamily);
        if (overlapNotes.isEmpty()) {
            return sameFamily ? "같은 " + familyKo(family) + " 계열이에요" : "비슷한 종류의 노트를 써요";
        }
        String notes = String.join("·", overlapNotes.subList(0, Math.min(3, overlapNotes.size())));
        String subject = notes + subjectParticle(notes);
        return sameFamily ? subject + " 겹치고 같은 " + familyKo(family) + " 계열이에요" : subject + " 겹쳐요";
    }

    /** 마지막 글자에 받침이 있으면 "이", 없으면 "가" (한글이 아니면 "가"). */
    static String subjectParticle(String word) {
        char last = word.charAt(word.length() - 1);
        boolean hangul = last >= '가' && last <= '힣';
        return hangul && (last - '가') % 28 != 0 ? "이" : "가";
    }

    static String familyKo(String family) {
        return family == null ? null : FAMILY_KO.getOrDefault(family, family);
    }

    private static long ms(long from, long to) {
        return (to - from) / 1_000_000;
    }
}
