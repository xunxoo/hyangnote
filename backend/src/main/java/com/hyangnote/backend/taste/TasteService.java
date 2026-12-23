package com.hyangnote.backend.taste;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.Perfume;
import com.hyangnote.backend.perfume.PerfumeNote;
import com.hyangnote.backend.perfume.PerfumeNoteRepository;
import com.hyangnote.backend.perfume.PerfumeRepository;
import com.hyangnote.backend.perfume.PerfumeService;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.perfume.PerfumesChanged;
import com.hyangnote.backend.taste.TasteCalculator.Pick;
import com.hyangnote.backend.taste.TasteConfig.PerfumeRef;
import com.hyangnote.backend.taste.TasteConfig.Type;
import com.hyangnote.backend.user.PreferredGender;
import com.hyangnote.backend.user.UserRepository;

/** 취향 테스트: 질문, 유형 계산과 추천, 로그인한 회원의 결과 저장. */
@Service
public class TasteService {

    private static final Logger log = LoggerFactory.getLogger(TasteService.class);

    /** analysis/taste_config.json의 복사본. 테스트가 원본과 같은지 확인한다. */
    static final String CONFIG_PATH = "taste/taste_config.json";

    /** 결과 화면에 보이는 대표 향수 수. 찾는 향수로 거른 뒤 이보다 적으면 채운다. */
    static final int REPRESENTATIVES = 4;

    public record AnswerResponse(String id, String text) {
    }

    public record QuestionResponse(String id, String text, List<AnswerResponse> answers) {
    }

    public record TypeResponse(String id, String name, String description, List<PerfumeSummary> representatives) {
    }

    /** saved: 회원 결과로 저장됐는지. createdAt: 저장한 시각 (저장 안 했으면 null). answers: 질문 순서대로 답 id. */
    public record ResultResponse(TypeResponse type, List<PerfumeSummary> recommendations, List<String> answers,
            boolean saved, Instant createdAt) {
    }

    /**
     * 향수 목록과 길이 1로 맞춘 향수 특징 (같은 순서). 번호는 모두 perfumes 안의 번호.
     * genders: 향수마다 성별. representatives: 유형별 대표 향수, indexById: 향수 id → 번호.
     * 나를 위한 추천(myperfume)도 같은 특징을 쓴다.
     */
    public record Catalog(List<PerfumeSummary> perfumes, double[][] features, Map<String, List<Integer>> representatives,
            Map<Long, Integer> indexById, List<Perfume.Gender> genders) {
        /** 찾는 향수(preferred)에 맞지 않아 추천에서 뺄 번호. 고른 적 없으면(null) 비어 있다. */
        public Set<Integer> excluded(PreferredGender preferred) {
            Set<Integer> out = new HashSet<>();
            for (int i = 0; preferred != null && i < genders.size(); i++) {
                if (!preferred.allows(genders.get(i))) {
                    out.add(i);
                }
            }
            return out;
        }
    }

    private final TasteConfig config;
    private final TasteCalculator calculator;
    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;
    private final TasteResultRepository tasteResultRepository;
    private final UserRepository userRepository;
    // 첫 요청 때 한 번 만들어 두고, 관리자가 향수를 추가하거나 고치거나 지우면 비워서 다시 만든다
    private volatile Catalog catalog;

    public TasteService(PerfumeRepository perfumeRepository, PerfumeNoteRepository perfumeNoteRepository,
            TasteResultRepository tasteResultRepository, UserRepository userRepository) {
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
        this.tasteResultRepository = tasteResultRepository;
        this.userRepository = userRepository;
        try (InputStream in = new ClassPathResource(CONFIG_PATH).getInputStream()) {
            this.config = TasteConfig.read(in);   // 파일이 잘못됐으면 서버가 뜨지 않는다
        } catch (IOException e) {
            throw new UncheckedIOException(CONFIG_PATH + " 파일을 읽지 못했습니다.", e);
        }
        this.calculator = new TasteCalculator(config);
    }

    public List<QuestionResponse> questions() {
        return config.questions().stream().map(q -> new QuestionResponse(q.id(), q.text(),
                q.answers().stream().map(a -> new AnswerResponse(a.id(), a.text())).toList())).toList();
    }

    @Transactional(readOnly = true)
    public TypeResponse type(String id) {
        return config.types().stream().filter(t -> t.id().equals(id)).findFirst()
                .map(t -> typeResponse(t, catalog().representatives().get(id)))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "없는 유형입니다: " + id));
    }

    /** 답으로 유형과 추천을 계산한다. userId가 있으면(로그인) 결과를 저장한다. 답이 잘못됐으면 400.
     * preferred: 찾는 향수. 대표 향수와 추천 향수에 쓰고 유형 계산에는 쓰지 않는다. null이면 회원이 저장한 값 */
    @Transactional
    public ResultResponse result(List<String> answerIds, PreferredGender preferred, Long userId) {
        if (answerIds == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "answers가 없습니다.");
        }
        ResultResponse result;
        try {
            result = compute(answerIds, preferred != null ? preferred : userRepository.findPreferredGender(userId).orElse(null));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        // 세션은 살아 있는데 다른 기기에서 탈퇴한 경우는 저장하지 않는다
        if (userId == null || !userRepository.existsById(userId)) {
            return result;
        }
        TasteResult saved = tasteResultRepository.save(
                new TasteResult(userId, result.type().id(), String.join(";", result.answers())));
        return new ResultResponse(result.type(), result.recommendations(), result.answers(), true, saved.getCreatedAt());
    }

    /** 내 최근 결과. 없으면 404. 저장한 답으로 다시 계산한다(추천은 지금 향수 데이터 기준). */
    @Transactional(readOnly = true)
    public ResultResponse latest(Long userId) {
        TasteResult saved = tasteResultRepository.findFirstByUserIdOrderByCreatedAtDescIdDesc(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "저장한 결과가 없습니다."));
        ResultResponse result;
        try {
            result = compute(List.of(saved.getAnswers().split(";")), userRepository.findPreferredGender(userId).orElse(null));
        } catch (IllegalArgumentException e) {
            // shortcut: 질문이 바뀌어 예전 답이 맞지 않으면 결과가 없는 것으로 본다. 질문을 바꿀 때 예전 결과 처리 방법을 정한다
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "저장한 결과가 지금 질문과 맞지 않습니다.");
        }
        return new ResultResponse(result.type(), result.recommendations(), result.answers(), true, saved.getCreatedAt());
    }

    private ResultResponse compute(List<String> answerIds, PreferredGender preferred) {
        double[] user = calculator.userFeatures(answerIds);
        int typeIndex = calculator.typeIndex(user);
        Type type = config.types().get(typeIndex);
        Catalog c = catalog();
        Set<Integer> exclude = c.excluded(preferred);
        List<Integer> representatives = representatives(c, typeIndex, preferred, exclude);
        exclude.addAll(representatives);
        // 결과 화면에 대표 향수가 따로 나오므로 추천에서는 뺀다
        List<Pick> top = TasteCalculator.recommend(user, c.features(),
                c.perfumes().stream().map(PerfumeSummary::brand).toList(), exclude,
                config.recommend().count(), config.recommend().brandCap());
        return new ResultResponse(typeResponse(type, representatives), top.stream().map(p -> c.perfumes().get(p.index())).toList(),
                calculator.sorted(answerIds), false, null);
    }

    /** 유형의 대표 향수 중 찾는 향수에 맞는 것. 모자라면 유형 중심에 가까운 순으로 채운다(대표 향수처럼 브랜드마다 하나). */
    private List<Integer> representatives(Catalog c, int typeIndex, PreferredGender preferred, Set<Integer> excluded) {
        List<Integer> all = c.representatives().get(config.types().get(typeIndex).id());
        if (preferred == null || preferred == PreferredGender.ANY) {
            return all;
        }
        List<Integer> out = new ArrayList<>(all);
        out.removeAll(excluded);
        if (out.size() < REPRESENTATIVES) {
            List<String> brands = c.perfumes().stream().map(PerfumeSummary::brand).toList();
            Set<String> used = new HashSet<>(out.stream().map(brands::get).toList());
            Set<Integer> skip = new HashSet<>(excluded);
            for (int i = 0; i < brands.size(); i++) {
                if (used.contains(brands.get(i))) {
                    skip.add(i);
                }
            }
            TasteCalculator.recommend(calculator.centroid(typeIndex), c.features(), brands, skip, REPRESENTATIVES - out.size(), 1)
                    .forEach(p -> out.add(p.index()));
        }
        return out;
    }

    private TypeResponse typeResponse(Type t, List<Integer> representatives) {
        return new TypeResponse(t.id(), t.name(), t.description(),
                representatives.stream().map(catalog().perfumes()::get).toList());
    }

    /** 유형 이름. 없는 유형이면 빈 값 */
    public Optional<String> typeName(String id) {
        return config.types().stream().filter(t -> t.id().equals(id)).findFirst().map(Type::name);
    }

    @Transactional(readOnly = true)
    public Optional<String> latestTypeId(Long userId) {
        return tasteResultRepository.findFirstByUserIdOrderByCreatedAtDescIdDesc(userId).map(TasteResult::getTypeId);
    }

    /** 내 최근 테스트 결과의 사용자 특징. 결과가 없거나 지금 질문과 맞지 않으면 빈 값. */
    @Transactional(readOnly = true)
    public Optional<double[]> latestUserFeatures(Long userId) {
        return tasteResultRepository.findFirstByUserIdOrderByCreatedAtDescIdDesc(userId).flatMap(saved -> {
            try {
                return Optional.of(calculator.userFeatures(List.of(saved.getAnswers().split(";"))));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        });
    }

    /** 커밋 뒤에 불린다. synchronized: 읽던 중인 옛 목록이 나중에 다시 들어오지 않게 다 읽은 다음 비운다 */
    @TransactionalEventListener
    public synchronized void onPerfumesChanged(PerfumesChanged event) {
        catalog = null;
    }

    public Catalog catalog() {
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

    /** 향수 특징: 노트북과 같이 노트(단계마다 따로)의 묶음 개수, 향 느낌, 계절. */
    private Catalog loadCatalog() {
        List<Perfume> perfumes = perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc();
        Map<Long, Map<String, Integer>> familyCounts = new HashMap<>();
        Map<Long, List<PerfumeNote>> notesById = new HashMap<>(); // 카드에 보여줄 대표 노트용
        for (PerfumeNote pn : perfumeNoteRepository.findAllByOrderByIdAsc()) {
            notesById.computeIfAbsent(pn.getPerfume().getId(), id -> new ArrayList<>()).add(pn);
            String family = pn.getNote().getMaterialFamily();
            if (family != null) {
                familyCounts.computeIfAbsent(pn.getPerfume().getId(), id -> new HashMap<>()).merge(family, 1, Integer::sum);
            }
        }
        List<PerfumeSummary> summaries = new ArrayList<>(perfumes.size());
        double[][] features = new double[perfumes.size()][];
        Map<String, Integer> byKey = new HashMap<>();
        Map<Long, Integer> indexById = new HashMap<>();
        for (int i = 0; i < perfumes.size(); i++) {
            Perfume p = perfumes.get(i);
            summaries.add(PerfumeSummary.from(p, PerfumeService.noteNames(notesById.getOrDefault(p.getId(), List.of()))));
            indexById.put(p.getId(), i);
            features[i] = TasteCalculator.l2(calculator.perfumeFeatures(familyCounts.getOrDefault(p.getId(), Map.of()),
                    split(p.getCharacter()), split(p.getSeasons())));
            byKey.put(key(p.getBrand().getName(), p.getName(), p.getConcentration()), i);
        }
        Map<String, List<Integer>> representatives = new HashMap<>();
        for (Type t : config.types()) {
            List<Integer> list = new ArrayList<>();
            for (PerfumeRef ref : t.representativePerfumes()) {
                Integer i = byKey.get(key(ref.brand(), ref.name(), ref.concentration()));
                // 관리자가 지웠거나 이름을 바꾼 대표 향수는 건너뛴다. 처음 데이터에 다 있는지는 TasteCalculatorTest가 확인한다
                if (i == null) {
                    log.warn("유형 {}의 대표 향수가 DB에 없어서 뺍니다: {}", t.id(), ref);
                } else {
                    list.add(i);
                }
            }
            representatives.put(t.id(), list);
        }
        return new Catalog(summaries, features, representatives, indexById, perfumes.stream().map(Perfume::getGender).toList());
    }

    /** 농도가 없는 향수는 DB에 null, 설정 파일에 ""로 들어 있어서 ""로 맞춘다. */
    private static String key(String brand, String name, String concentration) {
        return brand + "\n" + name + "\n" + (concentration == null ? "" : concentration);
    }

    private static List<String> split(String joined) {
        return joined == null || joined.isEmpty() ? List.of() : List.of(joined.split(";"));
    }
}
