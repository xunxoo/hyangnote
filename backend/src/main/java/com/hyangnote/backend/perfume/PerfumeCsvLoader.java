package com.hyangnote.backend.perfume;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.hyangnote.backend.perfume.PerfumeNote.Position;

/**
 * 서버가 시작될 때 data/perfumes.csv를 읽어서 DB에 넣는다.
 * 이미 있는 향수(브랜드+이름+농도가 같은 것)는 건너뛰므로 서버를 여러 번 켜도 중복되지 않는다.
 * 주의: 이미 들어간 향수의 CSV 내용을 고쳐도 DB에는 반영되지 않는다(새 향수만 추가).
 */
@Component
public class PerfumeCsvLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PerfumeCsvLoader.class);
    private static final String CSV_PATH = "data/perfumes.csv";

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
    }

    /** CSV를 읽어 새 향수만 저장하고, 새로 저장한 개수를 돌려준다. */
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
            if (cols.size() != 9) {
                // 잘못된 줄 하나 때문에 서버 전체가 안 뜨면 곤란하므로 경고만 남기고 넘어간다.
                log.warn("perfumes.csv {}번째 줄: 열이 9개가 아니라 {}개라서 건너뜁니다.", lineNo, cols.size());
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
            if (perfumeRepository.existsByBrandAndNameAndConcentration(brand, name, concentration)) {
                continue;
            }
            Perfume perfume = perfumeRepository.save(
                    new Perfume(brand, name, concentration, releaseYear, blankToNull(cols.get(8))));
            saveNotes(perfume, cols.get(4), Position.TOP);
            saveNotes(perfume, cols.get(5), Position.MIDDLE);
            saveNotes(perfume, cols.get(6), Position.BASE);
            saveNotes(perfume, cols.get(7), Position.UNSTAGED);
            added++;
        }
        return added;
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
    static List<String> splitCsvLine(String line) {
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
