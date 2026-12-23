package com.hyangnote.backend.feedback;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.feedback.Feedback.Feature;
import com.hyangnote.backend.feedback.Feedback.Shown;
import com.hyangnote.backend.feedback.FeedbackRepository.Counts;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.taste.TasteService;

/** 추천이 마음에 들었는지 받고, 관리자에게 만족도를 보여준다. 하루 한도와 답한 결과는 메모리에만 세고 DB에는 누구인지 남기지 않는다. */
@Service
public class FeedbackService {

    static final int RECENT_DAYS = 30;

    /** satisfaction: 마음에 든다는 답의 비율(%, 반올림). 답이 없으면 null */
    public record Score(long count, Integer satisfaction) {
        static Score of(long count, long good) {
            return new Score(count, count == 0 ? null : (int) Math.round(good * 100.0 / count));
        }
    }

    /** recent: 오늘을 포함한 최근 30일 */
    public record FeatureScore(Feature feature, Score recent, Score total) {
    }

    /** perfumes: 그때 보여준 향수 (삭제한 향수는 빠진다). typeName, conditions, target은 없으면 null */
    public record BadFeedback(Long id, Feature feature, LocalDate date, String typeName, Conditions conditions, Target target,
            List<PerfumeSummary> perfumes) {
    }

    public record Overview(List<FeatureScore> scores, List<BadFeedback> recentBad) {
    }

    private final FeedbackRepository repository;
    private final TasteService tasteService;
    private final Clock clock;
    private final int visitorDailyLimit;
    private final int dailyLimit;

    // shortcut: 답한 결과와 하루 횟수는 메모리에만 센다. 서버를 다시 켜거나 날이 바뀌면 비운다 (그 뒤에는 브라우저 기억으로만 막는다).
    // 서버를 여러 대로 늘리면 Redis로 옮긴다
    private LocalDate day;
    private final Map<String, Set<Shown>> answeredToday = new HashMap<>();
    private int total;

    public FeedbackService(FeedbackRepository repository, TasteService tasteService, Clock clock,
            @Value("${app.feedback.visitor-daily-limit}") int visitorDailyLimit,
            @Value("${app.feedback.daily-limit}") int dailyLimit) {
        this.repository = repository;
        this.tasteService = tasteService;
        this.clock = clock;
        this.visitorDailyLimit = visitorDailyLimit;
        this.dailyLimit = dailyLimit;
    }

    /**
     * 답을 저장한다. 같은 사람이 같은 결과에 다시 답하면 처음 답만 남긴다. 한도를 넘으면 429.
     * synchronized: 같은 사람이 동시에 두 번 눌러도 하나만 남게
     */
    public synchronized void submit(Shown shown, boolean good, String visitorKey) {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            answeredToday.clear();
            total = 0;
        }
        Set<Shown> answered = answeredToday.getOrDefault(visitorKey, Set.of());
        if (answered.contains(shown)) {
            return;
        }
        if (answered.size() >= visitorDailyLimit || total >= dailyLimit) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        repository.save(new Feedback(shown, good, today));
        answeredToday.computeIfAbsent(visitorKey, v -> new HashSet<>()).add(shown);
        total++;
    }

    public Overview overview() {
        Map<Feature, Counts> counts = repository.countByFeature(LocalDate.now(clock).minusDays(RECENT_DAYS - 1)).stream()
                .collect(Collectors.toMap(Counts::getFeature, Function.identity()));
        List<FeatureScore> scores = Arrays.stream(Feature.values()).map(f -> {
            Counts c = counts.get(f);
            return c == null ? new FeatureScore(f, Score.of(0, 0), Score.of(0, 0))
                    : new FeatureScore(f, Score.of(c.getRecent(), c.getRecentGood()), Score.of(c.getTotal(), c.getTotalGood()));
        }).toList();
        TasteService.Catalog catalog = tasteService.catalog();
        List<BadFeedback> bad = repository.findTop20ByGoodFalseOrderByIdDesc().stream()
                .map(f -> new BadFeedback(f.getId(), f.getFeature(), f.getCreatedOn(),
                        f.getTypeId() == null ? null : tasteService.typeName(f.getTypeId()).orElse(f.getTypeId()),
                        f.conditions(), f.getTarget(), Feedback.split(f.getPerfumeIds()).stream()
                                .map(id -> catalog.indexById().get(Long.valueOf(id))).filter(Objects::nonNull)
                                .map(catalog.perfumes()::get).toList()))
                .toList();
        return new Overview(scores, bad);
    }
}
