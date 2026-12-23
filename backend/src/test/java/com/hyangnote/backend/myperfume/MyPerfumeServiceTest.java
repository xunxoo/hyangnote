package com.hyangnote.backend.myperfume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.PostgresTestContainer;
import com.hyangnote.backend.myperfume.MyPerfumeService.MyPerfumes;
import com.hyangnote.backend.myperfume.MyPerfumeService.Recommendations;
import com.hyangnote.backend.myperfume.PerfumeReaction.Reaction;
import com.hyangnote.backend.myperfume.PerfumeView.Source;
import com.hyangnote.backend.perfume.BrandRepository;
import com.hyangnote.backend.perfume.NoteRepository;
import com.hyangnote.backend.perfume.Perfume;
import com.hyangnote.backend.perfume.PerfumeCsvLoader;
import com.hyangnote.backend.perfume.PerfumeNoteRepository;
import com.hyangnote.backend.perfume.PerfumeOrder;
import com.hyangnote.backend.perfume.PerfumeRepository;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.taste.TasteResult;
import com.hyangnote.backend.taste.TasteResultRepository;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.user.User;
import com.hyangnote.backend.user.UserRepository;

/**
 * 테스트용 PostgreSQL(Testcontainers)에서 반응·본 기록과 나를 위한 추천을 확인한다. 향수는 테스트용 가짜 값.
 * 향수 특징은 TasteService가 첫 요청 때 한 번 만들어 두는데, 테스트마다 향수 id가 달라지므로 테스트마다 새로 띄운다.
 */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import({ MyPerfumeService.class, TasteService.class, PerfumeOrder.class, PerfumeViewCleanup.class })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MyPerfumeServiceTest {

    // 시트러스, 나무, 달콤, 나무+달콤, 나무+시트러스
    static final String CSV = """
            brand,name,concentration,release_year,top_notes,middle_notes,base_notes,unstaged_notes,source_url,family,secondary_family,character,seasons,times_of_day,description,brand_ko,name_ko
            Citrus A,Lemon 1,EDT,,레몬;베르가못,,,,,Sunlit Citrus,,citrusy;fresh,summer,,,,
            Citrus B,Lemon 2,EDT,,자몽;레몬,,,,,Sunlit Citrus,,citrusy;fresh,summer,,,,
            Citrus A,Lemon 3,EDT,,베르가못,,,,,Sunlit Citrus,,citrusy;fresh,summer,,,,
            Citrus A,Lemon 4,EDT,,레몬,,,,,Sunlit Citrus,,citrusy;fresh,summer,,,,
            Wood A,Wood 1,EDP,,,,샌달우드;시더우드,,,Wood & Root,,woody;warm,autumn;winter,,,,
            Wood B,Wood 2,EDP,,,,샌달우드,,,Wood & Root,,woody;warm,autumn;winter,,,,
            Wood C,Wood 3,EDP,,,,시더우드;베티버,,,Wood & Root,,woody;warm,autumn;winter,,,,
            Sweet A,Vanilla 1,EDP,,,,바닐라;캐러멜,,,Velvet Sweet,,sweet;warm,winter,,,,
            Sweet B,Wood Vanilla,EDP,,,,바닐라;샌달우드,,,Velvet Sweet,,sweet;woody;warm,autumn;winter,,,,
            Wood D,Wood Lemon,EDP,,레몬,,시더우드,,,Wood & Root,,woody;citrusy;warm,autumn;winter,,,,
            """;

    @Autowired MyPerfumeService service;
    @Autowired UserRepository userRepository;
    @Autowired TasteResultRepository tasteResultRepository;
    @Autowired PerfumeReactionRepository reactionRepository;
    @Autowired OwnedPerfumeRepository ownedRepository;
    @Autowired PerfumeViewRepository viewRepository;
    @Autowired EntityManager em;
    @Autowired PerfumeViewCleanup cleanup;
    @Autowired BrandRepository brandRepository;
    @Autowired NoteRepository noteRepository;
    @Autowired PerfumeRepository perfumeRepository;
    @Autowired PerfumeNoteRepository perfumeNoteRepository;

    Map<String, Long> id;   // 향수 이름 → id
    Long user;

    @BeforeEach
    void setUp() throws Exception {
        PerfumeCsvLoader loader = new PerfumeCsvLoader(brandRepository, noteRepository, perfumeRepository,
                perfumeNoteRepository);
        loader.load(new StringReader(CSV));
        try (Reader dictionary = new InputStreamReader(new ClassPathResource("data/notes_dictionary.csv").getInputStream(),
                StandardCharsets.UTF_8)) {
            loader.loadNoteGroups(dictionary);
        }
        id = perfumeRepository.findAll().stream().collect(Collectors.toMap(Perfume::getName, Perfume::getId));
        user = userRepository.save(new User(User.Provider.KAKAO, "1", "향기")).getId();
    }

    private List<String> recommended() {
        return names(service.recommend(user, 10).perfumes());
    }

    private static List<String> names(List<PerfumeSummary> list) {
        return list.stream().map(PerfumeSummary::name).toList();
    }

    @Test
    void 테스트_결과도_반응도_없으면_정해진_순서로_보여주고_같은_브랜드는_최대_2개() {
        Recommendations r = service.recommend(user, 10);
        assertThat(r.basis()).isEqualTo("NONE");
        assertThat(r.perfumes()).hasSize(9).filteredOn(p -> p.brand().equals("Citrus A")).hasSize(2);   // Citrus A는 원래 3개
    }

    @Test
    void 취향_테스트_결과가_있으면_그것으로_추천한다() throws Exception {
        TasteResult citrus = new TasteResult(user, "citrusy", String.join(";", answersOf("citrusy")));
        tasteResultRepository.save(citrus);
        Recommendations r = service.recommend(user, 10);
        assertThat(r.basis()).isEqualTo("TASTE_TEST");
        assertThat(r.perfumes().get(0).brand()).startsWith("Citrus");
    }

    @Test
    void 좋아요를_누르면_추천이_좋아한_쪽으로_바뀌고_반응한_향수는_빠진다() {
        service.react(user, id.get("Wood 1"), Reaction.LIKE);

        Recommendations r = service.recommend(user, 10);
        assertThat(r.basis()).isEqualTo("PERSONAL");
        assertThat(names(r.perfumes())).doesNotContain("Wood 1");
        assertThat(names(r.perfumes()).get(0)).isIn("Wood 2", "Wood 3");
        assertThat(names(r.perfumes()).indexOf("Wood 2")).isLessThan(names(r.perfumes()).indexOf("Lemon 1"));
    }

    @Test
    void 싫어요한_향수와_비슷한_향수는_뒤로_간다() {
        service.react(user, id.get("Wood 1"), Reaction.LIKE);
        List<String> before = recommended();

        service.react(user, id.get("Vanilla 1"), Reaction.DISLIKE);
        List<String> after = recommended();

        // 나무+달콤 향수가 나무+시트러스 향수보다 더 뒤로 밀린다
        int gapBefore = before.indexOf("Wood Vanilla") - before.indexOf("Wood Lemon");
        int gapAfter = after.indexOf("Wood Vanilla") - after.indexOf("Wood Lemon");
        assertThat(gapAfter).isGreaterThan(gapBefore);
        assertThat(after).doesNotContain("Vanilla 1");
    }

    @Test
    void 반응은_향수마다_하나이고_바꾸거나_지울_수_있으며_추천에서_빠진다() {
        service.react(user, id.get("Lemon 1"), Reaction.LIKE);
        service.react(user, id.get("Lemon 1"), Reaction.DISLIKE);   // 바꾸기
        service.react(user, id.get("Lemon 2"), Reaction.LIKE);
        service.unreact(user, id.get("Lemon 2"));                   // 하트 취소
        service.react(user, id.get("Wood 3"), Reaction.LIKE);

        MyPerfumes mine = service.myPerfumes(user);
        assertThat(names(mine.liked())).containsExactly("Wood 3");
        assertThat(names(mine.disliked())).containsExactly("Lemon 1");
        assertThat(reactionRepository.count()).isEqualTo(2);
        assertThat(recommended()).doesNotContain("Lemon 1", "Wood 3").contains("Lemon 2");
    }

    @Test
    void 가진_향수는_찜과_따로_켜고_끄고_추천에서_빠지며_좋아하는_취향으로_쓴다() {
        Recommendations none = service.recommend(user, 10);
        service.own(user, id.get("Wood 1"));
        service.own(user, id.get("Wood 1"));   // 두 번 눌러도 하나
        MyPerfumes mine = service.myPerfumes(user);
        assertThat(names(mine.owned())).containsExactly("Wood 1");
        assertThat(mine.liked()).isEmpty();

        Recommendations owned = service.recommend(user, 10);
        assertThat(owned.basis()).isEqualTo("PERSONAL");
        assertThat(names(owned.perfumes())).doesNotContain("Wood 1");
        service.react(user, id.get("Wood 1"), Reaction.LIKE);   // 찜도 하면 한 번만 센다
        assertThat(service.recommend(user, 10)).isEqualTo(owned);
        service.unown(user, id.get("Wood 1"));
        assertThat(service.recommend(user, 10)).isEqualTo(owned);   // 찜한 것과 같은 취향으로 쓴다
        assertThat(names(service.myPerfumes(user).liked())).containsExactly("Wood 1");

        service.unreact(user, id.get("Wood 1"));
        assertThat(service.recommend(user, 10)).isEqualTo(none);
    }

    @Test
    void 가진_향수에_관심_없음을_눌렀으면_관심_없음이_먼저다() {
        service.react(user, id.get("Lemon 1"), Reaction.LIKE);
        service.react(user, id.get("Wood 1"), Reaction.DISLIKE);
        Recommendations disliked = service.recommend(user, 10);
        service.own(user, id.get("Wood 1"));
        assertThat(service.recommend(user, 10)).isEqualTo(disliked);
        assertThat(names(service.myPerfumes(user).owned())).containsExactly("Wood 1");
    }

    @Test
    void 최근_본_향수는_같은_향수를_한_번만_최근_것부터() {
        service.recordView(user, null, id.get("Lemon 1"), Source.SEARCH, 1);
        service.recordView(user, null, id.get("Wood 1"), Source.HOME, 3);
        service.recordView(user, null, id.get("Lemon 1"), null, null);
        service.recordView(null, UUID.randomUUID(), id.get("Wood 2"), Source.SIMILAR, 2);   // 익명은 내 기록이 아니다

        em.flush();
        assertThat(names(service.recentViews(user, 10))).containsExactly("Lemon 1", "Wood 1");
        assertThat(viewRepository.findAll()).filteredOn(v -> v.getUserId() != null)
                .allMatch(v -> v.getAnonymousId() == null);
    }

    @Test
    void 본_향수_기록은_90일이_지나면_지운다() {
        service.recordView(user, null, id.get("Lemon 1"), Source.SEARCH, 1);
        service.recordView(null, UUID.randomUUID(), id.get("Wood 1"), Source.HOME, 2);
        service.recordView(user, null, id.get("Wood 2"), Source.SIMILAR, 3);
        em.flush();
        // 앞의 두 줄은 91일 전, 마지막 줄은 89일 전에 본 것으로
        em.createNativeQuery("update perfume_view set created_at = now() - interval '91 days' where perfume_id in (:a, :b)")
                .setParameter("a", id.get("Lemon 1")).setParameter("b", id.get("Wood 1")).executeUpdate();
        em.createNativeQuery("update perfume_view set created_at = now() - interval '89 days' where perfume_id = :c")
                .setParameter("c", id.get("Wood 2")).executeUpdate();
        em.clear();

        assertThat(cleanup.deleteOlderThanRetention(java.time.Instant.now())).isEqualTo(2);
        assertThat(viewRepository.findAll()).extracting(PerfumeView::getPerfumeId).containsExactly(id.get("Wood 2"));
    }

    @Test
    void 없는_향수는_404() {
        assertThatThrownBy(() -> service.react(user, 999_999L, Reaction.LIKE)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
        assertThatThrownBy(() -> service.own(user, 999_999L)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
        assertThatThrownBy(() -> service.recordView(null, UUID.randomUUID(), 999_999L, null, null))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    }

    @Test
    void 탈퇴하면_반응과_가진_향수와_본_기록을_모두_지운다() {
        service.react(user, id.get("Lemon 1"), Reaction.LIKE);
        service.react(user, id.get("Wood 1"), Reaction.DISLIKE);
        service.own(user, id.get("Wood 1"));
        service.recordView(user, null, id.get("Wood 2"), Source.SEARCH, 1);
        service.recordView(null, UUID.randomUUID(), id.get("Wood 2"), Source.SEARCH, 1);

        em.flush();
        userRepository.deleteById(user);
        em.flush();
        em.clear();
        assertThat(reactionRepository.count()).isZero();
        assertThat(ownedRepository.count()).isZero();
        assertThat(viewRepository.findAll()).hasSize(1).allMatch(v -> v.getUserId() == null);   // 익명 기록만 남는다
    }

    private static List<String> answersOf(String type) throws Exception {
        try (var in = new ClassPathResource("taste/taste_config.json").getInputStream()) {
            var config = com.hyangnote.backend.taste.TasteConfig.read(in);
            return config.examples().stream().filter(e -> e.type().equals(type)).findFirst().orElseThrow().answers();
        }
    }
}
