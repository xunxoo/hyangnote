package com.hyangnote.backend.perfume;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hyangnote.backend.perfume.PerfumeNote.Position;

/**
 * 서버가 시작될 때 data/perfumes.csv를 읽어서 DB에 넣는다.
 * 이미 있는 향수(브랜드+이름+농도가 같은 것)는 새로 만들지 않으므로 서버를 여러 번 켜도 중복되지 않는다.
 * 이미 있는 향수는 향 정보(계열, 향 느낌, 계절, 시간대, 설명)와 한글 이름만 CSV 값으로 맞춘다. 노트는 고치지 않는다.
 * 이어서 data/notes_dictionary.csv의 material_family로 노트 묶음을 채운다.
 * 비슷한 향수 계산(SimilarPerfumeService)이 이 데이터를 쓰므로 먼저 실행한다(@Order).
 */
@Component
@Order(1)
public class PerfumeCsvLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PerfumeCsvLoader.class);
    private static final String CSV_PATH = "data/perfumes.csv";
    private static final String DICTIONARY_PATH = "data/notes_dictionary.csv";
    private static final int OLD_COLUMNS = 9;       // 향 정보 열이 생기기 전 형식
    private static final int PROFILE_COLUMNS = 16;  // 한글 이름 열이 생기기 전 형식
    private static final int COLUMNS = 18;          // 끝의 brand_ko, name_ko까지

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
        ClassPathResource resource = new ClassPathResource(CSV_PATH);
        if (!resource.exists()) {
            log.warn("{} 파일이 없어서 향수 데이터를 불러오지 않았습니다.", CSV_PATH);
            return;
        }
        try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
            int added = load(reader);
            log.info("향수 CSV 불러오기 완료: 새로 추가 {}개", added);
        }
        ClassPathResource dictionary = new ClassPathResource(DICTIONARY_PATH);
        if (dictionary.exists()) {
            try (Reader reader = new InputStreamReader(dictionary.getInputStream(), StandardCharsets.UTF_8)) {
                log.info("노트 묶음 채우기 완료: 바뀐 노트 {}개", loadNoteGroups(reader));
            }
        }
    }

    /** CSV를 읽어 새 향수는 저장하고 있던 향수는 향 정보만 맞춘 뒤, 새로 저장한 개수를 돌려준다. */
    @Transactional
    public int load(Reader reader) throws IOException {
        BufferedReader br = new BufferedReader(reader);
        String header = br.readLine(); // 첫 줄은 열 이름이라 건너뛴다
        if (header == null) {
            return 0;
        }
        int added = 0;
        int lineNo = 1;
        String line;
        while ((line = br.readLine()) != null) {
            lineNo++;
            if (line.isBlank()) {
                continue;
            }
            List<String> cols = splitCsvLine(line);
            if (cols.size() != COLUMNS && cols.size() != PROFILE_COLUMNS && cols.size() != OLD_COLUMNS) {
                // 잘못된 줄 하나 때문에 서버 전체가 안 뜨면 곤란하므로 경고만 남기고 넘어간다.
                log.warn("perfumes.csv {}번째 줄: 열이 {}개가 아니라 {}개라서 건너뜁니다.", lineNo, COLUMNS, cols.size());
                continue;
            }
            String brandName = blankToNull(cols.get(0));
            String name = blankToNull(cols.get(1));
            if (brandName == null || name == null) {
                log.warn("perfumes.csv {}번째 줄: 브랜드나 이름이 비어 있어서 건너뜁니다.", lineNo);
                continue;
            }
            Integer releaseYear;
            try {
                String year = blankToNull(cols.get(3));
                releaseYear = year == null ? null : Integer.valueOf(year);
            } catch (NumberFormatException e) {
                log.warn("perfumes.csv {}번째 줄: 출시 연도 '{}'가 숫자가 아니라서 건너뜁니다.", lineNo, cols.get(3));
                continue;
            }
            String concentration = blankToNull(cols.get(2));

            Brand brand = brandRepository.findByName(brandName)
                    .orElseGet(() -> brandRepository.save(new Brand(brandName)));
            if (cols.size() >= COLUMNS) {
                brand.changeNameKo(blankToNull(cols.get(16)));
            }
            Perfume existing = perfumeRepository.findByBrandAndNameAndConcentration(brand, name, concentration)
                    .orElse(null);
            if (existing != null) {
                if (!existing.isAddedByAdmin()) {   // 관리자가 직접 추가한 향수는 나중에 CSV에 들어와도 덮어쓰지 않는다
                    updateProfile(existing, cols, lineNo);   // 값이 같으면 JPA가 UPDATE를 보내지 않는다
                }
                continue;
            }
            Perfume perfume = perfumeRepository.save(
                    new Perfume(brand, name, concentration, releaseYear, blankToNull(cols.get(8))));
            updateProfile(perfume, cols, lineNo);
            saveNotes(perfume, cols.get(4), Position.TOP);
            saveNotes(perfume, cols.get(5), Position.MIDDLE);
            saveNotes(perfume, cols.get(6), Position.BASE);
            saveNotes(perfume, cols.get(7), Position.UNSTAGED);
            added++;
        }
        return added;
    }

    private static void updateProfile(Perfume perfume, List<String> cols, int lineNo) {
        if (cols.size() >= COLUMNS) {
            perfume.changeNameKo(blankToNull(cols.get(17)));
        }
        if (cols.size() < PROFILE_COLUMNS) {
            return;
        }
        Integer popularityRank = null;
        String rank = blankToNull(cols.get(15));
        try {
            popularityRank = rank == null ? null : Integer.valueOf(rank);
        } catch (NumberFormatException e) {
            // 순위 하나가 잘못됐다고 향수를 빼지는 않는다. 순위 없음으로 저장한다.
            log.warn("perfumes.csv {}번째 줄: 인기 순위 '{}'가 숫자가 아니라서 비워 둡니다.", lineNo, rank);
        }
        perfume.updateProfile(blankToNull(cols.get(9)), blankToNull(cols.get(10)), blankToNull(cols.get(11)),
                blankToNull(cols.get(12)), blankToNull(cols.get(13)), blankToNull(cols.get(14)), popularityRank);
    }

    /** 사전(english,korean,material_family)을 읽어 DB 노트의 묶음을 맞추고, 바뀐 노트 수를 돌려준다. */
    @Transactional
    public int loadNoteGroups(Reader reader) throws IOException {
        BufferedReader br = new BufferedReader(reader);
        List<String> header = splitCsvLine(String.valueOf(br.readLine()));
        int koreanCol = header.indexOf("korean");
        int groupCol = header.indexOf("material_family");
        if (koreanCol < 0 || groupCol < 0) {
            log.warn("notes_dictionary.csv에 korean 또는 material_family 열이 없어서 노트 묶음을 채우지 않았습니다.");
            return 0;
        }
        Map<String, String> groupByNote = new HashMap<>();
        String line;
        while ((line = br.readLine()) != null) {
            List<String> cols = splitCsvLine(line);
            if (cols.size() > Math.max(koreanCol, groupCol)) {
                groupByNote.put(cols.get(koreanCol).trim(), blankToNull(cols.get(groupCol)));
            }
        }
        int changed = 0;
        for (Note note : noteRepository.findAll()) {
            String group = groupByNote.get(note.getName());
            if (group != null && !group.equals(note.getMaterialFamily())) {
                note.changeMaterialFamily(group);
                changed++;
            }
        }
        return changed;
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
