package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.StringReader;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.PostgresTestContainer;

import com.hyangnote.backend.perfume.PerfumeService.PageResponse;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;

/** 테스트용 PostgreSQL(Testcontainers)에서 목록 검색(검색어, 계열, 계절, 페이지)을 확인한다. 향수 데이터는 테스트용 가짜 값. */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import(PerfumeService.class)
class PerfumeSearchTest {

    static final String CSV = """
            brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,family,secondary_family,character,seasons,times_of_day,description,popularity_rank,brand_ko,name_ko
            Le Test,Santal Alpha,EDP,,로즈,,,,,Wood & Root,,,autumn;winter,,,5,르 테스트,상탈 알파
            Other House,Beta,EDP,,로즈,,,,,Wood & Root,,,spring;summer,,,,아더 하우스,베타
            Santal Works,Gamma,EDT,,레몬,,,,,Sunlit Citrus,,,summer,,,1,,
            Other House,Delta 100%,EDP,,레몬,,,,,Sunlit Citrus,,,spring,,,모름,아더 하우스,
            Other House,Epsilon_X,EDP,,레몬,,,,,,,,,,,,아더 하우스,
            """;

    @Autowired PerfumeService service;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;

    @BeforeEach
    void setUp() throws Exception {
        new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository, perfumeNoteRepository)
                .load(new StringReader(CSV));
    }

    private List<String> names(PageResponse<PerfumeSummary> page) {
        return page.content().stream().map(PerfumeSummary::name).toList();
    }

    @Test
    void 조건이_없으면_전체를_CSV_순서로_돌려준다() {
        PageResponse<PerfumeSummary> page = service.search(null, null, null, null, false, 0, 20);
        assertThat(names(page)).containsExactly("Santal Alpha", "Beta", "Gamma", "Delta 100%", "Epsilon_X");
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.content().get(0).family()).isEqualTo("우디");
        assertThat(page.content().get(0).familyCode()).isEqualTo("Wood & Root");
    }

    @Test
    void 목록의_노트는_탑_미들_베이스_순서이고_같은_노트는_한_번만_넣는다() throws Exception {
        new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository, perfumeNoteRepository).load(new StringReader("""
                brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,family,secondary_family,character,seasons,times_of_day,description,popularity_rank,brand_ko,name_ko
                Note House,Many Notes,EDP,,베르가못;레몬,장미;재스민,머스크,,,,,,,,,,,
                Note House,Same Note,EDP,,바닐라,,바닐라;앰버,,,,,,,,,,,
                Note House,Unstaged,EDP,,,,,우드;가죽,,,,,,,,,,
                """));

        List<PerfumeSummary> found = service.search("Note House", null, null, null, false, 0, 20).content();

        // 탑 → 미들 → 베이스, 각 단계 안에서는 CSV에 적힌 순서. 탑과 베이스에 같은 노트가 있으면 한 번만. 단계 없는 노트도 그대로
        assertThat(found).extracting(PerfumeSummary::notes).containsExactly(
                List.of("베르가못", "레몬", "장미", "재스민", "머스크"),
                List.of("바닐라", "앰버"),
                List.of("우드", "가죽"));
        // 원래 데이터(노트 하나)도 그대로
        assertThat(service.search("Santal Alpha", null, null, null, false, 0, 20).content().get(0).notes())
                .containsExactly("로즈");
    }

    @Test
    void 검색어는_이름과_브랜드에서_대소문자_없이_찾는다() {
        // "santal": 이름(Santal Alpha)과 브랜드(Santal Works) 둘 다
        assertThat(names(service.search("SANTAL", null, null, null, false, 0, 20))).containsExactly("Santal Alpha", "Gamma");
        assertThat(names(service.search("  other  ", null, null, null, false, 0, 20))).containsExactly("Beta", "Delta 100%", "Epsilon_X");
    }

    @Test
    void 한글_이름과_한글_브랜드로도_찾고_목록에_한글_이름이_나온다() {
        assertThat(names(service.search("상탈", null, null, null, false, 0, 20))).containsExactly("Santal Alpha");
        assertThat(names(service.search("아더 하우스", null, null, null, false, 0, 20))).containsExactly("Beta", "Delta 100%", "Epsilon_X");
        PerfumeSummary first = service.search("상탈", null, null, null, false, 0, 20).content().get(0);
        assertThat(first.nameKo()).isEqualTo("상탈 알파");
        assertThat(first.brandKo()).isEqualTo("르 테스트");
    }

    @Test
    void 띄어쓰기가_달라도_찾는다() {
        assertThat(names(service.search("르테스트", null, null, null, false, 0, 20))).containsExactly("Santal Alpha"); // 저장: 르 테스트
        assertThat(names(service.search("상 탈알파", null, null, null, false, 0, 20))).containsExactly("Santal Alpha");
        assertThat(names(service.search("santalalpha", null, null, null, false, 0, 20))).containsExactly("Santal Alpha");
    }

    @Test
    void 검색어의_퍼센트와_밑줄은_글자_그대로_찾는다() {
        assertThat(names(service.search("%", null, null, null, false, 0, 20))).containsExactly("Delta 100%");
        assertThat(names(service.search("_", null, null, null, false, 0, 20))).containsExactly("Epsilon_X");
    }

    @Test
    void 계열과_계절로_거르고_함께_쓸_수_있다() {
        assertThat(names(service.search(null, "Wood & Root", null, null, false, 0, 20))).containsExactly("Santal Alpha", "Beta");
        assertThat(names(service.search(null, null, "summer", null, false, 0, 20))).containsExactly("Beta", "Gamma");
        assertThat(names(service.search(null, "Sunlit Citrus", "spring", null, false, 0, 20))).containsExactly("Delta 100%");
        assertThat(names(service.search("other", "Wood & Root", "spring", null, false, 0, 20))).containsExactly("Beta");
    }

    @Test
    void 계절은_단어_단위로만_찾는다() {
        assertThat(names(service.search(null, null, "sum", null, false, 0, 20))).isEmpty();
    }

    @Test
    void 인기순은_순위가_있는_향수부터_순위대로_순위가_없으면_뒤에서_CSV_순서() {
        // Delta의 순위 "모름"은 숫자가 아니라 순위 없음으로 저장된다
        assertThat(names(service.search(null, null, null, null, true, 0, 20)))
                .containsExactly("Gamma", "Santal Alpha", "Beta", "Delta 100%", "Epsilon_X");
        assertThat(names(service.search(null, "Wood & Root", null, null, true, 0, 20))).containsExactly("Santal Alpha", "Beta");
        assertThat(names(service.search(null, null, null, null, true, 0, 1))).containsExactly("Gamma");
    }

    @Test
    void 페이지를_나눠서_돌려준다() {
        PageResponse<PerfumeSummary> second = service.search(null, null, null, null, false, 1, 2);
        assertThat(names(second)).containsExactly("Gamma", "Delta 100%");
        assertThat(second.page()).isEqualTo(1);
        assertThat(second.size()).isEqualTo(2);
        assertThat(second.totalElements()).isEqualTo(5);
        assertThat(second.totalPages()).isEqualTo(3);
        assertThat(service.search(null, null, null, null, false, 9, 2).content()).isEmpty();
    }

    private Long brandId(String name) {
        return brandRepository.findByName(name).orElseThrow().getId();
    }

    @Test
    void 브랜드로_거르고_다른_조건과_함께_쓸_수_있다() {
        Long other = brandId("Other House");
        assertThat(names(service.search(null, null, null, other, false, 0, 20))).containsExactly("Beta", "Delta 100%", "Epsilon_X");
        assertThat(names(service.search(null, "Sunlit Citrus", null, other, false, 0, 20))).containsExactly("Delta 100%");
        assertThat(names(service.search("santal", null, null, other, false, 0, 20))).isEmpty();
        assertThat(service.search(null, null, null, other, false, 0, 20).content().get(0).brandId()).isEqualTo(other);
        assertThat(service.search(null, null, null, 999_999L, false, 0, 20).content()).isEmpty();
    }

    @Test
    void 브랜드_목록은_향수_많은_순이고_같으면_한글_이름_없으면_영어_이름_순() {
        // 아더 하우스(3개) 먼저, 1개끼리는 Santal Works(영어) < 르 테스트
        assertThat(service.brands()).containsExactly(
                new BrandSummary(brandId("Other House"), "Other House", "아더 하우스", 3L),
                new BrandSummary(brandId("Santal Works"), "Santal Works", null, 1L),
                new BrandSummary(brandId("Le Test"), "Le Test", "르 테스트", 1L));
    }

    @Test
    void 브랜드_하나를_찾고_없으면_404() {
        assertThat(service.brand(brandId("Other House")).perfumeCount()).isEqualTo(3L);
        assertThatThrownBy(() -> service.brand(999_999L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
