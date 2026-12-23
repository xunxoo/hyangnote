package com.hyangnote.backend.perfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.StringReader;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;

import com.hyangnote.backend.PostgresTestContainer;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;

/**
 * 테스트용 PostgreSQL(Testcontainers)에 CSV를 실제로 넣어 보고, 서비스로 다시 꺼내서 확인한다.
 * 아래 향수 데이터는 테스트용 가짜 값이다.
 */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
// 로더는 ApplicationRunner라서 @Import하면 테스트 시작 때 실제 perfumes.csv까지 읽어 버린다. 그래서 직접 만든다.
@Import({ PerfumeService.class, PerfumeOrder.class })
class PerfumeCsvLoaderTest {

    static final String CSV = """
            brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url
            테스트브랜드,향수A,EDP,2020,노트1;노트2,노트3,노트4;노트5,,https://example.com/a
            테스트브랜드,"향수B, 부제",EDT,,노트1,,노트4,노트6,
            """;

    @Autowired PerfumeService service;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;
    PerfumeCsvLoader loader;

    @BeforeEach
    void setUp() {
        loader = new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository, perfumeNoteRepository);
    }

    @Test
    void CSV를_읽어_브랜드_향수_노트를_저장한다() throws Exception {
        int added = loader.load(new StringReader(CSV));

        assertThat(added).isEqualTo(2);
        assertThat(brandRepository.count()).isEqualTo(1);   // 같은 브랜드는 하나만
        assertThat(noteRepository.count()).isEqualTo(6);    // 노트1, 노트4는 두 향수가 함께 쓴다
        assertThat(perfumeRepository.count()).isEqualTo(2);
    }

    @Test
    void 같은_CSV를_두_번_읽어도_중복으로_저장하지_않는다() throws Exception {
        loader.load(new StringReader(CSV));
        int addedAgain = loader.load(new StringReader(CSV));

        assertThat(addedAgain).isZero();
        assertThat(perfumeRepository.count()).isEqualTo(2);
        assertThat(noteRepository.count()).isEqualTo(6);
    }

    @Test
    void 잘못된_줄은_건너뛰고_나머지는_저장한다() throws Exception {
        String csv = """
                brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url
                열이,모자람
                테스트브랜드,향수C,EDP,이천년,노트1,노트2,노트3,,
                ,이름만,EDP,2020,노트1,노트2,노트3,,
                테스트브랜드,향수D,,,,,,,
                """;

        assertThat(loader.load(new StringReader(csv))).isEqualTo(1); // 향수D만 정상
    }

    @Test
    void 상세조회는_노트를_탑_미들_베이스로_나눠_CSV_순서대로_돌려준다() throws Exception {
        loader.load(new StringReader(CSV));
        Long id = idOf("향수A");

        PerfumeDetail detail = service.findById(id);

        assertThat(detail.brand()).isEqualTo("테스트브랜드");
        assertThat(detail.name()).isEqualTo("향수A");
        assertThat(detail.releaseYear()).isEqualTo(2020);
        assertThat(detail.notes().top()).containsExactly("노트1", "노트2");
        assertThat(detail.notes().middle()).containsExactly("노트3");
        assertThat(detail.notes().base()).containsExactly("노트4", "노트5");
        assertThat(detail.notes().unstaged()).isEmpty();
        assertThat(detail.family()).isNull();   // CSV에 없는 열은 비워 둔다
        assertThat(detail.seasons()).isEmpty();
    }

    @Test
    void 따옴표로_감싼_이름의_쉼표와_빈_칸을_올바르게_읽는다() throws Exception {
        loader.load(new StringReader(CSV));
        Long id = idOf("향수B, 부제");

        PerfumeDetail detail = service.findById(id);

        assertThat(detail.name()).isEqualTo("향수B, 부제");
        assertThat(detail.releaseYear()).isNull();
        assertThat(detail.sourceUrl()).isNull();
        assertThat(detail.notes().middle()).isEmpty();
        assertThat(detail.notes().unstaged()).containsExactly("노트6"); // 단계 없음
    }

    private Long idOf(String name) {
        return perfumeRepository.findAll().stream().filter(p -> p.getName().equals(name)).findFirst().orElseThrow().getId();
    }

    @Test
    void 향수가_하나라도_있으면_CSV를_읽지_않는다() throws Exception {
        loader.load(new StringReader(CSV));
        loader.run(null);
        assertThat(perfumeRepository.count()).isEqualTo(2);
        assertThat(noteRepository.findAll()).allMatch(n -> n.getMaterialFamily() == null);
    }

    @Test
    void 없는_id로_조회하면_404_예외를_던진다() {
        assertThatThrownBy(() -> service.findById(999L)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void 큰따옴표_두_개는_한_개로_읽는다() {
        assertThat(PerfumeCsvLoader.splitCsvLine("a,\"say \"\"hi\"\"\",c"))
                .containsExactly("a", "say \"hi\"", "c");
    }
}
