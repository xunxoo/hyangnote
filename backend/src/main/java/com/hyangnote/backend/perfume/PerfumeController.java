package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/**
 * GET /api/perfumes      향수 목록
 * GET /api/perfumes/{id} 향수 상세 (노트 포함). 없는 id면 404.
 */
@RestController
@RequestMapping("/api/perfumes")
public class PerfumeController {

    private final PerfumeService perfumeService;

    public PerfumeController(PerfumeService perfumeService) {
        this.perfumeService = perfumeService;
    }

    @GetMapping
    public List<PerfumeSummary> list() {
        return perfumeService.findAll();
    }

    @GetMapping("/{id}")
    public PerfumeDetail detail(@PathVariable Long id) {
        return perfumeService.findById(id);
    }
}
