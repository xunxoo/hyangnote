package com.hyangnote.backend.perfume;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.SimilarPerfumeService.SimilarPerfumeResponse;

/** GET /api/perfumes/{id}/similar?limit=10  비슷한 향수 (limit 1~20, 기본 10). 없는 향수면 404. */
@RestController
public class SimilarPerfumeController {

    private final SimilarPerfumeService similarPerfumeService;

    public SimilarPerfumeController(SimilarPerfumeService similarPerfumeService) {
        this.similarPerfumeService = similarPerfumeService;
    }

    @GetMapping("/api/perfumes/{id}/similar")
    public List<SimilarPerfumeResponse> similar(@PathVariable Long id, @RequestParam(defaultValue = "10") int limit) {
        if (limit < 1 || limit > SimilarPerfumeService.STORED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "limit은 1~" + SimilarPerfumeService.STORED + " 사이여야 합니다: " + limit);
        }
        return similarPerfumeService.findSimilar(id, limit);
    }
}
