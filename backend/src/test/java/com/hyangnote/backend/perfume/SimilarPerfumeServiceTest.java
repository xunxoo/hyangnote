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

import com.hyangnote.backend.PostgresTestContainer;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.SimilarPerfumeService.SimilarPerfumeResponse;

/**
 * 테스트용 PostgreSQL(Testcontainers)에서 CSV 넣기 → 비슷한 향수 계산·저장 → 조회까지 이어서 확인한다. 향수 데이터는 테스트용 가짜 값.
 * 계산 방식은 실제 리소스 설정 파일(similarity/similarity_config.json)을 쓴다.
 */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import({ SimilarPerfumeService.class, PerfumeService.class, PerfumeOrder.class })
class SimilarPerfumeServiceTest {

    static final String CSV = """
            brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,family,secondary_family,character,seasons,times_of_day,description
            TestBrand,Alpha,EDP,,로즈;베르가못,재스민,머스크;바닐라,,,Wood & Root,Skin Musk,woody;warm,autumn,evening,"가짜 설명, 쉼표 포함"
            TestBrand,Alpha Intense,EDP,,로즈;베르가못,재스민,머스크;바닐라,,,Wood & Root,,,,,
            OtherBrand,Beta,EDP,,로즈,,바닐라;머스크,,,Wood & Root,,,,,
            OtherBrand,Gamma,EDT,,레몬,,,,,Sunlit Citrus,,,,,
            """;
    static final String DICTIONARY = """
            english,korean,material_family
            Rose,로즈,Floral
            Bergamot,베르가못,Citrus
            Jasmine,재스민,Floral
            Musk,머스크,Musk
            Vanilla,바닐라,Gourmand
            Lemon,레몬,Citrus
            """;

    @Autowired SimilarPerfumeService service;
    @Autowired PerfumeService perfumeService;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;
    Long alphaId;

    @BeforeEach
    void setUp() throws Exception {
        PerfumeCsvLoader loader = new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository,
                perfumeNoteRepository);
        loader.load(new StringReader(CSV));
        loader.loadNoteGroups(new StringReader(DICTIONARY));
        alphaId = idOf("Alpha");
    }

    private Long idOf(String name) {
        return perfumeRepository.findAll().stream().filter(p -> p.getName().equals(name)).findFirst().orElseThrow().getId();
    }

    @Test
    void CSV의_향_정보와_노트_묶음을_저장한다() {
        Perfume alpha = perfumeRepository.findById(alphaId).orElseThrow();
        assertThat(alpha.getFamily()).isEqualTo("Wood & Root");
        assertThat(alpha.getCharacter()).isEqualTo("woody;warm");
        assertThat(alpha.getDescription()).isEqualTo("가짜 설명, 쉼표 포함");
        assertThat(noteRepository.findByName("로즈").orElseThrow().getMaterialFamily()).isEqualTo("Floral");
    }

    @Test
    void 상세조회에_한글_계열과_향_정보를_넣는다() {
        PerfumeService.PerfumeDetail alpha = perfumeService.findById(alphaId);
        assertThat(alpha.family()).isEqualTo("우디");
        assertThat(alpha.secondaryFamily()).isEqualTo("머스크");
        assertThat(alpha.character()).containsExactly("woody", "warm");
        assertThat(alpha.seasons()).containsExactly("autumn");
        assertThat(alpha.timesOfDay()).containsExactly("evening");
        assertThat(alpha.description()).isEqualTo("가짜 설명, 쉼표 포함");

        PerfumeService.PerfumeDetail gamma = perfumeService.findById(idOf("Gamma"));
        assertThat(gamma.secondaryFamily()).isNull();   // 비어 있는 칸
        assertThat(gamma.character()).isEmpty();
    }

    @Test
    void 다른_버전은_빼고_점수_순으로_저장하고_겹치는_노트로_이유를_만든다() {
        int saved = service.recompute();

        assertThat(saved).isEqualTo(2 + 2 + 3 + 3);   // Alpha 둘은 서로 다른 버전이라 2개씩, Beta·Gamma는 3개씩
        List<SimilarPerfumeResponse> result = service.findSimilar(alphaId, 10);
        assertThat(result).extracting(SimilarPerfumeResponse::name).containsExactly("Beta", "Gamma");
        SimilarPerfumeResponse beta = result.get(0);
        assertThat(beta.family()).isEqualTo("우디");
        assertThat(beta.score()).isGreaterThan(result.get(1).score());
        // 세 노트 모두 같은 수의 향수에 들어 있어 IDF가 같으므로 이름 순
        assertThat(beta.overlapNotes()).containsExactly("로즈", "머스크", "바닐라");
        assertThat(beta.reason()).isEqualTo("로즈·머스크·바닐라가 겹치고 같은 우디 계열이에요");
        assertThat(result.get(1).overlapNotes()).isEmpty();
        // 향수 사진용 전체 노트: 목록과 같은 순서 (탑 → 베이스, 각 단계는 CSV 순서)
        assertThat(beta.notes()).containsExactly("로즈", "바닐라", "머스크");
    }

    @Test
    void 다시_계산해도_줄이_늘지_않고_limit만큼만_돌려준다() {
        service.recompute();
        assertThat(service.recompute()).isEqualTo(10);
        assertThat(service.findSimilar(alphaId, 1)).hasSize(1);
    }

    @Test
    void 없는_향수는_404_예외() {
        assertThatThrownBy(() -> service.findSimilar(999_999L, 10)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void 추천_이유_문장은_받침에_맞는_조사와_계열을_쓴다() {
        assertThat(SimilarPerfumeService.reason(List.of("통카 빈"), "Wood & Root", "Wood & Root"))
                .isEqualTo("통카 빈이 겹치고 같은 우디 계열이에요");
        assertThat(SimilarPerfumeService.reason(List.of("로즈", "바닐라", "머스크", "앰버"), "Wood & Root", "Skin Musk"))
                .isEqualTo("로즈·바닐라·머스크가 겹쳐요");
        assertThat(SimilarPerfumeService.reason(List.of(), "Skin Musk", "Skin Musk")).isEqualTo("같은 머스크 계열이에요");
        assertThat(SimilarPerfumeService.reason(List.of(), "Skin Musk", "Oud Court")).isEqualTo("비슷한 종류의 노트를 써요");
    }
}
