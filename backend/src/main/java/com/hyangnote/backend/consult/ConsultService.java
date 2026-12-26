package com.hyangnote.backend.consult;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import com.hyangnote.backend.consult.ConsultLog.Method;
import com.hyangnote.backend.consult.ConsultPicker.Candidate;
import com.hyangnote.backend.consult.ConsultRules.Target;
import com.hyangnote.backend.consult.ConsultPicker.Picked;
import com.hyangnote.backend.consult.ConsultRules.Conditions;
import com.hyangnote.backend.consult.ConsultRules.Extraction;
import com.hyangnote.backend.consult.ConsultRules.Type;
import com.hyangnote.backend.consult.GeminiClient.GeminiException;
import com.hyangnote.backend.perfume.Perfume;
import com.hyangnote.backend.perfume.PerfumeOrder;
import com.hyangnote.backend.perfume.PerfumeRepository;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.perfume.PerfumesChanged;
import com.hyangnote.backend.taste.TasteService;
import com.hyangnote.backend.user.PreferredGender;
import com.hyangnote.backend.user.UserRepository;

/**
 * 향 상담: Gemini는 문장에서 조건만 뽑고, 향수는 우리 코드가 고른다 (analysis/05_gift_search.ipynb의 방식 E).
 * Gemini를 못 쓰면(키 없음, 실패, 시간 초과, 429, 하루 한도) 변환표(ScentMapRules)로 조건을 만든다.
 * 트랜잭션을 걸지 않아서 Gemini를 부르는 동안 DB 연결을 잡고 있지 않는다 (DB 작업은 저장소 메서드마다 짧게 끝난다).
 */
@Service
public class ConsultService {

    private static final Logger log = LoggerFactory.getLogger(ConsultService.class);
    static final int COUNT = 3;
    static final int BRAND_CAP = 1;
    static final Duration RETRY_WAIT = Duration.ofMillis(500);
    /** 다시 부를 때 이만큼은 남아 있어야 한다 (너무 짧으면 어차피 시간 초과라 한도만 쓴다) */
    static final Duration RETRY_MIN_TIME = Duration.ofSeconds(1);

    public record ConsultPerfume(PerfumeSummary perfume, String reason) {
    }

    /**
     * type: ConsultRules.Type 이름. text, reason, notices는 모두 우리 코드가 만든 문장. RECOMMEND가 아니면 perfumes는 비어 있다.
     * conditions, target(NONE이면 전체): 이 결과를 고른 조건 (화면이 다음 요청에 그대로 보낸다)
     */
    public record ConsultResponse(String type, String text, Conditions conditions, List<ConsultPerfume> perfumes,
            List<String> notices, Target target) {
    }

    /** 향수 고르기용: ids와 candidates는 같은 순서. indexById: 향수 id → 번호 */
    private record Catalog(List<Long> ids, Map<Long, Integer> indexById, List<Candidate> candidates) {
    }

    private final GeminiClient gemini;
    private final ConsultCacheRepository cacheRepository;
    private final ConsultLogRepository logRepository;
    private final PerfumeRepository perfumeRepository;
    private final TasteService tasteService;
    private final PerfumeOrder perfumeOrder;
    private final UserRepository userRepository;
    private final Clock clock;
    private final ScentMapRules scentMap = new ScentMapRules();
    private final int visitorDailyLimit;
    private final int ipDailyLimit;
    private final int repickDailyLimit;
    private final int geminiDailyLimit;
    private final Duration rateLimitPause;
    private final Duration cacheTtl;

    private volatile Catalog catalog;
    // shortcut: 하루 횟수는 메모리에만 센다. 서버를 다시 켜면 0이 되고 서버가 여러 대면 따로 센다. 여러 대로 늘리면 DB나 Redis로 옮긴다
    private LocalDate day;
    private final Map<String, Integer> visits = new HashMap<>();
    private final Map<String, Integer> ipVisits = new HashMap<>();
    private final Map<String, Integer> repicks = new HashMap<>();
    private int geminiCalls;
    private Instant pausedUntil = Instant.MIN;

    public ConsultService(GeminiClient gemini, ConsultCacheRepository cacheRepository, ConsultLogRepository logRepository,
            PerfumeRepository perfumeRepository, TasteService tasteService, PerfumeOrder perfumeOrder,
            UserRepository userRepository, Clock clock,
            @Value("${app.consult.visitor-daily-limit}") int visitorDailyLimit,
            @Value("${app.consult.ip-daily-limit}") int ipDailyLimit,
            @Value("${app.consult.repick-daily-limit}") int repickDailyLimit,
            @Value("${app.consult.gemini-daily-limit}") int geminiDailyLimit,
            @Value("${app.consult.rate-limit-pause}") Duration rateLimitPause,
            @Value("${app.consult.cache-days}") int cacheDays) {
        this.gemini = gemini;
        this.cacheRepository = cacheRepository;
        this.logRepository = logRepository;
        this.perfumeRepository = perfumeRepository;
        this.tasteService = tasteService;
        this.perfumeOrder = perfumeOrder;
        this.userRepository = userRepository;
        this.clock = clock;
        this.visitorDailyLimit = visitorDailyLimit;
        this.ipDailyLimit = ipDailyLimit;
        this.repickDailyLimit = repickDailyLimit;
        this.geminiDailyLimit = geminiDailyLimit;
        this.rateLimitPause = rateLimitPause;
        this.cacheTtl = Duration.ofDays(cacheDays);
    }

    /** 방문자 한 명의 오늘 횟수를 하나 올리고, 한도 안이면 true. visitorKey: Visitor.key() (DB에는 남기지 않는다). */
    public synchronized boolean allowVisit(String visitorKey) {
        rollDay();
        return visits.merge(visitorKey, 1, Integer::sum) <= visitorDailyLimit;
    }

    /** 이 IP의 오늘 횟수를 하나 올리고, 한도를 넘었으면 true. 쿠키를 지우면 방문자 번호가 바뀌어서 따로 센다. DB에는 남기지 않는다. */
    public synchronized boolean overIpLimit(String ip) {
        rollDay();
        return ipDailyLimit > 0 && ipVisits.merge(ip, 1, Integer::sum) > ipDailyLimit;
    }

    /** 문장 없이 조건만으로 다시 고르기 (Gemini를 부르지 않는다). 상담 한도와 따로 센다. */
    public synchronized boolean allowRepick(String visitorKey) {
        rollDay();
        return repicks.merge(visitorKey, 1, Integer::sum) <= repickDailyLimit;
    }

    /**
     * message: 앞뒤 공백을 뺀 1~200자 (컨트롤러가 검사). userId: 로그인 안 했으면 null.
     * browserGender: 브라우저에 저장한 "찾는 향수" (없으면 null). 회원이 저장한 값이 있으면 그것을 쓴다.
     */
    public ConsultResponse consult(String message, Long userId, PreferredGender browserGender) {
        long start = System.nanoTime();
        Interpreted it = interpret(message);
        ConsultResponse response = respond(withPreference(it.extraction(), message,
                userRepository.findPreferredGender(userId).orElse(browserGender)), Set.of());
        int elapsedMs = (int) ((System.nanoTime() - start) / 1_000_000);
        logRepository.save(new ConsultLog(message, it.extraction(), it.method(),
                response.perfumes().stream().map(p -> p.perfume().id()).toList(), elapsedMs));
        return response;
    }

    /** 문장에 받는 사람이 없을 때만 찾는 향수로 고른다. 기록에는 문장에서 뽑은 것만 남긴다. */
    private static Extraction withPreference(Extraction e, String message, PreferredGender preferred) {
        if (preferred == null || preferred == PreferredGender.ANY || e.target() != Target.NONE || ScentMapRules.hasRecipient(message)) {
            return e;
        }
        return new Extraction(e.type(), e.conditions(), e.unsupported(),
                preferred == PreferredGender.FEMALE ? Target.FEMALE : Target.MALE);
    }

    /**
     * 문장 없이 화면이 보낸 조건으로 다시 고른다 (✕로 조건 빼기, 느낌 버튼, 다른 향수 보기). Gemini를 부르지 않고 기록하지 않는다.
     * excludeIds: 고르지 않을 향수 id (이미 본 향수)
     */
    public ConsultResponse repick(Conditions conditions, Target target, Set<Long> excludeIds) {
        return respond(ConsultRules.clean(Type.RECOMMEND, conditions.want(), conditions.avoid(), conditions.seasons(), List.of(),
                target), excludeIds);
    }

    private record Interpreted(Extraction extraction, Method method) {
    }

    /** 문장 → 조건: 저장한 답, Gemini, 변환표 순서 */
    private Interpreted interpret(String message) {
        String key = normalize(message);
        Extraction extraction = null;
        Method method = Method.GEMINI;
        ConsultCache cached = cacheRepository.findByMessageKeyAndModelAndPromptVersion(key, gemini.model(),
                GeminiClient.PROMPT_VERSION).orElse(null);
        if (cached != null && cached.getCreatedAt().isAfter(Instant.now().minus(cacheTtl))) {
            extraction = cached.extraction();
            method = Method.CACHE;
        } else {
            GeminiAnswer answer = callGemini(message);
            if (answer != null && answer.extraction().type() == Type.VAGUE && answer.clues()) {
                // Gemini가 단서를 찾고도 막연하다고 하면 변환표로 한 번 더 본다. 변환표도 못 고르면 그대로 되묻는다.
                // 저장한 답에는 단서가 남지 않아서 이 답은 저장하지 않는다 (같은 문장은 Gemini를 다시 부른다)
                Extraction rule = scentMap.extract(message);
                extraction = rule.type() == Type.RECOMMEND ? rule : answer.extraction();
                method = rule.type() == Type.RECOMMEND ? Method.RULE : Method.GEMINI;
            } else if (answer != null) {
                extraction = answer.extraction();
                saveCache(cached, key, extraction);
            }
        }
        if (extraction == null) {
            extraction = scentMap.extract(message);   // 대체 방식 결과는 저장하지 않는다
            method = Method.RULE;
        }
        return new Interpreted(extraction, method);
    }

    /** 공백 정리, 소문자. 같은 문장인지 볼 때 쓴다. */
    static String normalize(String message) {
        return message.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private record GeminiAnswer(Extraction extraction, boolean clues) {
    }

    /**
     * Gemini 답. 부를 수 없거나 실패하면 null.
     * 503처럼 바로 실패하면 RETRY_WAIT 쉬고 한 번만 다시 부른다. 두 번 합쳐 app.consult.timeout을 넘기지 않고,
     * 다시 부른 것도 하루 한도에 센다. 429는 다시 부르지 않고 잠시 쉰다.
     */
    private GeminiAnswer callGemini(String message) {
        if (!gemini.enabled() || !reserveGeminiCall()) {
            return null;
        }
        long deadline = System.nanoTime() + gemini.timeout().toNanos();
        for (boolean retried = false;; retried = true) {
            try {
                String json = gemini.extract(message, Duration.ofNanos(deadline - System.nanoTime()));
                return new GeminiAnswer(ConsultRules.parse(json), ConsultRules.hasClues(json));
            } catch (GeminiException e) {
                if (e.rateLimited()) {
                    pause();
                }
                Duration left = Duration.ofNanos(deadline - System.nanoTime()).minus(RETRY_WAIT);
                if (!retried && e.retryable() && left.compareTo(RETRY_MIN_TIME) >= 0 && reserveGeminiCall()) {
                    log.info("Gemini 호출 실패, 한 번 더 부릅니다: {}", e.getMessage());
                    if (!sleep(RETRY_WAIT)) {
                        return null;
                    }
                    continue;
                }
                log.warn("Gemini 호출 실패, 변환표로 고릅니다: {}", e.getMessage());
            } catch (IllegalArgumentException e) {
                log.warn("Gemini 답 형식이 맞지 않아 변환표로 고릅니다: {}", e.getMessage());
            }
            return null;
        }
    }

    private static boolean sleep(Duration d) {
        try {
            Thread.sleep(d.toMillis());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** 429 뒤 쉬는 중이 아니고 오늘 서버 전체 한도가 남았으면 한 번 쓴다. */
    private synchronized boolean reserveGeminiCall() {
        rollDay();
        if (Instant.now().isBefore(pausedUntil) || geminiCalls >= geminiDailyLimit) {
            return false;
        }
        geminiCalls++;
        return true;
    }

    private synchronized void pause() {
        pausedUntil = Instant.now().plus(rateLimitPause);
    }

    private void rollDay() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            visits.clear();
            ipVisits.clear();
            repicks.clear();
            geminiCalls = 0;
        }
    }

    private void saveCache(ConsultCache old, String key, Extraction extraction) {
        try {
            if (old == null) {
                cacheRepository.save(new ConsultCache(key, gemini.model(), GeminiClient.PROMPT_VERSION, extraction));
            } else {
                old.refresh(extraction);
                cacheRepository.save(old);
            }
        } catch (DataIntegrityViolationException e) {
            log.debug("같은 문장의 답이 동시에 저장돼서 건너뜁니다.");
        }
    }

    private ConsultResponse respond(Extraction e, Set<Long> excludeIds) {
        if (e.type() != Type.RECOMMEND) {
            return new ConsultResponse(e.type().name(), ConsultRules.text(e, false), Conditions.EMPTY, List.of(), List.of(),
                    e.target());
        }
        Catalog c = catalog();
        TasteService.Catalog summaries = tasteService.catalog();
        Set<Integer> excluded = new HashSet<>();
        for (int i = 0; i < c.ids().size(); i++) {
            // 향수를 막 추가하거나 지워서 한쪽 목록만 새로 읽은 순간이면 건너뛴다
            if (excludeIds.contains(c.ids().get(i)) || !summaries.indexById().containsKey(c.ids().get(i))) {
                excluded.add(i);
            }
        }
        List<Integer> order = perfumeOrder.now().stream().map(r -> c.indexById().get(r.id())).filter(Objects::nonNull).toList();
        Picked picked = ConsultPicker.pick(c.candidates(), order, e.conditions(), e.target(), COUNT, BRAND_CAP, excluded);
        if (picked.indices().isEmpty() && excludeIds.isEmpty()) {
            return new ConsultResponse(Type.VAGUE.name(), ConsultRules.TEXT_VAGUE, Conditions.EMPTY, List.of(), List.of(),
                    e.target());
        }
        List<ConsultPerfume> perfumes = new ArrayList<>();
        for (int i : picked.indices()) {
            PerfumeSummary summary = summaries.perfumes().get(summaries.indexById().get(c.ids().get(i)));
            perfumes.add(new ConsultPerfume(summary, ConsultRules.reason(
                    ConsultPicker.overlapFeels(c.candidates().get(i), e.conditions().want()))));
        }
        List<String> notices = new ArrayList<>(ConsultRules.notices(e, picked.seasonRelaxed()));
        if (!excludeIds.isEmpty() && perfumes.size() < COUNT) {
            notices.add(ConsultRules.NOTICE_NO_MORE);
        }
        return new ConsultResponse(e.type().name(), ConsultRules.text(e, !picked.seasonRelaxed()), e.conditions(),
                perfumes, List.copyOf(notices), e.target());
    }

    /** 커밋 뒤에 불린다. TasteService와 같은 방식 */
    @TransactionalEventListener
    public synchronized void onPerfumesChanged(PerfumesChanged event) {
        catalog = null;
    }

    private Catalog catalog() {
        Catalog c = catalog;
        if (c == null) {
            synchronized (this) {
                if (catalog == null) {
                    catalog = loadCatalog();
                }
                c = catalog;
            }
        }
        return c;
    }

    private Catalog loadCatalog() {
        List<Long> ids = new ArrayList<>();
        Map<Long, Integer> indexById = new HashMap<>();
        List<Candidate> candidates = new ArrayList<>();
        for (Perfume p : perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc()) {
            indexById.put(p.getId(), ids.size());
            ids.add(p.getId());
            Set<String> character = split(p.getMainFeels() == null ? p.getCharacter() : p.getMainFeels());
            Set<String> contains = new HashSet<>(split(p.getContainedFeels()));
            contains.addAll(character);
            candidates.add(new Candidate(character, split(p.getSeasons()), p.getBrand().getName(), target(p.getGender()),
                    Set.copyOf(contains), p.getFamily() == null ? "" : p.getFamily()));
        }
        return new Catalog(List.copyOf(ids), Map.copyOf(indexById), List.copyOf(candidates));
    }

    private static Target target(Perfume.Gender gender) {
        return gender == Perfume.Gender.FEMALE ? Target.FEMALE : gender == Perfume.Gender.MALE ? Target.MALE : Target.NONE;
    }

    private static Set<String> split(String joined) {
        return joined == null || joined.isEmpty() ? Set.of() : Set.of(joined.split(";"));
    }
}
