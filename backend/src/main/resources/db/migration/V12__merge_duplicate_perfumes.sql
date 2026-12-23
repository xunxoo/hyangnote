-- 이름만 다르고 같은 향수를 하나로 합친다. 두 향수가 모두 있을 때만 하므로 빈 DB에서는 바뀌는 줄이 없다.
CREATE TEMPORARY TABLE merged ON COMMIT DROP AS
SELECT d.id AS old_id, k.id AS keep_id
FROM (VALUES
    ('Le Labo', 'Noir 29', 'Thé Noir 29'),
    ('Jean Paul Gaultier', 'Divine', 'Gaultier Divine')
) AS v (brand, old_name, keep_name)
JOIN brand b ON b.name = v.brand
JOIN perfume d ON d.brand_id = b.id AND d.name = v.old_name AND d.concentration = 'EDP'
JOIN perfume k ON k.brand_id = b.id AND k.name = v.keep_name AND k.concentration = 'EDP';

-- 찜, 관심 없음, 가진 향수: 남기는 향수에 이미 있으면 그것을 두고, 옮기지 않은 줄은 아래에서 향수와 함께 지워진다
UPDATE perfume_reaction r SET perfume_id = m.keep_id FROM merged m
WHERE r.perfume_id = m.old_id
  AND NOT EXISTS (SELECT 1 FROM perfume_reaction x WHERE x.user_id = r.user_id AND x.perfume_id = m.keep_id);
UPDATE owned_perfume o SET perfume_id = m.keep_id FROM merged m
WHERE o.perfume_id = m.old_id
  AND NOT EXISTS (SELECT 1 FROM owned_perfume x WHERE x.user_id = o.user_id AND x.perfume_id = m.keep_id);
UPDATE perfume_view v SET perfume_id = m.keep_id FROM merged m WHERE v.perfume_id = m.old_id;
UPDATE perfume_request q SET perfume_id = m.keep_id FROM merged m WHERE q.perfume_id = m.old_id;

-- 비슷한 향수를 비워 두면 서버가 켜질 때 남은 향수로 다시 계산한다
DELETE FROM similar_perfume WHERE EXISTS (SELECT 1 FROM merged);
DELETE FROM perfume p USING merged m WHERE p.id = m.old_id;
