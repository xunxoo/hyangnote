package com.hyangnote.backend.admin;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.admin.AdminPerfumeService.PerfumeForm;
import com.hyangnote.backend.admin.AdminPerfumeService.PerfumeRow;
import com.hyangnote.backend.admin.AdminPerfumeService.RequestRow;
import com.hyangnote.backend.admin.AdminPerfumeService.Suggestion;
import com.hyangnote.backend.perfume.NoteFeelRules;
import com.hyangnote.backend.perfume.PerfumeService.PageResponse;

/**
 * 관리자만 (SecurityConfig가 요청마다 DB의 role을 본다). 로그인 안 했으면 401, 관리자가 아니면 403.
 * GET  /api/admin/requests?rejected=    추가 요청 목록 (많이 요청된 순). rejected=true면 거절한 것만
 * POST /api/admin/requests/{id}/reject  거절. /restore는 거절 되돌리기. 204
 * GET  /api/admin/notes                 고를 수 있는 재료
 * GET  /api/admin/suggestions?notes=로즈&notes=머스크  재료로 만든 향 느낌, 계열, 계절, 시간대 제안
 * GET  /api/admin/perfumes?q=&page=0    모든 향수 (찜 수, 먼저 추천 포함)
 * GET  /api/admin/perfumes/{id}         고치기 화면에 채울 값
 * POST /api/admin/perfumes              추가. PUT /api/admin/perfumes/{id} 고치기. DELETE 삭제 (되돌릴 수 없음)
 * 저장할 수 없으면 {"text": 이유}
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final int PAGE_SIZE = 20;

    public record ErrorResponse(String text) {
    }

    public record CreatedResponse(Long id) {
    }

    private final AdminPerfumeService service;
    private final NoteFeelRules rules;

    public AdminController(AdminPerfumeService service, NoteFeelRules rules) {
        this.service = service;
        this.rules = rules;
    }

    @GetMapping("/requests")
    public List<RequestRow> requests(@RequestParam(defaultValue = "false") boolean rejected) {
        return service.requests(rejected);
    }

    @PostMapping("/requests/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable Long id) {
        service.changeRejected(id, true);
    }

    @PostMapping("/requests/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restore(@PathVariable Long id) {
        service.changeRejected(id, false);
    }

    @GetMapping("/notes")
    public List<NoteFeelRules.Rule> notes() {
        return rules.all();
    }

    @GetMapping("/suggestions")
    public Suggestion suggest(@RequestParam List<String> notes) {
        return service.suggest(notes);
    }

    @GetMapping("/perfumes")
    public PageResponse<PerfumeRow> perfumes(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page는 0 이상이어야 해요.");
        }
        return service.perfumes(q, page, PAGE_SIZE);
    }

    @GetMapping("/perfumes/{id}")
    public PerfumeForm perfume(@PathVariable Long id) {
        return service.form(id);
    }

    @PostMapping("/perfumes")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedResponse create(@RequestBody PerfumeForm form) {
        return new CreatedResponse(service.create(form));
    }

    @PutMapping("/perfumes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable Long id, @RequestBody PerfumeForm form) {
        service.update(id, form);
    }

    @DeleteMapping("/perfumes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handle(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(e.getReason()));
    }

    /** 저장을 동시에 두 번 눌렀을 때 (V7의 uk_perfume_brand_name_concentration) */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handle(DataIntegrityViolationException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse("이미 저장된 향수예요. 목록을 확인해 주세요."));
    }
}
