package com.hyangnote.backend.myperfume;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.myperfume.PerfumeReaction.Reaction;
import com.hyangnote.backend.myperfume.PerfumeView.Source;
import com.hyangnote.backend.perfume.PerfumeOrder;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.taste.TasteCalculator;
import com.hyangnote.backend.taste.TasteCalculator.Pick;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.taste.TasteService.Catalog;
import com.hyangnote.backend.user.UserRepository;

/** 좋아요(하트)·관심 없음(추천의 ×), 가지고 있는 향수, 본 향수 기록, 나를 위한 추천. */
@Service
public class MyPerfumeService {

    static final String CONFIG_PATH = "recommend/recommend_config.json";

    /** 내 향수 목록 (각각 최근 것부터). 화면의 버튼 상태도 이것으로 정한다. */
    public record MyPerfumes(List<PerfumeSummary> liked, List<PerfumeSummary> disliked, List<PerfumeSummary> owned) {
    }

    /** basis: TASTE_TEST(취향 테스트만), PERSONAL(좋아하거나 가진 향수 반영), NONE(정보가 없어 PerfumeOrder 순서대로). */
    public record Recommendations(String basis, List<PerfumeSummary> perfumes) {
    }

    private final PerfumeReactionRepository reactionRepository;
    private final OwnedPerfumeRepository ownedRepository;
    private final PerfumeViewRepository viewRepository;
    private final UserRepository userRepository;
    private final TasteService tasteService;
    private final PerfumeOrder perfumeOrder;
    private final RecommendConfig config;

    public MyPerfumeService(PerfumeReactionRepository reactionRepository, OwnedPerfumeRepository ownedRepository,
            PerfumeViewRepository viewRepository, UserRepository userRepository, TasteService tasteService, PerfumeOrder perfumeOrder) {
        this.reactionRepository = reactionRepository;
        this.ownedRepository = ownedRepository;
        this.viewRepository = viewRepository;
        this.userRepository = userRepository;
        this.tasteService = tasteService;
        this.perfumeOrder = perfumeOrder;
        try (InputStream in = new ClassPathResource(CONFIG_PATH).getInputStream()) {
            this.config = RecommendConfig.read(in);   // 파일이 잘못됐으면 서버가 뜨지 않는다
        } catch (IOException e) {
            throw new UncheckedIOException(CONFIG_PATH + " 파일을 읽지 못했습니다.", e);
        }
    }

    public int maxLimit() {
        return config.maxLimit();
    }

    @Transactional
    public void react(Long userId, Long perfumeId, Reaction reaction) {
        check(userId, perfumeId);
        reactionRepository.upsert(userId, perfumeId, Objects.requireNonNull(reaction).name());
    }

    @Transactional
    public void unreact(Long userId, Long perfumeId) {
        reactionRepository.deleteMine(userId, perfumeId);
    }

    @Transactional
    public void own(Long userId, Long perfumeId) {
        check(userId, perfumeId);
        ownedRepository.add(userId, perfumeId);
    }

    @Transactional
    public void unown(Long userId, Long perfumeId) {
        ownedRepository.deleteMine(userId, perfumeId);
    }

    /** 회원이면 userId, 아니면 anonymousId로 남긴다. 없는 향수면 404. */
    @Transactional
    public void recordView(Long userId, UUID anonymousId, Long perfumeId, Source source, Integer position) {
        index(perfumeId);
        // 세션은 살아 있는데 다른 기기에서 탈퇴한 회원은 남기지 않는다
        if (userId != null && !userRepository.existsById(userId)) {
            return;
        }
        viewRepository.save(new PerfumeView(userId, userId == null ? anonymousId : null, perfumeId, source, position));
    }

    @Transactional(readOnly = true)
    public MyPerfumes myPerfumes(Long userId) {
        Catalog c = tasteService.catalog();
        List<PerfumeSummary> liked = new ArrayList<>();
        List<PerfumeSummary> disliked = new ArrayList<>();
        for (PerfumeReaction r : reactionRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId)) {
            (r.getReaction() == Reaction.LIKE ? liked : disliked).add(summary(c, r.getPerfumeId()));
        }
        return new MyPerfumes(liked, disliked, ownedRepository.findPerfumeIds(userId).stream().map(id -> summary(c, id)).toList());
    }

    @Transactional(readOnly = true)
    public List<PerfumeSummary> recentViews(Long userId, int limit) {
        Catalog c = tasteService.catalog();
        return viewRepository.findRecentPerfumeIds(userId, limit).stream().map(id -> summary(c, id)).toList();
    }

    /**
     * 나를 위한 추천: 취향 테스트 + 좋아하거나 가진 향수는 가깝게, 싫어한 향수는 멀게 (PersonalProfile).
     * 이미 반응한 향수, 가진 향수, 찾는 향수(PreferredGender)에 맞지 않는 향수는 빼고, 같은 브랜드는 최대 brand_cap개.
     */
    @Transactional(readOnly = true)
    public Recommendations recommend(Long userId, int limit) {
        Catalog c = tasteService.catalog();
        Set<Integer> positive = new HashSet<>();
        Set<Integer> negative = new HashSet<>();
        Set<Integer> exclude = c.excluded(userRepository.findPreferredGender(userId).orElse(null));
        for (PerfumeReaction r : reactionRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId)) {
            int i = index(c, r.getPerfumeId());
            exclude.add(i);
            if (r.getReaction() == Reaction.LIKE) {
                positive.add(i);
            } else {
                negative.add(i);
            }
        }
        for (Long id : ownedRepository.findPerfumeIds(userId)) {
            int i = index(c, id);
            exclude.add(i);
            if (!negative.contains(i)) {   // 관심 없음을 눌렀으면 관심 없음이 먼저
                positive.add(i);
            }
        }
        double[] test = tasteService.latestUserFeatures(userId).orElse(null);
        double[] profile = PersonalProfile.of(test, c.features(), positive, negative, config);
        List<String> brands = c.perfumes().stream().map(PerfumeSummary::brand).toList();

        if (profile == null) {
            List<Integer> order = perfumeOrder.now().stream().map(r -> c.indexById().get(r.id())).filter(Objects::nonNull).toList();
            return new Recommendations("NONE", capped(order, brands, exclude, limit).stream()
                    .map(c.perfumes()::get).toList());
        }
        List<Pick> top = TasteCalculator.recommend(profile, c.features(), brands, exclude, limit, config.brandCap());
        return new Recommendations(positive.isEmpty() ? "TASTE_TEST" : "PERSONAL",
                top.stream().map(p -> c.perfumes().get(p.index())).toList());
    }

    /** order 순서대로, exclude는 빼고 같은 브랜드 최대 brand_cap개. */
    private List<Integer> capped(List<Integer> order, List<String> brands, Set<Integer> exclude, int limit) {
        List<Integer> picked = new ArrayList<>();
        Map<String, Integer> perBrand = new HashMap<>();
        for (int i : order) {
            if (!exclude.contains(i) && perBrand.merge(brands.get(i), 1, Integer::sum) <= config.brandCap()) {
                picked.add(i);
                if (picked.size() == limit) {
                    break;
                }
            }
        }
        return picked;
    }

    /** 세션은 살아 있는데 탈퇴한 회원이면 401, 없는 향수면 404. */
    private void check(Long userId, Long perfumeId) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        index(perfumeId);
    }

    private int index(Long perfumeId) {
        return index(tasteService.catalog(), perfumeId);
    }

    private static int index(Catalog c, Long perfumeId) {
        Integer i = c.indexById().get(perfumeId);
        if (i == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "향수를 찾을 수 없습니다: " + perfumeId);
        }
        return i;
    }

    private static PerfumeSummary summary(Catalog c, Long perfumeId) {
        return c.perfumes().get(index(c, perfumeId));
    }
}
