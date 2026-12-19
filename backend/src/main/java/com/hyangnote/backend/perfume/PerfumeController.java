package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeService.PageResponse;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/**
 * GET /api/perfumes      향수 목록 (?page=0&size=20&q=검색어&family=계열&season=계절&brand=브랜드id&sort=popular)
 * GET /api/perfumes/{id} 향수 상세 (노트 포함). 없는 id면 404.
 */
@RestController
@RequestMapping("/api/perfumes")
public class PerfumeController {

    private final PerfumeService perfumeService;

    public PerfumeController(PerfumeService perfumeService) {
        this.perfumeService = perfumeService;
    }

    static final int MAX_SIZE = 100;

    @GetMapping
    public PageResponse<PerfumeSummary> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) String family, @RequestParam(required = false) String season,
            @RequestParam(required = false) Long brand,
            @RequestParam(defaultValue = "id") String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (!sort.equals("id") && !sort.equals("popular")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sort는 id 또는 popular만 됩니다: " + sort);
        }
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page는 0 이상, size는 1~" + MAX_SIZE + " 사이여야 합니다.");
        }
        return perfumeService.search(q, family, season, brand, sort.equals("popular"), page, size);
    }

    @GetMapping("/{id}")
    public PerfumeDetail detail(@PathVariable Long id) {
        return perfumeService.findById(id);
    }
}
