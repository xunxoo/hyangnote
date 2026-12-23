-- Annick Goutal은 지금 Goutal Paris다. 관리자가 이미 바꾼 주소는 그대로 둔다. data/brand_urls.csv와 같은 값.
UPDATE brand
SET official_url = 'https://www.goutalparis.com/'
WHERE name = 'Annick Goutal' AND official_url = 'https://www.annickgoutal.com/';
