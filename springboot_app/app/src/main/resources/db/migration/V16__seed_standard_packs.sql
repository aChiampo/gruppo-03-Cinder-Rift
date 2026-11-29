CREATE TEMPORARY TABLE standard_pack_seeds (
    expansion_code varchar PRIMARY KEY,
    pack_name varchar NOT NULL,
    description varchar NOT NULL
) ON COMMIT DROP;

INSERT INTO standard_pack_seeds VALUES
    ('CR01', 'Pacchetto Standard CR01', 'Cinque carte: tre comuni garantite, uno slot rara o superiore e uno slot bonus.'),
    ('CR02', 'Pacchetto Standard CR02', 'Cinque carte: tre comuni garantite, uno slot rara o superiore e uno slot bonus.');

INSERT INTO slot_pull_type (description) VALUES
    ('Tre comuni garantite'),
    ('Slot rara o superiore'),
    ('Slot bonus');

INSERT INTO type_pull_rate (id_slot_pull_type, id_rarity, probability)
SELECT t.id, r.id,
       CASE
           WHEN t.description = 'Tre comuni garantite' AND r.code = 'COMMON' THEN 100.0000
           WHEN t.description = 'Slot rara o superiore' AND r.code = 'RARE' THEN 80.0000
           WHEN t.description = 'Slot rara o superiore' AND r.code = 'EPIC' THEN 18.0000
           WHEN t.description = 'Slot rara o superiore' AND r.code = 'LEGENDARY' THEN 2.0000
           WHEN t.description = 'Slot bonus' AND r.code = 'COMMON' THEN 70.0000
           WHEN t.description = 'Slot bonus' AND r.code = 'RARE' THEN 22.0000
           WHEN t.description = 'Slot bonus' AND r.code = 'EPIC' THEN 7.0000
           WHEN t.description = 'Slot bonus' AND r.code = 'LEGENDARY' THEN 1.0000
           ELSE 0.0000
       END
FROM slot_pull_type t
CROSS JOIN rarities r
WHERE t.description IN ('Tre comuni garantite', 'Slot rara o superiore', 'Slot bonus')
  AND r.code IN ('COMMON', 'RARE', 'EPIC', 'LEGENDARY');

WITH rarity_slots AS (
    SELECT *
    FROM (VALUES
        (1, 'COMMON', 1),
        (2, 'COMMON', 2),
        (3, 'COMMON', 3),
        (4, 'RARE', 1),
        (5, 'LEGENDARY', 1)
    ) AS slot(slot_position, rarity_code, card_rank)
),
sample_requirements AS (
    SELECT p.expansion_code, s.rarity_code, max(s.card_rank) AS sample_count
    FROM standard_pack_seeds p
    CROSS JOIN rarity_slots s
    GROUP BY p.expansion_code, s.rarity_code
),
ranked_cards AS (
    SELECT p.expansion_code, requirement.rarity_code, c.id,
           row_number() OVER (
               PARTITION BY p.expansion_code, requirement.rarity_code ORDER BY c.name, c.id
           ) AS rarity_rank
    FROM standard_pack_seeds p
    JOIN sample_requirements requirement ON requirement.expansion_code = p.expansion_code
    JOIN expansions e ON e.code = p.expansion_code
    JOIN cards c ON c.id_expansion = e.id AND NOT c.is_deleted
    JOIN rarities r ON r.id = c.id_rarity AND r.code = requirement.rarity_code AND NOT r.is_deleted
),
selected_cards AS (
    SELECT p.expansion_code, s.slot_position, ranked.id
    FROM standard_pack_seeds p
    CROSS JOIN rarity_slots s
    JOIN ranked_cards ranked
        ON ranked.expansion_code = p.expansion_code
        AND ranked.rarity_code = s.rarity_code
        AND ranked.rarity_rank = s.card_rank
),
example_cards AS (
    SELECT p.expansion_code, s.slot_position,
           jsonb_build_object(
               'id', c.id,
               'name', c.name,
               'faction', CASE WHEN f.id IS NULL THEN 'null'::jsonb
                   ELSE jsonb_build_object('id', f.id, 'code', f.code, 'name', f.name) END,
               'rarity', CASE WHEN r.id IS NULL THEN 'null'::jsonb
                   ELSE jsonb_build_object('id', r.id, 'code', r.code, 'name', r.name) END,
               'energyCost', c.energy_cost,
               'attack', c.value_atk,
               'defense', c.value_def,
               'power', c.power,
               'type', CASE WHEN t.id IS NULL THEN 'null'::jsonb
                   ELSE jsonb_build_object('id', t.id, 'code', t.code, 'name', t.name) END,
               'expansion', CASE WHEN e.id IS NULL THEN 'null'::jsonb
                   ELSE jsonb_build_object('id', e.id, 'code', e.code, 'name', e.name) END,
               'artworks', COALESCE((
                   SELECT jsonb_agg(jsonb_build_object(
                       'cardArtId', a.id_art, 'artCode', a.art_code, 'imageUrl', a.url_card_art
                   ) ORDER BY a.art_code)
                   FROM cards_arts a WHERE a.id_card = c.id
               ), '[]'::jsonb)
           ) AS card
    FROM standard_pack_seeds p
    JOIN selected_cards s ON s.expansion_code = p.expansion_code
    JOIN cards c ON c.id = s.id
    LEFT JOIN factions f ON f.id = c.id_faction AND NOT f.is_deleted
    LEFT JOIN rarities r ON r.id = c.id_rarity AND NOT r.is_deleted
    LEFT JOIN card_types t ON t.id = c.id_type AND NOT t.is_deleted
    LEFT JOIN expansions e ON e.id = c.id_expansion AND NOT e.is_deleted
),
pack_examples AS (
    SELECT expansion_code,
           jsonb_object_agg('card' || slot_position, card ORDER BY slot_position) AS example_pull
    FROM example_cards
    GROUP BY expansion_code
)
INSERT INTO packs (
    id_artwork_pull_rates, pack_name, pack_description, pack_price, is_acquirable,
    pack_image_url, allowed_factions, allowed_types, allowed_expansions, allowed_rarities,
    mercy_threshold, mercy_rarity
)
SELECT
    (SELECT min(id) FROM artwork_pull_rates),
    p.pack_name,
    jsonb_build_object(
        'pack_description', p.description,
        'card_number', 5,
        'granted_number', 3,
        'granted_rarity', 'COMMON',
        'best_pull_rarity', 'LEGENDARY',
        'example_pull', e.example_pull
    ),
    100,
    true,
    NULL,
    '["CYB", "RAD", "SAP", "CLT", "ALN", "NEUTRAL"]'::jsonb,
    '["CREATURE", "EQUIPMENT"]'::jsonb,
    jsonb_build_array(p.expansion_code),
    '["COMMON", "RARE", "EPIC", "LEGENDARY"]'::jsonb,
    NULL,
    NULL
FROM standard_pack_seeds p
JOIN pack_examples e ON e.expansion_code = p.expansion_code;

INSERT INTO pack_slots (id_pack, slot_position, id_slot_pull_type)
SELECT p.id, positions.slot_position, t.id
FROM packs p
JOIN standard_pack_seeds seed
    ON p.pack_name = seed.pack_name
JOIN (VALUES
    (1, 'Tre comuni garantite'),
    (2, 'Tre comuni garantite'),
    (3, 'Tre comuni garantite'),
    (4, 'Slot rara o superiore'),
    (5, 'Slot bonus')
) AS positions(slot_position, type_description) ON true
JOIN slot_pull_type t ON t.description = positions.type_description;
