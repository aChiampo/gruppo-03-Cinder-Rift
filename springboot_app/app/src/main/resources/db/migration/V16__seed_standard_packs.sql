-- Shop seed and weighted mercy support, 2026-12-02.
-- Use only where the previous V16 has not been applied.
-- Filters snapshot the current catalog. Future sets require an explicit pack update.
ALTER TABLE packs ADD COLUMN mercy_slot_pull_type integer,
    ADD CONSTRAINT packs_mercy_slot_pull_type_fk FOREIGN KEY (mercy_slot_pull_type)
        REFERENCES slot_pull_type (id),
    ADD CONSTRAINT packs_mercy_slot_configuration_check CHECK (
        mercy_slot_pull_type IS NULL OR (mercy_threshold IS NOT NULL AND mercy_rarity IS NOT NULL));

-- A profile referenced only by mercy must be just as immutable as an ordinary slot.
CREATE OR REPLACE FUNCTION protect_referenced_slot_pull_type() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    old_type integer;
    new_type integer;
BEGIN
    IF TG_OP <> 'INSERT' THEN old_type := OLD.id_slot_pull_type; END IF;
    IF TG_OP <> 'DELETE' THEN new_type := NEW.id_slot_pull_type; END IF;
    PERFORM id FROM slot_pull_type WHERE id IN (old_type, new_type) ORDER BY id FOR UPDATE;
    IF EXISTS (SELECT 1 FROM pack_slots WHERE id_slot_pull_type IN (old_type, new_type))
        OR EXISTS (SELECT 1 FROM packs WHERE mercy_slot_pull_type IN (old_type, new_type)) THEN
        RAISE EXCEPTION 'Referenced slot pull types are immutable; create a new configuration'
            USING ERRCODE = '23514', CONSTRAINT = 'slot_pull_type_referenced_check';
    END IF;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END;
$$;

CREATE TEMPORARY TABLE shop_slot_seeds (
    code varchar PRIMARY KEY,
    id integer NOT NULL DEFAULT nextval(pg_get_serial_sequence('slot_pull_type', 'id')),
    common_rate decimal(7,4) NOT NULL,
    rare_rate decimal(7,4) NOT NULL,
    epic_rate decimal(7,4) NOT NULL,
    legendary_rate decimal(7,4) NOT NULL
) ON COMMIT DROP;

INSERT INTO shop_slot_seeds (code, common_rate, rare_rate, epic_rate, legendary_rate) VALUES
    ('SLOT_BASE',       78.5, 20.0,  1.5, 0.0),
    ('SLOT_RARA_PLUS',   0.0, 93.0,  6.0, 1.0),
    ('SLOT_INSTABILE',  76.0, 18.0,  4.0, 2.0),
    ('SLOT_PITY_EPICA',  0.0,  0.0, 95.0, 5.0);

DO $$
BEGIN
    IF (SELECT count(*) FROM rarities
        WHERE code IN ('COMMON','RARE','EPIC','LEGENDARY') AND NOT is_deleted) <> 4 THEN
        RAISE EXCEPTION 'Shop seed requires all four active rarity codes';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM expansions WHERE code = 'CR03' AND NOT is_deleted) THEN
        RAISE EXCEPTION 'Seasonal shop seed requires expansion CR03';
    END IF;
END;
$$;

INSERT INTO slot_pull_type (id, description) SELECT id, code FROM shop_slot_seeds;
INSERT INTO type_pull_rate (id_slot_pull_type, id_rarity, probability)
SELECT s.id, r.id, CASE r.code
    WHEN 'COMMON' THEN s.common_rate WHEN 'RARE' THEN s.rare_rate
    WHEN 'EPIC' THEN s.epic_rate WHEN 'LEGENDARY' THEN s.legendary_rate END
FROM shop_slot_seeds s CROSS JOIN rarities r
WHERE r.code IN ('COMMON','RARE','EPIC','LEGENDARY') AND NOT r.is_deleted;

CREATE TEMPORARY TABLE shop_pack_seeds (
    code varchar PRIMARY KEY,
    pack_name varchar NOT NULL,
    image_url varchar NOT NULL,
    description varchar NOT NULL,
    price integer NOT NULL,
    faction_code varchar,
    expansion_code varchar,
    guaranteed_count integer NOT NULL,
    slot_codes varchar[] NOT NULL
) ON COMMIT DROP;

INSERT INTO shop_pack_seeds
    (code, pack_name, image_url, description, price, guaranteed_count, slot_codes) VALUES
    ('A', 'Recupero di Superficie', '/img/packs/recupero_superficie.webp', 'Cinque carte da tutte le serie disponibili; almeno una rara o superiore.',
        100, 1, ARRAY['SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_RARA_PLUS']),
    ('D', 'Pacchetto Calibrato', '/img/packs/pacchetto_calibrato.webp', 'Cinque carte da tutte le serie disponibili; almeno due rare o superiori.',
        180, 2, ARRAY['SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_RARA_PLUS','SLOT_RARA_PLUS']),
    ('E', 'Frattura Instabile', '/img/packs/frattura_instabile.webp', 'Cinque carte ad alta varianza, senza rara garantita. Dopo nove aperture senza epica o superiore, lo slot finale garantisce 95% epica e 5% leggendaria.',
        180, 0, ARRAY['SLOT_INSTABILE','SLOT_INSTABILE','SLOT_INSTABILE','SLOT_INSTABILE','SLOT_INSTABILE']);

INSERT INTO shop_pack_seeds
    (code, pack_name, image_url, description, price, expansion_code, guaranteed_count, slot_codes) VALUES
    ('C', 'Archivio Stagionale', '/img/packs/archivio_stagionale-cr03.webp', 'Cinque carte della serie CR03, senza garanzia di rara o superiore.',
        120, 'CR03', 0, ARRAY['SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_BASE']);

-- NEUTRAL identifies equipment, rather than a playable faction.
INSERT INTO shop_pack_seeds
    (code, pack_name, image_url, description, price, faction_code, guaranteed_count, slot_codes)
SELECT 'B_' || f.code, 'Deposito di Fazione - ' || f.code,
    '/img/packs/deposito_fazione_' || f.code || '.webp',
    'Cinque carte della fazione ' || f.code || '; almeno una rara o superiore. Disponibile solo con un pool completo.',
    120, f.code, 1, ARRAY['SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_BASE','SLOT_RARA_PLUS']
FROM factions f WHERE f.code IN ('CYB','RAD','SAP','CLT','ALN') AND NOT f.is_deleted;

-- Match the cumulative eligibility filters used by PackDrawRepository.
CREATE TEMPORARY TABLE shop_eligible_cards ON COMMIT DROP AS
SELECT s.code AS pack_code, c.*, r.code AS rarity_code
FROM shop_pack_seeds s
JOIN cards c ON NOT c.is_deleted
JOIN factions f ON f.id = c.id_faction AND NOT f.is_deleted
JOIN card_types t ON t.id = c.id_type AND NOT t.is_deleted
JOIN expansions e ON e.id = c.id_expansion AND NOT e.is_deleted
JOIN rarities r ON r.id = c.id_rarity AND NOT r.is_deleted
WHERE (s.faction_code IS NULL OR f.code = s.faction_code)
  AND (s.expansion_code IS NULL OR e.code = s.expansion_code)
  AND r.code IN ('COMMON','RARE','EPIC','LEGENDARY');

DO $$
DECLARE
    seed record;
    slot record;
    chosen record;
    pack_id integer;
    artwork_id integer;
    ready boolean;
    previews jsonb;
    preview jsonb;
BEGIN
    SELECT min(id) INTO artwork_id FROM artwork_pull_rates
    WHERE standard = 81 AND extended_art = 10 AND full_art = 7.5 AND alternate_art = 1.5;
    IF artwork_id IS NULL THEN
        RAISE EXCEPTION 'Shop seed requires the approved 81/10/7.5/1.5 artwork distribution';
    END IF;
    FOR seed IN SELECT * FROM shop_pack_seeds ORDER BY code LOOP
        ready := true;
        previews := '{}'::jsonb;
        FOR slot IN
            SELECT profile.*, positions.position
            FROM unnest(seed.slot_codes) WITH ORDINALITY positions(code, position)
            JOIN shop_slot_seeds profile ON profile.code = positions.code
            ORDER BY positions.position
        LOOP
            IF EXISTS (
                SELECT 1 FROM rarities r
                WHERE CASE r.code WHEN 'COMMON' THEN slot.common_rate WHEN 'RARE' THEN slot.rare_rate
                    WHEN 'EPIC' THEN slot.epic_rate WHEN 'LEGENDARY' THEN slot.legendary_rate ELSE 0 END > 0
                  AND NOT EXISTS (SELECT 1 FROM shop_eligible_cards c
                      WHERE c.pack_code = seed.code AND c.id_rarity = r.id)
            ) THEN ready := false; END IF;

            SELECT c.id INTO chosen FROM shop_eligible_cards c
            WHERE c.pack_code = seed.code
              AND CASE c.rarity_code WHEN 'COMMON' THEN slot.common_rate WHEN 'RARE' THEN slot.rare_rate
                  WHEN 'EPIC' THEN slot.epic_rate WHEN 'LEGENDARY' THEN slot.legendary_rate END > 0
            ORDER BY c.id LIMIT 1;
            IF chosen.id IS NULL THEN
                RAISE EXCEPTION 'Shop pack % has no eligible preview for slot %', seed.code, slot.position;
            END IF;
            SELECT jsonb_build_object(
                'id', c.id, 'name', c.name,
                'faction', jsonb_build_object('id', f.id, 'code', f.code, 'name', f.name),
                'rarity', jsonb_build_object('id', r.id, 'code', r.code, 'name', r.name),
                'energyCost', c.energy_cost, 'attack', c.value_atk, 'defense', c.value_def, 'power', c.power,
                'type', jsonb_build_object('id', t.id, 'code', t.code, 'name', t.name),
                'expansion', jsonb_build_object('id', e.id, 'code', e.code, 'name', e.name),
                'artworks', COALESCE((SELECT jsonb_agg(jsonb_build_object(
                    'cardArtId', a.id_art, 'artCode', a.art_code, 'imageUrl', a.url_card_art) ORDER BY a.art_code)
                    FROM cards_arts a WHERE a.id_card = c.id), '[]'::jsonb)
            ) INTO preview
            FROM cards c JOIN factions f ON f.id = c.id_faction JOIN rarities r ON r.id = c.id_rarity
            JOIN card_types t ON t.id = c.id_type JOIN expansions e ON e.id = c.id_expansion
            WHERE c.id = chosen.id;
            previews := previews || jsonb_build_object('card' || slot.position, preview);
        END LOOP;
        IF EXISTS (SELECT 1 FROM shop_eligible_cards c WHERE c.pack_code = seed.code
            AND NOT EXISTS (SELECT 1 FROM cards_arts a WHERE a.id_card = c.id AND a.art_code = 'STANDARD')) THEN
            ready := false;
        END IF;
        IF NOT ready THEN
            RAISE EXCEPTION 'Shop pack % requires complete rarity pools and STANDARD artwork', seed.code;
        END IF;

        INSERT INTO packs (id_artwork_pull_rates, pack_name, pack_description, pack_price, is_acquirable,
            pack_image_url, allowed_factions, allowed_types, allowed_expansions, allowed_rarities,
            mercy_threshold, mercy_rarity, mercy_slot_pull_type)
        VALUES (artwork_id, seed.pack_name, jsonb_build_object(
            'pack_description', seed.description, 'card_number', 5,
            'granted_number', seed.guaranteed_count,
            'granted_rarity', CASE WHEN seed.guaranteed_count > 0 THEN 'RARE' ELSE 'COMMON' END,
            'best_pull_rarity', CASE WHEN seed.code = 'C' THEN 'EPIC' ELSE 'LEGENDARY' END,
            'example_pull', previews), seed.price, ready, seed.image_url,
            CASE WHEN seed.faction_code IS NOT NULL THEN jsonb_build_array(seed.faction_code)
                ELSE (SELECT jsonb_agg(code ORDER BY code) FROM factions WHERE NOT is_deleted) END,
            (SELECT jsonb_agg(code ORDER BY code) FROM card_types WHERE NOT is_deleted),
            CASE WHEN seed.expansion_code IS NOT NULL THEN jsonb_build_array(seed.expansion_code)
                ELSE (SELECT jsonb_agg(code ORDER BY code) FROM expansions WHERE NOT is_deleted) END,
            '["COMMON","RARE","EPIC","LEGENDARY"]'::jsonb,
            CASE WHEN seed.code = 'E' THEN 10 END,
            CASE WHEN seed.code = 'E' THEN (SELECT id FROM rarities WHERE code = 'EPIC' AND NOT is_deleted) END,
            CASE WHEN seed.code = 'E' THEN (SELECT id FROM shop_slot_seeds WHERE code = 'SLOT_PITY_EPICA') END)
        RETURNING id INTO pack_id;

        INSERT INTO pack_slots (id_pack, slot_position, id_slot_pull_type)
        SELECT pack_id, positions.position, profile.id
        FROM unnest(seed.slot_codes) WITH ORDINALITY positions(code, position)
        JOIN shop_slot_seeds profile ON profile.code = positions.code;
    END LOOP;
END;
$$;
