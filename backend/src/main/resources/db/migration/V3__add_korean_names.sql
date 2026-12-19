-- 한국 사용자를 위한 한글 이름 (예: Le Labo → 르라보, Santal 33 → 상탈 33).
-- 값은 서버가 시작될 때 perfumes.csv의 brand_ko, name_ko 열에서 채운다.

ALTER TABLE brand ADD COLUMN name_ko VARCHAR(255);
ALTER TABLE perfume ADD COLUMN name_ko VARCHAR(255);
