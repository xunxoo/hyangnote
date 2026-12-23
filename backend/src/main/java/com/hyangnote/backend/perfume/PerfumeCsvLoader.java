package com.hyangnote.backend.perfume;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hyangnote.backend.perfume.Perfume.Gender;
import com.hyangnote.backend.perfume.PerfumeNote.Position;

/**
 * DB에 향수가 하나도 없을 때만 data/의 CSV로 처음 향수를 채운다. 하나라도 있으면 DB가 기준이라 아무것도 하지 않는다.
 * perfumes.csv(향수와 노트), consult_pool.csv(성별, 먼저 추천, 직접 고친 주된 향), perfume_contains.csv(들어 있는 향),
 * notes_dictionary.csv(노트 묶음), brand_urls.csv(브랜드 공식 사이트)를 읽는다. 비슷한 향수 계산이 이 데이터를 쓰므로 먼저 실행한다(@Order).
 */
@Component
@Order(1)
public class PerfumeCsvLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PerfumeCsvLoader.class);

    private final BrandRepository brandRepository;
    private final NoteRepository noteRepository;
    private final PerfumeRepository perfumeRepository;
    private final PerfumeNoteRepository perfumeNoteRepository;

    public PerfumeCsvLoader(BrandRepository brandRepository, NoteRepository noteRepository,
            PerfumeRepository perfumeRepository, PerfumeNoteRepository perfumeNoteRepository) {
        this.brandRepository = brandRepository;
        this.noteRepository = noteRepository;
        this.perfumeRepository = perfumeRepository;
        this.perfumeNoteRepository = perfumeNoteRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        if (perfumeRepository.count() > 0) {
            return;
        }
        try (Reader perfumes = open("data/perfumes.csv"); Reader pool = open("data/consult_pool.csv");
                Reader contains = open("data/perfume_contains.csv"); Reader dictionary = open("data/notes_dictionary.csv");
                Reader brandUrls = open("data/brand_urls.csv")) {
            log.info("향수가 없어서 CSV로 채웁니다: {}개", load(perfumes));
            loadConsultValues(pool, contains);
            loadNoteGroups(dictionary);
            loadBrandUrls(brandUrls);
        }
    }

    private static Reader open(String path) throws IOException {
        return new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8);
    }

    /** CSV의 향수와 노트를 저장하고, 저장한 개수를 돌려준다. 브랜드+이름+농도가 같은 줄은 처음 것만 넣는다. */
    @Transactional
    public int load(Reader reader) throws IOException {
        int added = 0;
        for (Map<String, String> row : rows(reader)) {
            String brandName = value(row, "brand");
            String name = value(row, "name");
            if (brandName == null || name == null) {
                log.warn("브랜드나 이름이 비어 있어서 건너뜁니다: {}", row);
                continue;
            }
            Integer releaseYear;
            try {
                String year = value(row, "release_year");
                releaseYear = year == null ? null : Integer.valueOf(year);
            } catch (NumberFormatException e) {
                log.warn("출시 연도가 숫자가 아니라서 건너뜁니다: {}", row);
                continue;
            }
            String concentration = value(row, "concentration");
            Brand brand = brandRepository.findByName(brandName)
                    .orElseGet(() -> brandRepository.save(new Brand(brandName)));
            if (perfumeRepository.findByBrandAndNameAndConcentration(brand, name, concentration).isPresent()) {
                continue;
            }
            brand.changeNameKo(value(row, "brand_ko"));
            Perfume perfume = new Perfume(brand, name, concentration, releaseYear, value(row, "source_url"));
            perfume.changeNameKo(value(row, "name_ko"));
            String character = value(row, "character");
            perfume.updateProfile(value(row, "family"), value(row, "secondary_family"), character, value(row, "seasons"),
                    value(row, "times_of_day"), value(row, "description"));
            perfume.changeContainedFeels(character == null ? "" : character);
            perfumeRepository.save(perfume);
            saveNotes(perfume, row.getOrDefault("top_notes", ""), Position.TOP);
            saveNotes(perfume, row.getOrDefault("middle_notes", ""), Position.MIDDLE);
            saveNotes(perfume, row.getOrDefault("base_notes", ""), Position.BASE);
            saveNotes(perfume, row.getOrDefault("unstaged_notes", ""), Position.UNSTAGED);
            added++;
        }
        return added;
    }

    /** 성별(확신이 낮으면 공용), 먼저 추천, 직접 고친 주된 향, 들어 있는 향을 채운다. */
    @Transactional
    public void loadConsultValues(Reader pool, Reader contains) throws IOException {
        Map<String, Perfume> byKey = new HashMap<>();
        for (Perfume p : perfumeRepository.findAllByOrderByBrandNameAscNameAscConcentrationAsc()) {
            byKey.put(key(p.getBrand().getName(), p.getName(), p.getConcentration()), p);
        }
        for (Map<String, String> row : rows(pool)) {
            Perfume p = byKey.get(key(row));
            if (p != null) {
                p.updateConsultValues(row.get("confidence").equals("high")
                        ? Gender.valueOf(row.get("gender").toUpperCase(Locale.ROOT)) : Gender.UNISEX,
                        row.get("priority").equals("1"), value(row, "main_feels"));
            }
        }
        for (Map<String, String> row : rows(contains)) {
            Perfume p = byKey.get(key(row));
            if (p != null) {
                p.changeContainedFeels(row.get("contains"));
            }
        }
    }

    private static String key(Map<String, String> row) {
        return key(row.get("brand"), row.get("name"), value(row, "concentration"));
    }

    private static String key(String brand, String name, String concentration) {
        return brand + "\t" + name + "\t" + concentration;
    }

    /** 사전(english,korean,material_family)을 읽어 DB 노트의 묶음을 채운다. */
    @Transactional
    public void loadNoteGroups(Reader reader) throws IOException {
        Map<String, String> groupByNote = new HashMap<>();
        rows(reader).forEach(row -> groupByNote.put(row.get("korean"), row.get("material_family")));
        for (Note note : noteRepository.findAll()) {
            if (groupByNote.containsKey(note.getName())) {
                note.changeMaterialFamily(groupByNote.get(note.getName()));
            }
        }
    }

    /** 브랜드 공식 사이트 주소(brand,official_url)를 채운다. DB에 없는 브랜드는 건너뛴다. */
    @Transactional
    public void loadBrandUrls(Reader reader) throws IOException {
        for (Map<String, String> row : rows(reader)) {
            brandRepository.findByName(row.get("brand")).ifPresent(b -> b.changeOfficialUrl(row.get("official_url")));
        }
    }

    /** CSV를 읽어 줄마다 열 이름 → 값. 첫 줄이 열 이름이다. 열 수가 맞지 않는 줄은 경고만 남기고 건너뛴다. */
    public static List<Map<String, String>> rows(Reader reader) throws IOException {
        BufferedReader br = new BufferedReader(reader);
        List<String> header = splitCsvLine(br.readLine());
        List<Map<String, String>> rows = new ArrayList<>();
        String line;
        while ((line = br.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            List<String> cols = splitCsvLine(line);
            if (cols.size() != header.size()) {
                log.warn("열이 {}개가 아니라 {}개라서 건너뜁니다: {}", header.size(), cols.size(), line);
                continue;
            }
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < cols.size(); i++) {
                row.put(header.get(i), cols.get(i).trim());
            }
            rows.add(row);
        }
        return rows;
    }

    /** 빈 칸이나 없는 열이면 null */
    private static String value(Map<String, String> row, String column) {
        String s = row.get(column);
        return s == null || s.isEmpty() ? null : s;
    }

    private void saveNotes(Perfume perfume, String notes, Position position) {
        // 같은 칸에 같은 노트가 두 번 적혀 있어도 한 번만 저장한다 (unique 제약 위반 방지).
        List<String> names = new ArrayList<>();
        for (String raw : notes.split(";")) {
            String noteName = raw.trim();
            if (!noteName.isEmpty() && !names.contains(noteName)) {
                names.add(noteName);
            }
        }
        for (String noteName : names) {
            Note note = noteRepository.findByName(noteName)
                    .orElseGet(() -> noteRepository.save(new Note(noteName)));
            perfumeNoteRepository.save(new PerfumeNote(perfume, note, position));
        }
    }

    /**
     * CSV 한 줄을 쉼표로 나눈다. 큰따옴표로 감싼 칸 안의 쉼표는 나누지 않고, "" 는 " 한 글자로 읽는다.
     * shortcut: 칸 안의 줄바꿈은 지원하지 않음. 그런 데이터가 생기면 CSV 라이브러리로 바꾼다.
     */
    public static List<String> splitCsvLine(String line) {
        List<String> cols = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                cols.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        cols.add(cur.toString());
        return cols;
    }
}
