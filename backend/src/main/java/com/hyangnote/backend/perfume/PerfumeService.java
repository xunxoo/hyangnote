package com.hyangnote.backend.perfume;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeNote.Position;

@Service
@Transactional(readOnly = true)
public class PerfumeService {

    /** 목록용: 노트 없이 기본 정보만. */
    public record PerfumeSummary(Long id, String brand, String name, String concentration, Integer releaseYear) {
        static PerfumeSummary from(Perfume p) {
            return new PerfumeSummary(p.getId(), p.getBrand().getName(), p.getName(), p.getConcentration(),
                    p.getReleaseYear());
        }
    }

    /**
     * 상세용: 탑/미들/베이스 노트와 향 정보 포함.
     * family, secondaryFamily는 한글 계열 이름. character, seasons, timesOfDay, description은 Scento 원문(영어).
     */
    public record PerfumeDetail(Long id, String brand, String name, String concentration, Integer releaseYear,
            String sourceUrl, Notes notes, String family, String secondaryFamily, List<String> character,
            List<String> seasons, List<String> timesOfDay, String description) {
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

    // shortcut: 페이지 나누기 없이 전부 돌려준다. 향수가 수백 개를 넘으면 Pageable로 바꾼다.
    public List<PerfumeSummary> findAll() {
        return perfumeRepository.findAllByOrderByIdAsc().stream().map(PerfumeSummary::from).toList();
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
                p.getDescription());
    }

    /** DB에 ';'로 이어 붙여 저장한 목록 값을 나눈다. 없으면 빈 목록. */
    private static List<String> splitList(String joined) {
        return joined == null ? List.of() : List.of(joined.split(";"));
    }
}
