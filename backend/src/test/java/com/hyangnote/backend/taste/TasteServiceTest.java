package com.hyangnote.backend.taste;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.PostgresTestContainer;
import com.hyangnote.backend.perfume.BrandRepository;
import com.hyangnote.backend.perfume.NoteRepository;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.perfume.PerfumeNoteRepository;
import com.hyangnote.backend.perfume.PerfumeRepository;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.taste.TasteService.ResultResponse;
import com.hyangnote.backend.user.User;
import com.hyangnote.backend.user.UserRepository;

/**
 * 테스트용 PostgreSQL(Testcontainers)에서 추천·대표 향수·결과 저장을 확인한다.
 * 향수는 테스트용 가짜 값 (실제 CSV 1,479개를 넣으면 테스트마다 1분 넘게 걸린다).
 * 대표 향수가 실제 CSV에 모두 있는지는 TasteCalculatorTest가 확인한다.
 */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import(TasteService.class)
class TasteServiceTest {

    // 대표 향수 2개(상탈 33, 농도가 비어 있는 아너 맨) + 같은 브랜드 3개 + 시트러스 1개
    static final String CSV = """
            brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,family,secondary_family,character,seasons,times_of_day,description,brand_ko,name_ko
            Le Labo,Santal 33,EDP,,,,샌달우드,,,Wood & Root,,woody;warm,autumn;winter,,,르라보,상탈 33
            Amouage,Honour Man,,,,,인센스,,,Amber & Resin,,resinous;warm,autumn;winter,,,아무아쥬,아너 맨
            Wood House,Wood A,EDP,,,,샌달우드,,,Wood & Root,,woody,autumn,,,,
            Wood House,Wood B,EDP,,,,샌달우드,,,Wood & Root,,woody,autumn,,,,
            Wood House,Wood C,EDP,,,,샌달우드,,,Wood & Root,,woody,autumn,,,,
            Citrus Co,Lemon,EDT,,레몬;베르가못,,,,,Sunlit Citrus,,citrusy;fresh,summer,,,,
            """;

    @Autowired TasteService service;
    @Autowired TasteResultRepository tasteResultRepository;
    @Autowired UserRepository userRepository;
    @Autowired EntityManager em;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;

    List<TasteConfig.Example> examples;

    @BeforeEach
    void setUp() throws Exception {
        PerfumeCsvLoader loader = new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository,
                perfumeNoteRepository);
        loader.load(new StringReader(CSV));
        try (Reader dictionary = new InputStreamReader(new ClassPathResource("data/notes_dictionary.csv").getInputStream(),
                StandardCharsets.UTF_8)) {
            loader.loadNoteGroups(dictionary);
        }
        examples = TasteCalculatorTest.serviceConfig().examples();
    }

    private TasteConfig.Example exampleOf(String type) {
        return examples.stream().filter(e -> e.type().equals(type)).findFirst().orElseThrow();
    }

    @Test
    void 로그인_안_했으면_저장하지_않고_추천은_같은_브랜드_최대_2개() {
        ResultResponse r = service.result(exampleOf("citrusy").answers(), null, null);

        assertThat(r.type().id()).isEqualTo("citrusy");
        assertThat(r.saved()).isFalse();
        assertThat(r.createdAt()).isNull();
        // 향수 6개 중 Wood House 1개가 빠진다 (시트러스 유형의 대표 향수는 테스트 데이터에 없다)
        assertThat(r.recommendations()).hasSize(5);
        assertThat(r.recommendations()).filteredOn(p -> p.brand().equals("Wood House")).hasSize(2);
        assertThat(tasteResultRepository.count()).isZero();
    }

    @Test
    void 추천은_취향에_가까운_향수가_먼저이고_결과_유형의_대표_향수는_뺀다() {
        ResultResponse woody = service.result(exampleOf("woody").answers(), null, null);
        assertThat(woody.type().representatives()).extracting(PerfumeSummary::name).containsExactly("Santal 33");
        assertThat(woody.recommendations()).extracting(PerfumeSummary::name).doesNotContain("Santal 33").hasSize(4);
        assertThat(woody.recommendations().get(0).brand()).isEqualTo("Wood House");
        assertThat(service.result(exampleOf("citrusy").answers(), null, null).recommendations().get(0).brand())
                .isEqualTo("Citrus Co");
    }

    @Test
    void 대표_향수는_브랜드_이름_농도로_찾고_농도가_없는_향수도_찾는다() {
        assertThat(service.type("woody").representatives()).extracting(PerfumeSummary::name).containsExactly("Santal 33");
        assertThat(service.type("resinous").representatives()).extracting(PerfumeSummary::name)
                .containsExactly("Honour Man");
        assertThatThrownBy(() -> service.type("nope")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    @Test
    void 로그인했으면_저장하고_최근_결과를_돌려주며_탈퇴하면_함께_지운다() {
        User user = userRepository.save(new User(User.Provider.KAKAO, "1", "향기"));
        ResultResponse first = service.result(examples.get(0).answers(), null, user.getId());
        ResultResponse second = service.result(examples.get(1).answers(), null, user.getId());

        assertThat(first.saved()).isTrue();
        assertThat(first.createdAt()).isNotNull();
        ResultResponse latest = service.latest(user.getId());
        assertThat(latest.type().id()).isEqualTo(second.type().id());
        assertThat(latest.answers()).isEqualTo(examples.get(1).answers());
        assertThat(latest.recommendations()).isEqualTo(second.recommendations());

        em.flush();
        userRepository.delete(user);
        em.flush();
        em.clear();
        assertThat(tasteResultRepository.count()).isZero();
    }

    @Test
    void 저장한_결과가_없거나_답이_잘못됐으면_오류() {
        User user = userRepository.save(new User(User.Provider.GOOGLE, "2", "향기"));
        assertThatThrownBy(() -> service.latest(user.getId())).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
        assertThatThrownBy(() -> service.result(List.of("q1a1"), null, user.getId())).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("400");
        assertThat(tasteResultRepository.count()).isZero();
    }
}
