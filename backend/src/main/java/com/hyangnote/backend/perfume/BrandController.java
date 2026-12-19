package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/brands      브랜드 목록 (한글·영어 이름, 향수 개수)
 * GET /api/brands/{id} 브랜드 하나. 없는 id면 404.
 */
@RestController
@RequestMapping("/api/brands")
public class BrandController {

    private final PerfumeService perfumeService;

    public BrandController(PerfumeService perfumeService) {
        this.perfumeService = perfumeService;
    }

    @GetMapping
    public List<BrandSummary> list() {
        return perfumeService.brands();
    }

    @GetMapping("/{id}")
    public BrandSummary detail(@PathVariable Long id) {
        return perfumeService.brand(id);
    }
}
