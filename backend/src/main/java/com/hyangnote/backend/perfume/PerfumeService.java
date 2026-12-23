package com.hyangnote.backend.perfume;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;

import org.springframework.data.jpa.domain.Specification;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;


@Service
@Transactional(readOnly = true)
public class PerfumeService {

    /**
     * 목록용: 기본 정보와 노트. family는 한글, familyCode는 Scento 원래 이름(필터·색 점용).
     * brandKo, nameKo는 한글 이름 (없으면 null). notes는 전체 노트. feel은 향 느낌 앞의 두 개로 만든 한 줄 (없으면 null).
     */
    public record PerfumeSummary(Long id, String brand, String name, String concentration, Integer releaseYear,
            String family, String familyCode, String brandKo, String nameKo, Long brandId, List<String> notes, String feel) {
        /** notes는 noteNames()로 정렬한 노트 이름. */
        public static PerfumeSummary from(Perfume p, List<String> notes) {
            return new PerfumeSummary(p.getId(), p.getBrand().getName(), p.getName(), p.getConcentration(),
                    p.getReleaseYear(), SimilarPerfumeService.familyKo(p.getFamily()), p.getFamily(),
                    p.getBrand().getNameKo(), p.getNameKo(), p.getBrand().getId(), notes,
                    ScentWords.feelLine(splitList(p.getCharacter())));
        }
    }

    /**
     * 노트 이름: 탑 → 미들 → 베이스 → 단계 없음 순 (같은 이름은 한 번만). 앞 3개가 대표 노트다.
     * notes는 CSV 순서(id 순)여야 한다. 정렬이 안정적이라 같은 단계 안에서는 그 순서를 지킨다.
     */
    public static List<String> noteNames(List<PerfumeNote> notes) {
        return notes.stream()
                .sorted(Comparator.comparing(PerfumeNote::getPosition))
                .map(pn -> pn.getNote().getName())
                .distinct()
                .toList();
    }

    /** 페이지 결과. page는 0부터. popular: 이 페이지의 향수가 모두 찜이 충분히 모였는지 (PerfumeOrder.popular) */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages, boolean popular) {
    }

    /**
     * 상세용: 탑/미들/베이스 노트와 향 정보 포함.
     * family, secondaryFamily는 한글 계열 이름. character, seasons, timesOfDay, description은 Scento 원문(영어).
     * officialUrl은 공식 사이트의 향수 주소, 없으면 브랜드 주소, 둘 다 없으면 null.
     */
    public record PerfumeDetail(Long id, String brand, String name, String concentration, Integer releaseYear,
            String sourceUrl, Notes notes, String family, String secondaryFamily, List<String> character,
            List<String> seasons, List<String> timesOfDay, String description, String familyCode,
            String brandKo, String nameKo, Long brandId, Perfume.Gender gender, String officialUrl) {
    }

    /** unstaged: 공식 정보에 단계 구분이 없는 노트. */
    public record Notes(List<String> top, List<String> middle, List<String> base, List<String> unstaged) {
    }

    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;
    private final BrandRepository brandRepository;
    private final PerfumeOrder perfumeOrder;

    public PerfumeService(PerfumeRepository perfumeRepository, PerfumeNoteRepository perfumeNoteRepository,
            BrandRepository brandRepository, PerfumeOrder perfumeOrder) {
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
        this.brandRepository = brandRepository;
        this.perfumeOrder = perfumeOrder;
    }

    /**
     * 향수 많은 순, 같으면 한글 이름(없으면 영어 이름) 가나다순.
     * DB 정렬(en_US)은 한글 순서가 엉켜서 Java Collator(한국어)로 정렬한다.
     */
    public List<BrandSummary> brands() {
        Collator korean = Collator.getInstance(Locale.KOREAN);
        return brandRepository.findAllSummaries().stream()
                .sorted(Comparator.comparing(BrandSummary::perfumeCount, Comparator.reverseOrder())
                        .thenComparing(b -> b.nameKo() != null ? b.nameKo() : b.name(), korean))
                .toList();
    }

    public BrandSummary brand(Long id) {
        return brandRepository.findSummaryById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "브랜드를 찾을 수 없습니다: " + id));
    }

    /**
     * 목록 검색. 조건은 값이 있을 때만 건다. 순서는 PerfumeOrder.
     * @param q 이름 또는 브랜드에 들어간 글자 (대소문자 무시)
     * @param family 주 계열 (Scento 원래 이름, 예: Wood & Root)
     * @param season 계절 (spring, summer, autumn, winter)
     * @param brandId 브랜드 id
     * @param gender 성별. 이 값인 향수만 (여성용에 공용을 더하지 않는다)
     */
    public PageResponse<PerfumeSummary> search(String q, String family, String season, Long brandId,
            Perfume.Gender gender, int page, int size) {
        Specification<Perfume> spec = Specification.unrestricted();
        if (q != null && !q.isBlank()) {
            // 영어·한글 이름 모두에서, 대소문자와 띄어쓰기를 무시하고 찾는다 (르라보 = 르 라보, santal33 = Santal 33)
            String pattern = "%" + escapeLike(q.replaceAll("\\s+", "").toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> {
                Join<Perfume, Brand> brand = root.join("brand");
                return cb.or(
                        cb.like(squash(cb, root.get("name")), pattern, '\\'),
                        cb.like(squash(cb, root.get("nameKo")), pattern, '\\'),
                        cb.like(squash(cb, brand.get("name")), pattern, '\\'),
                        cb.like(squash(cb, brand.get("nameKo")), pattern, '\\'));
            });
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
        if (brandId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("brand").get("id"), brandId));
        }
        if (gender != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("gender"), gender));
        }
        // shortcut: 조건에 맞는 향수를 모두 읽어 메모리에서 줄 세운다. 향수가 수천 개로 늘면 DB에서 정렬한다
        Map<Long, Perfume> found = perfumeRepository.findAll(spec).stream().collect(Collectors.toMap(Perfume::getId, p -> p));
        List<PerfumeOrder.Row> order = perfumeOrder.now().stream().filter(r -> found.containsKey(r.id())).toList();
        List<PerfumeOrder.Row> rows = order.stream().skip((long) page * size).limit(size).toList();
        // 한 페이지 향수들의 노트를 쿼리 한 번으로 가져온다
        Map<Long, List<PerfumeNote>> notesById = perfumeNoteRepository
                .findByPerfumeIdInOrderByIdAsc(rows.stream().map(PerfumeOrder.Row::id).toList()).stream()
                .collect(Collectors.groupingBy(pn -> pn.getPerfume().getId()));
        return new PageResponse<>(rows.stream().map(r -> found.get(r.id()))
                .map(p -> PerfumeSummary.from(p, noteNames(notesById.getOrDefault(p.getId(), List.of())))).toList(),
                page, size, order.size(), (order.size() + size - 1) / size,
                !rows.isEmpty() && rows.stream().allMatch(perfumeOrder::popular));
    }

    /** 공백을 빼고 소문자로: lower(replace(값, ' ', '')) */
    private static Expression<String> squash(CriteriaBuilder cb, Expression<String> value) {
        return cb.lower(cb.function("replace", String.class, value, cb.literal(" "), cb.literal("")));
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
                p.getDescription(), p.getFamily(), p.getBrand().getNameKo(), p.getNameKo(), p.getBrand().getId(), p.getGender(),
                p.getOfficialUrl() != null ? p.getOfficialUrl() : p.getBrand().getOfficialUrl());
    }

    /** DB에 ';'로 이어 붙여 저장한 목록 값을 나눈다. 없으면 빈 목록. */
    private static List<String> splitList(String joined) {
        return joined == null ? List.of() : List.of(joined.split(";"));
    }
}
