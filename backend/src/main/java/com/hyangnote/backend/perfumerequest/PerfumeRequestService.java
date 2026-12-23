package com.hyangnote.backend.perfumerequest;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.hyangnote.backend.perfume.PerfumeNames;
import com.hyangnote.backend.perfume.PerfumeService.PerfumeSummary;
import com.hyangnote.backend.taste.TasteService;

/** 향수 추가 요청 받기. 하루 한도는 향 상담처럼 메모리에만 세고, DB에는 브랜드, 이름, 횟수만 남긴다. */
@Service
public class PerfumeRequestService {

    private final PerfumeRequestRepository repository;
    private final TasteService tasteService;
    private final Clock clock;
    private final int visitorDailyLimit;
    private final int dailyLimit;

    // shortcut: 하루 횟수는 메모리에만 센다. 서버를 다시 켜면 0이 되고 서버가 여러 대면 따로 센다. 여러 대로 늘리면 Redis로 옮긴다
    private LocalDate day;
    private final Map<String, Set<String>> sentToday = new HashMap<>();
    private int total;

    public PerfumeRequestService(PerfumeRequestRepository repository, TasteService tasteService, Clock clock,
            @Value("${app.perfume-request.visitor-daily-limit}") int visitorDailyLimit,
            @Value("${app.perfume-request.daily-limit}") int dailyLimit) {
        this.repository = repository;
        this.tasteService = tasteService;
        this.clock = clock;
        this.visitorDailyLimit = visitorDailyLimit;
        this.dailyLimit = dailyLimit;
    }

    /**
     * 요청을 저장한다. 이미 있는 향수면 저장하지 않고 그 향수(종류가 여러 개면 모두)를 돌려준다. 저장했으면 빈 목록.
     * 한 사람이 같은 요청을 하루에 여러 번 보내면 한 번만 센다. 한도를 넘으면 429.
     * synchronized: 같은 사람이 동시에 보내도 한도를 넘지 않게 (서버 전체 한도가 작아서 줄을 세워도 된다)
     */
    public synchronized List<PerfumeSummary> submit(String brand, String name, String visitorKey) {
        TasteService.Catalog catalog = tasteService.catalog();
        List<PerfumeSummary> existing = catalog.perfumes().stream().filter(p -> PerfumeNames.same(p, brand, name)).toList();
        if (!existing.isEmpty()) {
            return existing;
        }
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            sentToday.clear();
            total = 0;
        }
        String key = PerfumeNames.key(catalog.perfumes(), brand, name);
        Set<String> sent = sentToday.getOrDefault(visitorKey, Set.of());
        if (sent.contains(key)) {
            return List.of();
        }
        if (sent.size() >= visitorDailyLimit || total >= dailyLimit) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        // 관리자가 다른 이름으로 추가한 요청이면 그 향수를 알려 준다
        Integer added = repository.findByRequestKey(key).map(PerfumeRequest::getPerfumeId).map(catalog.indexById()::get)
                .orElse(null);
        if (added != null) {
            return List.of(catalog.perfumes().get(added));
        }
        repository.add(key, brand, name);
        sentToday.computeIfAbsent(visitorKey, v -> new HashSet<>()).add(key);
        total++;
        return List.of();
    }
}
