package com.hyangnote.backend.perfume;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeNote.Position;

@Service
@Transactional(readOnly = true)
public class PerfumeService {

    /** 목록용: 노트 없이 기본 정보만. family는 한글, familyCode는 Scento 원래 이름(필터·색 카드용). */
    public record PerfumeSummary(Long id, String brand, String name, String concentration, Integer releaseYear,
            String family, String familyCode) {
        static PerfumeSummary from(Perfume p) {
            return new PerfumeSummary(p.getId(), p.getBrand().getName(), p.getName(), p.getConcentration(),
                    p.getReleaseYear(), SimilarPerfumeService.familyKo(p.getFamily()), p.getFamily());
        }
    }

    /** 페이지 결과. page는 0부터. */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    }

    /**
     * 상세용: 탑/미들/베이스 노트와 향 정보 포함.
     * family, secondaryFamily는 한글 계열 이름. character, seasons, timesOfDay, description은 Scento 원문(영어).
     */
    public record PerfumeDetail(Long id, String brand, String name, String concentration, Integer releaseYear,
            String sourceUrl, Notes notes, String family, String secondaryFamily, List<String> character,
            List<String> seasons, List<String> timesOfDay, String description, String familyCode) {
    }

    /** unstaged: 공식 정보에 단계 구분이 없는 노트. */
    public record Notes(List<String> top, List<String> middle, List<String> base, List<String> unstaged) {
    }

    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;

    public PerfumeService(PerfumeRepository perfumeRepository, PerfumeNoteRepository perfumeNoteRepository) {
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
    }

    /**
     * 목록 검색. 조건은 값이 있을 때만 건다.
     * 정렬: popular면 Scento 인기 순위(popularity_rank) 순, 순위 없는 향수는 뒤에서 id 순. 아니면 id 순(= CSV 순서).
     * @param q 이름 또는 브랜드에 들어간 글자 (대소문자 무시)
     * @param family 주 계열 (Scento 원래 이름, 예: Wood & Root)
     * @param season 계절 (spring, summer, autumn, winter)
     */
    public PageResponse<PerfumeSummary> search(String q, String family, String season, boolean popular, int page,
            int size) {
        Specification<Perfume> spec = Specification.unrestricted();
        if (q != null && !q.isBlank()) {
            String pattern = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern, '\\'),
                    cb.like(cb.lower(root.join("brand").get("name")), pattern, '\\')));
        }
        if (family != null && !family.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("family"), family.trim()));
        }
        if (season != null && !season.isBlank()) {
            // seasons는 "spring;autumn" 형태. 앞뒤에 ';'를 붙여 단어 단위로 찾는다.
            String pattern = "%;" + escapeLike(season.trim().toLowerCase(Locale.ROOT)) + ";%";
            spec = spec.and((root, query, cb) -> cb.like(
                    cb.concat(cb.concat(";", root.get("seasons")), ";"), pattern, '\\'));
        }
        Sort sort = popular ? Sort.by(Sort.Order.asc("popularityRank").nullsLast(), Sort.Order.asc("id")) : Sort.by("id");
        Page<Perfume> result = perfumeRepository.findAll(spec, PageRequest.of(page, size, sort));
        return new PageResponse<>(result.getContent().stream().map(PerfumeSummary::from).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /** LIKE의 특수문자(%, _, \)를 글자 그대로 찾도록 바꾼다. */
    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public PerfumeDetail findById(Long id) {
        Perfume p = perfumeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "향수를 찾을 수 없습니다: " + id));
        List<String> top = new ArrayList<>();
        List<String> middle = new ArrayList<>();
        List<String> base = new ArrayList<>();
        List<String> unstaged = new ArrayList<>();
        for (PerfumeNote pn : perfumeNoteRepository.findByPerfumeIdOrderByIdAsc(id)) {
            String noteName = pn.getNote().getName();
            switch (pn.getPosition()) {
                case TOP -> top.add(noteName);
                case MIDDLE -> middle.add(noteName);
                case BASE -> base.add(noteName);
                case UNSTAGED -> unstaged.add(noteName);
            }
        }
        return new PerfumeDetail(p.getId(), p.getBrand().getName(), p.getName(), p.getConcentration(),
                p.getReleaseYear(), p.getSourceUrl(), new Notes(top, middle, base, unstaged),
                SimilarPerfumeService.familyKo(p.getFamily()), SimilarPerfumeService.familyKo(p.getSecondaryFamily()),
                splitList(p.getCharacter()), splitList(p.getSeasons()), splitList(p.getTimesOfDay()),
                p.getDescription(), p.getFamily());
    }

    /** DB에 ';'로 이어 붙여 저장한 목록 값을 나눈다. 없으면 빈 목록. */
    private static List<String> splitList(String joined) {
        return joined == null ? List.of() : List.of(joined.split(";"));
    }
}
