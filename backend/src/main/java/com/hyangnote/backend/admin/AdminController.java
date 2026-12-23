package com.hyangnote.backend.admin;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import com.hyangnote.backend.admin.AdminPerfumeService.RequestRow;
import com.hyangnote.backend.admin.AdminPerfumeService.Suggestion;
import com.hyangnote.backend.perfume.NoteFeelRules;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/**
 * 관리자만 (SecurityConfig가 요청마다 DB의 role을 본다). 로그인 안 했으면 401, 관리자가 아니면 403.
 * GET  /api/admin/requests              추가 요청 목록 (많이 요청된 순)
 * POST /api/admin/requests/{id}/reject  거절. 204
 * GET  /api/admin/notes                 고를 수 있는 재료
 * GET  /api/admin/suggestions?notes=로즈&notes=머스크  재료로 만든 향 느낌, 계열, 계절 제안
 * GET  /api/admin/perfumes              직접 추가한 향수
 * GET  /api/admin/perfumes/{id}         고치기 화면에 채울 값
 * POST /api/admin/perfumes              추가. PUT /api/admin/perfumes/{id} 고치기 (원래 향수면 403)
 * 저장할 수 없으면 {"text": 이유}
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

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
    public List<RequestRow> requests() {
        return service.requests();
    }

    @PostMapping("/requests/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable Long id) {
        service.reject(id);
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
    public List<PerfumeSummary> perfumes() {
        return service.added();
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
