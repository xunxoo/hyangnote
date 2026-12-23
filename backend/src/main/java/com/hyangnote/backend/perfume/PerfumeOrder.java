package com.hyangnote.backend.perfume;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

/**
 * 향수를 보여주는 순서. 향수 찾기, 메인, 브랜드 화면, 취향 정보가 없을 때의 추천, 향 상담(조건이 똑같이 맞을 때)이 모두 이것만 쓴다.
 * 찜 많은 순(app.popular-min-likes보다 적으면 0개로 본다) → 먼저 추천 → 한국 날짜마다 바뀌는 섞기.
 * 추가한 순서(id)로는 앞뒤가 정해지지 않고, 같은 날에는 순서가 같아서 페이지를 넘겨도 겹치거나 빠지지 않는다.
 */
@Component
public class PerfumeOrder {

    /** likes: 지금 찜 수 (기준보다 적어도 그대로) */
    public record Row(Long id, boolean priority, long likes) {
    }

    private final PerfumeRepository perfumeRepository;
    private final int minLikes;
    private final Clock clock;

    public PerfumeOrder(PerfumeRepository perfumeRepository, @Value("${app.popular-min-likes}") int minLikes, Clock clock) {
        this.perfumeRepository = perfumeRepository;
        this.minLikes = minLikes;
        this.clock = clock;
    }

    /** 모든 향수를 지금 순서대로 */
    public List<Row> now() {
        return sort(perfumeRepository.countLikes().stream().map(r -> new Row(r.getId(), r.getPriority(), r.getLikes())).toList(),
                minLikes, LocalDate.now(clock));
    }

    /** 찜 수를 셀 만큼 찜이 모였는지 */
    public boolean popular(Row row) {
        return row.likes() >= minLikes;
    }

    public static List<Row> sort(List<Row> rows, int minLikes, LocalDate day) {
        Map<Long, String> shuffle = rows.stream().collect(Collectors.toMap(Row::id,
                r -> DigestUtils.md5DigestAsHex((day + ":" + r.id()).getBytes(StandardCharsets.UTF_8))));
        return rows.stream().sorted(Comparator.comparing((Row r) -> r.likes() >= minLikes ? -r.likes() : 0L)
                .thenComparing(r -> !r.priority()).thenComparing(r -> shuffle.get(r.id()))).toList();
    }
}
