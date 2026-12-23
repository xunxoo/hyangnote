package com.hyangnote.backend.admin;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.Brand;
import com.hyangnote.backend.perfume.BrandRepository;
import com.hyangnote.backend.perfume.Note;
import com.hyangnote.backend.perfume.NoteFeelRules;
import com.hyangnote.backend.perfume.NoteRepository;
import com.hyangnote.backend.perfume.Perfume;
import com.hyangnote.backend.perfume.Perfume.Gender;
import com.hyangnote.backend.perfume.PerfumeNames;
import com.hyangnote.backend.perfume.PerfumeNote;
import com.hyangnote.backend.perfume.PerfumeNote.Position;
import com.hyangnote.backend.perfume.PerfumeNoteRepository;
import com.hyangnote.backend.perfume.PerfumeOrder;
import com.hyangnote.backend.perfume.PerfumeRepository;
import com.hyangnote.backend.perfume.PerfumeService;
import com.hyangnote.backend.perfume.PerfumeService.Notes;
import com.hyangnote.backend.perfume.PerfumeService.PageResponse;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeDetail;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.perfume.PerfumesChanged;
import com.hyangnote.backend.perfume.ScentWords;
import com.hyangnote.backend.perfume.SimilarPerfumeService;
import com.hyangnote.backend.perfumerequest.PerfumeRequest;
import com.hyangnote.backend.perfumerequest.PerfumeRequestRepository;

/** 관리자: 추가 요청 처리, 향수 추가와 고치기, 삭제. */
@Service
public class AdminPerfumeService {

    private static final int MAX_TEXT = 100;
    private static final int MAX_URL = 500;
    private static final int MAX_NOTES = 60;
    private static final Set<String> CONCENTRATIONS = Set.of("EDP", "EDT", "Parfum", "Extrait", "Cologne", "Elixir");
    private static final List<String> SEASONS = List.of("spring", "summer", "autumn", "winter");
    private static final List<String> TIMES = List.of("day", "evening", "night");
    /** 계열, 계절, 시간대를 제안할 때 보는 향수 수 (재료가 많이 겹치는 순) */
    private static final int NEIGHBORS = 20;

    /**
     * 추가 화면의 값. 저장할 때 받고, 고칠 때 그대로 돌려준다.
     * brandId가 없으면 brandName(과 brandNameKo)으로 새 브랜드를 만든다. concentration은 모르면 null. requestId는 요청에서 왔을 때만.
     * officialUrl(향수), brandOfficialUrl(브랜드): 공식 사이트 https 주소, 비우면 지운다. brandOfficialUrl이 null이면 브랜드 주소를 그대로 둔다.
     */
    public record PerfumeForm(Long brandId, String brandName, String brandNameKo, String name, String nameKo,
            String concentration, Notes notes, Gender gender, String family, List<String> character, List<String> seasons,
            List<String> timesOfDay, boolean priority, Long requestId,
            String officialUrl, String brandOfficialUrl) {
    }

    public record RequestRow(Long id, String brand, String name, int count) {
    }

    /** 재료로 만든 제안. 겹치는 향수가 없으면 family는 null, seasons와 timesOfDay는 비어 있다. */
    public record Suggestion(List<String> character, String family, List<String> seasons, List<String> timesOfDay) {
    }

    /** 관리자 목록 한 줄. likes: 지금 찜 수 */
    public record PerfumeRow(PerfumeSummary perfume, boolean priority, long likes) {
    }

    private final PerfumeRequestRepository requestRepository;
    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;
    private final BrandRepository brandRepository;
    private final NoteRepository noteRepository;
    private final PerfumeService perfumeService;
    private final PerfumeOrder perfumeOrder;
    private final NoteFeelRules rules;
    private final ApplicationEventPublisher events;

    public AdminPerfumeService(PerfumeRequestRepository requestRepository, PerfumeRepository perfumeRepository,
            PerfumeNoteRepository perfumeNoteRepository, BrandRepository brandRepository, NoteRepository noteRepository,
            PerfumeService perfumeService, PerfumeOrder perfumeOrder, NoteFeelRules rules, ApplicationEventPublisher events) {
        this.requestRepository = requestRepository;
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
        this.brandRepository = brandRepository;
        this.noteRepository = noteRepository;
        this.perfumeService = perfumeService;
        this.perfumeOrder = perfumeOrder;
        this.rules = rules;
        this.events = events;
    }

    /** rejected: 거절한 요청만 볼지 */
    public List<RequestRow> requests(boolean rejected) {
        return requestRepository.findByRejectedAndPerfumeIdIsNullOrderByRequestCountDescIdAsc(rejected).stream()
                .map(r -> new RequestRow(r.getId(), r.getBrand(), r.getName(), r.getRequestCount())).toList();
    }

    @Transactional
    public void changeRejected(Long id, boolean rejected) {
        requestRepository.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "요청을 찾을 수 없어요.")).changeRejected(rejected);
    }

    @Transactional(readOnly = true)
    public PageResponse<PerfumeRow> perfumes(String q, int page, int size) {
        Map<Long, PerfumeOrder.Row> rows = perfumeOrder.now().stream().collect(Collectors.toMap(PerfumeOrder.Row::id, r -> r));
        PageResponse<PerfumeSummary> found = perfumeService.search(q, null, null, null, null, page, size);
        return new PageResponse<>(found.content().stream().map(p -> new PerfumeRow(p, rows.get(p.id()).priority(),
                rows.get(p.id()).likes())).toList(), page, size, found.totalElements(), found.totalPages(), found.popular());
    }

    @Transactional(readOnly = true)
    public PerfumeForm form(Long id) {
        Perfume p = find(id);
        PerfumeDetail d = perfumeService.findById(id);
        return new PerfumeForm(d.brandId(), null, null, d.name(), d.nameKo(), d.concentration(), d.notes(), p.getGender(),
                d.familyCode(), d.character(), d.seasons(), d.timesOfDay(), p.isPriority(), null,
                p.getOfficialUrl(), p.getBrand().getOfficialUrl());
    }

    /** 향 느낌은 규칙표로, 계열과 계절과 시간대는 재료가 많이 겹치는 향수들이 많이 고른 것으로. notes: 탑 → 미들 → 베이스 → 구분 없음 순 */
    @Transactional(readOnly = true)
    public Suggestion suggest(List<String> notes) {
        checkNotes(notes);
        Set<String> wanted = Set.copyOf(notes);
        Map<Long, Set<String>> notesById = perfumeNoteRepository.findAllByOrderByIdAsc().stream().collect(Collectors.groupingBy(
                pn -> pn.getPerfume().getId(), Collectors.mapping(pn -> pn.getNote().getName(), Collectors.toSet())));
        Map<Perfume, Integer> overlap = new LinkedHashMap<>();
        for (Perfume p : perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc()) {
            int shared = (int) notesById.getOrDefault(p.getId(), Set.of()).stream().filter(wanted::contains).count();
            if (shared > 0) {
                overlap.put(p, shared);
            }
        }
        // 겹치는 재료가 많은 순, 같으면 다른 재료가 적은 순
        List<Perfume> near = overlap.keySet().stream().sorted(Comparator.comparing((Perfume p) -> -overlap.get(p))
                .thenComparing(p -> notesById.get(p.getId()).size())).limit(NEIGHBORS).toList();
        Map<String, Integer> families = new HashMap<>();
        Map<String, Integer> seasons = new HashMap<>();
        Map<String, Integer> times = new HashMap<>();
        int total = 0;
        for (Perfume p : near) {
            int weight = overlap.get(p);
            total += weight;
            if (p.getFamily() != null) {
                families.merge(p.getFamily(), weight, Integer::sum);
            }
            split(p.getSeasons()).forEach(s -> seasons.merge(s, weight, Integer::sum));
            split(p.getTimesOfDay()).forEach(t -> times.merge(t, weight, Integer::sum));
        }
        String family = families.entrySet().stream()
                .max(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).orElse(null);
        int half = total;
        return new Suggestion(rules.mainFeels(notes), family,
                SEASONS.stream().filter(s -> seasons.getOrDefault(s, 0) * 2 >= half && half > 0).toList(),
                TIMES.stream().filter(t -> times.getOrDefault(t, 0) * 2 >= half && half > 0).toList());
    }

    /** 새 향수의 id. 같은 향수를 찾던 요청은 목록에서 빠진다. */
    @Transactional
    public Long create(PerfumeForm form) {
        Perfume perfume = save(null, form);
        PerfumeSummary summary = PerfumeSummary.from(perfume, List.of());
        for (PerfumeRequest r : requestRepository.findByRejectedAndPerfumeIdIsNullOrderByRequestCountDescIdAsc(false)) {
            if (r.getId().equals(form.requestId()) || PerfumeNames.same(summary, r.getBrand(), r.getName())) {
                r.added(perfume.getId());
            }
        }
        return perfume.getId();
    }

    @Transactional
    public void update(Long id, PerfumeForm form) {
        save(find(id), form);
    }

    /** DB에서 지운다. 노트 연결, 비슷한 향수, 찜, 본 기록도 같이 지워지고, 추가 요청은 다시 목록에 나온다 (V8의 ON DELETE). */
    @Transactional
    public void delete(Long id) {
        perfumeRepository.delete(find(id));
        events.publishEvent(new PerfumesChanged(true));
    }

    private Perfume save(Perfume perfume, PerfumeForm f) {
        String name = text(f.name(), "영어 이름");
        String nameKo = optional(f.nameKo(), "한글 이름");
        String concentration = f.concentration() == null || f.concentration().isEmpty() ? null : f.concentration();
        require(concentration == null || CONCENTRATIONS.contains(concentration), "종류를 다시 골라 주세요.");
        require(f.gender() != null, "성별을 골라 주세요.");
        Notes n = f.notes();
        require(n != null && n.top() != null && n.middle() != null && n.base() != null && n.unstaged() != null,
                "재료를 하나 이상 골라 주세요.");
        List<String> notes = names(n);
        checkNotes(notes);
        require(f.family() != null && SimilarPerfumeService.FAMILY_KO.containsKey(f.family()), "계열을 골라 주세요.");
        require(filled(f.character()) && f.character().stream().allMatch(ScentWords::knows), "향 느낌을 하나 이상 골라 주세요.");
        require(filled(f.seasons()) && SEASONS.containsAll(f.seasons()), "계절을 하나 이상 골라 주세요.");
        require(filled(f.timesOfDay()) && TIMES.containsAll(f.timesOfDay()), "시간대를 하나 이상 골라 주세요.");

        String officialUrl = url(f.officialUrl(), "향수 공식 주소");
        String brandOfficialUrl = url(f.brandOfficialUrl(), "브랜드 공식 주소");

        Brand brand = brand(f);
        Long id = perfume == null ? null : perfume.getId();
        if (perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc().stream().anyMatch(p -> !p.getId().equals(id)
                && p.getBrand().getId().equals(brand.getId()) && Objects.equals(p.getConcentration(), concentration)
                && (PerfumeNames.squash(p.getName()).equals(PerfumeNames.squash(name)) || nameKo != null
                        && PerfumeNames.squash(p.getNameKo()).equals(PerfumeNames.squash(nameKo))))) {
            throw error(HttpStatus.CONFLICT, "같은 브랜드, 이름, 종류의 향수가 이미 있어요.");
        }

        if (f.brandOfficialUrl() != null) {
            brand.changeOfficialUrl(brandOfficialUrl);
        }
        Set<String> character = new LinkedHashSet<>(f.character());
        Perfume target = perfume == null ? new Perfume(brand, name, concentration, null, null) : perfume;
        Notes before = perfume == null ? new Notes(List.of(), List.of(), List.of(), List.of()) : perfumeService.findById(id).notes();
        boolean sameFeels = character.equals(split(target.getCharacter()));
        String contained = target.getContainedFeels();
        if (!sameFeels || !Set.copyOf(names(before)).equals(Set.copyOf(notes))) {
            Set<String> feels = new LinkedHashSet<>(character);
            feels.addAll(rules.feels(notes));
            contained = String.join(";", feels);
        }
        boolean similarity = perfume == null || !before.equals(n) || !f.family().equals(target.getFamily())
                || !brand.getId().equals(target.getBrand().getId()) || !name.equals(target.getName());
        // 향 느낌을 고치면 상담용으로 따로 고쳐 둔 주된 향 대신 새로 고른 것을 쓴다
        target.edit(brand, name, nameKo, concentration, f.gender(), f.family(), String.join(";", character),
                String.join(";", new LinkedHashSet<>(f.seasons())),
                String.join(";", TIMES.stream().filter(f.timesOfDay()::contains).toList()), f.priority(), contained,
                sameFeels ? target.getMainFeels() : null, officialUrl);
        Perfume saved = perfumeRepository.saveAndFlush(target);
        if (!before.equals(n)) {
            perfumeNoteRepository.deleteByPerfumeId(saved.getId());
            saveNotes(saved, n.top(), Position.TOP);
            saveNotes(saved, n.middle(), Position.MIDDLE);
            saveNotes(saved, n.base(), Position.BASE);
            saveNotes(saved, n.unstaged(), Position.UNSTAGED);
        }
        events.publishEvent(new PerfumesChanged(similarity));
        return saved;
    }

    private void saveNotes(Perfume perfume, List<String> names, Position position) {
        for (String name : new LinkedHashSet<>(names)) {
            Note note = noteRepository.findByName(name).orElseGet(() -> {
                Note created = new Note(name);
                created.changeMaterialFamily(rules.find(name).materialFamily());
                return noteRepository.save(created);
            });
            perfumeNoteRepository.save(new PerfumeNote(perfume, note, position));
        }
    }

    /** 고른 브랜드. 새로 적었어도 영어나 한글 이름이 같은 브랜드가 있으면 그것을 쓴다. */
    private Brand brand(PerfumeForm f) {
        if (f.brandId() != null) {
            return brandRepository.findById(f.brandId()).orElseThrow(() -> error(HttpStatus.BAD_REQUEST, "브랜드를 다시 골라 주세요."));
        }
        String name = text(f.brandName(), "브랜드");
        String nameKo = optional(f.brandNameKo(), "브랜드 한글 이름");
        Set<String> typed = new HashSet<>(List.of(PerfumeNames.squash(name)));
        if (nameKo != null) {
            typed.add(PerfumeNames.squash(nameKo));
        }
        return brandRepository.findAll().stream().filter(b -> typed.contains(PerfumeNames.squash(b.getName()))
                || typed.contains(PerfumeNames.squash(b.getNameKo()))).findFirst().orElseGet(() -> {
                    Brand created = new Brand(name);
                    created.changeNameKo(nameKo);
                    return brandRepository.save(created);
                });
    }

    private Perfume find(Long id) {
        return perfumeRepository.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "향수를 찾을 수 없어요."));
    }

    private static List<String> names(Notes n) {
        return Stream.of(n.top(), n.middle(), n.base(), n.unstaged()).flatMap(Collection::stream).toList();
    }

    private static Set<String> split(String joined) {
        return joined == null || joined.isEmpty() ? Set.of() : Set.of(joined.split(";"));
    }

    private void checkNotes(List<String> notes) {
        require(filled(notes) && notes.size() <= MAX_NOTES, "재료를 하나 이상, " + MAX_NOTES + "개까지 골라 주세요.");
        require(notes.stream().allMatch(n -> rules.find(n) != null), "재료는 목록에 있는 것만 고를 수 있어요.");
    }

    private static boolean filled(List<String> values) {
        return values != null && !values.isEmpty() && values.stream().allMatch(Objects::nonNull);
    }

    private static String text(String raw, String label) {
        String s = optional(raw, label);
        require(s != null, label + "을(를) 적어 주세요.");
        return s;
    }

    private static String optional(String raw, String label) {
        String s = PerfumeNames.clean(raw);
        require(s.length() <= MAX_TEXT, label + "은(는) " + MAX_TEXT + "자까지 적을 수 있어요.");
        return s.isEmpty() ? null : s;
    }

    /** 비어 있으면 null. https 주소만 받는다. */
    private static String url(String raw, String label) {
        String s = raw == null ? "" : raw.strip();
        if (s.isEmpty()) {
            return null;
        }
        require(s.length() <= MAX_URL, label + "는 " + MAX_URL + "자까지 적을 수 있어요.");
        try {
            URI uri = new URI(s);
            require(s.startsWith("https://") && uri.getHost() != null && uri.getUserInfo() == null, label + "는 https://로 시작하는 주소만 적을 수 있어요.");
        } catch (URISyntaxException e) {
            throw error(HttpStatus.BAD_REQUEST, label + "를 다시 확인해 주세요.");
        }
        return s;
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw error(HttpStatus.BAD_REQUEST, message);
        }
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
