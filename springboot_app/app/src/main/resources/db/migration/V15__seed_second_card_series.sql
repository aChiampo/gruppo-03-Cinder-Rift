INSERT INTO expansions (code, name, is_active)
VALUES ('CR02', 'Seconda Serie', true)
ON CONFLICT (code) DO NOTHING;

CREATE TEMPORARY TABLE second_series_cards (
    name varchar PRIMARY KEY,
    type_code varchar NOT NULL,
    faction_code varchar,
    rarity_code varchar,
    energy_cost integer NOT NULL,
    power integer NOT NULL,
    value_atk integer,
    value_def integer,
    description varchar,
    flavor_text varchar,
    source_image varchar,
    image_url varchar
) ON COMMIT DROP;

-- Normalize equipment to NEUTRAL for pack eligibility and leave the mock legendary equipment unrated.
INSERT INTO second_series_cards VALUES
    ('Cyborg Scout', 'CREATURE', 'CYB', 'COMMON', 1, 1, 2, 2, NULL, 'Un occhio in ogni ombra, un ordine in ogni passo.', 'cyborg.jpg', '/img/cards/cyborg.jpg?card=cyborg-scout'),
    ('Cyborg Berserker', 'CREATURE', 'CYB', 'RARE', 3, 2, 4, 4, NULL, 'Quando il protocollo si spezza, resta solo la furia.', 'cyborg.jpg', '/img/cards/cyborg.jpg?card=cyborg-berserker'),
    ('Sentinella K-17', 'CREATURE', 'CYB', 'COMMON', 2, 2, 3, 5, NULL, 'La città è caduta. I suoi ordini di restare di guardia no.', 'cyborg.jpg', '/img/cards/cyborg.jpg?card=sentinella-k-17'),
    ('Riparatore R-9', 'CREATURE', 'CYB', 'COMMON', 1, 1, 1, 3, NULL, 'Ripara tutto, tranne sé stesso.', 'cyborg.jpg', '/img/cards/cyborg.jpg?card=riparatore-r-9'),
    ('Unità Frammento', 'CREATURE', 'CYB', 'COMMON', 3, 2, 4, 3, NULL, 'Un pezzo di una macchina più grande, ancora in marcia.', 'cyborg.jpg', '/img/cards/cyborg.jpg?card=unita-frammento'),
    ('Toxik Mutant', 'CREATURE', 'RAD', 'RARE', 2, 2, 3, 3, NULL, 'Il veleno è l’unica cosa che gli è rimasta di umano.', 'radioattivi.jpg', '/img/cards/radioattivi.jpg?card=toxik-mutant'),
    ('Mutante Alfa', 'CREATURE', 'RAD', 'EPIC', 4, 4, 6, 5, NULL, 'Il branco segue chi ha resistito di più alle radiazioni.', 'radioattivi.jpg', '/img/cards/radioattivi.jpg?card=mutante-alfa'),
    ('Cane di Scoria', 'CREATURE', 'RAD', 'COMMON', 3, 2, 4, 4, NULL, 'Dove la terra brucia, lui trova una pista.', 'radioattivi.jpg', '/img/cards/radioattivi.jpg?card=cane-di-scoria'),
    ('Larva Tossica', 'CREATURE', 'RAD', 'COMMON', 1, 1, 1, 2, NULL, 'Piccola, lenta, ovunque.', 'radioattivi.jpg', '/img/cards/radioattivi.jpg?card=larva-tossica'),
    ('Brulicante', 'CREATURE', 'RAD', 'COMMON', 2, 1, 3, 2, NULL, 'Non è mai solo. Non è mai uno.', 'radioattivi.jpg', '/img/cards/radioattivi.jpg?card=brulicante'),
    ('Sapiens Guardiano', 'CREATURE', 'SAP', 'EPIC', 4, 4, 5, 5, 'I Sapiens non combattono per distruggere, ma per costruire un domani migliore.', 'La conoscenza è la vera arma.', 'sapiens.jpg', '/img/cards/sapiens.jpg?card=sapiens-guardiano'),
    ('Sapiens Medic', 'CREATURE', 'SAP', 'COMMON', 2, 1, 3, 3, NULL, 'Ogni ferita curata è un giorno guadagnato.', 'sapiens.jpg', '/img/cards/sapiens.jpg?card=sapiens-medic'),
    ('Esploratore Rovine', 'CREATURE', 'SAP', 'COMMON', 2, 2, 3, 5, NULL, 'Ogni rovina nasconde una via d’uscita.', 'sapiens.jpg', '/img/cards/sapiens.jpg?card=esploratore-rovine'),
    ('Recuperante', 'CREATURE', 'SAP', 'COMMON', 1, 1, 2, 2, NULL, 'Quello che per gli altri è rottame, per lui è un inizio.', 'sapiens.jpg', '/img/cards/sapiens.jpg?card=recuperante'),
    ('Arciere del Ponte', 'CREATURE', 'SAP', 'COMMON', 3, 2, 4, 3, NULL, 'Dal ponte vede arrivare tutto, molto prima degli altri.', 'sapiens.jpg', '/img/cards/sapiens.jpg?card=arciere-del-ponte'),
    ('Cultista Ombra', 'CREATURE', 'CLT', 'COMMON', 1, 1, 1, 2, NULL, 'Chi non si vede non può essere fermato.', 'cultisti.jpg', '/img/cards/cultisti.jpg?card=cultista-ombra'),
    ('Cultista Sacerdote', 'CREATURE', 'CLT', 'RARE', 3, 3, 4, 4, NULL, 'Predica alla Frattura. E la Frattura ascolta.', 'cultisti.jpg', '/img/cards/cultisti.jpg?card=cultista-sacerdote'),
    ('Accolito Frattura', 'CREATURE', 'CLT', 'COMMON', 3, 2, 4, 4, NULL, 'Nel silenzio della Frattura, qualcuno risponde.', 'cultisti.jpg', '/img/cards/cultisti.jpg?card=accolito-frattura'),
    ('Novizio del Velo', 'CREATURE', 'CLT', 'COMMON', 2, 1, 2, 3, NULL, 'Ha giurato fedeltà prima ancora di capire a cosa.', 'cultisti.jpg', '/img/cards/cultisti.jpg?card=novizio-del-velo'),
    ('Fanatico Cobalt', 'CREATURE', 'CLT', 'COMMON', 2, 2, 3, 3, NULL, 'Il Cobalto lo chiama. Lui risponde sempre.', 'cultisti.jpg', '/img/cards/cultisti.jpg?card=fanatico-cobalt'),
    ('Alieno Drone', 'CREATURE', 'ALN', 'RARE', 3, 3, 4, 3, NULL, 'Obbedisce a una voce che nessun altro sente.', 'alieni.jpg', '/img/cards/alieni.jpg?card=alieno-drone'),
    ('Alieno Predatore', 'CREATURE', 'ALN', 'LEGENDARY', 5, 5, 7, 6, NULL, 'Non cerca una preda. Cerca un degno avversario.', 'alieni.jpg', '/img/cards/alieni.jpg?card=alieno-predatore'),
    ('Segugio di Orione', 'CREATURE', 'ALN', 'COMMON', 3, 2, 5, 3, NULL, 'Per lui, questo mondo è appena cominciato.', 'alieni.jpg', '/img/cards/alieni.jpg?card=segugio-di-orione'),
    ('Larva Aliena', 'CREATURE', 'ALN', 'COMMON', 1, 1, 2, 1, NULL, 'Cresce in fretta. Impara ancora più in fretta.', 'alieni.jpg', '/img/cards/alieni.jpg?card=larva-aliena'),
    ('Esploratore Xeno', 'CREATURE', 'ALN', 'COMMON', 2, 1, 3, 2, NULL, 'Ogni mondo è un campione da analizzare.', 'alieni.jpg', '/img/cards/alieni.jpg?card=esploratore-xeno'),
    ('Modulo Energetico', 'EQUIPMENT', 'NEUTRAL', 'COMMON', 1, 1, NULL, NULL, NULL, 'Un frammento di tecnologia. Un vantaggio tangibile.', 'equip-lama.jpg', '/img/cards/equip-lama.jpg'),
    ('Armatura Tattica', 'EQUIPMENT', 'NEUTRAL', 'RARE', 2, 2, NULL, NULL, NULL, 'Nulla va perso finché può proteggere.', 'equip-armatura.jpg', '/img/cards/equip-armatura.jpg'),
    ('Chip Neurale', 'EQUIPMENT', 'NEUTRAL', 'EPIC', 3, 3, NULL, NULL, NULL, 'Pensa più in fretta di quanto riesca a sopportare.', NULL, NULL),
    ('Bomba a Nulla', 'EQUIPMENT', 'NEUTRAL', 'RARE', 4, 3, NULL, NULL, NULL, 'Dove cade, non resta nemmeno il silenzio.', NULL, NULL),
    ('Velo di Ombra', 'EQUIPMENT', 'NEUTRAL', NULL, 5, 5, NULL, NULL, NULL, 'Chi lo indossa smette di essere un bersaglio.', NULL, NULL);

DO $$
BEGIN
    IF (SELECT count(*) FROM second_series_cards) <> 30 THEN
        RAISE EXCEPTION 'CR02 must contain exactly 30 cards';
    END IF;
    IF EXISTS (
        SELECT 1 FROM second_series_cards s
        WHERE NOT EXISTS (SELECT 1 FROM card_types t WHERE t.code = s.type_code)
           OR NOT EXISTS (SELECT 1 FROM factions f WHERE f.code = s.faction_code)
           OR (s.rarity_code IS NOT NULL
               AND NOT EXISTS (SELECT 1 FROM rarities r WHERE r.code = s.rarity_code))
    ) THEN
        RAISE EXCEPTION 'CR02 contains an unknown card type, faction, or rarity code';
    END IF;
END;
$$;

WITH inserted_cards AS (
    INSERT INTO cards (name, id_expansion, id_type, id_faction, id_rarity,
                       energy_cost, power, value_atk, value_def, description, flavor_text)
    SELECT s.name,
           (SELECT id FROM expansions WHERE code = 'CR02'),
           (SELECT id FROM card_types WHERE code = s.type_code),
           (SELECT id FROM factions WHERE code = s.faction_code),
           (SELECT id FROM rarities WHERE code = s.rarity_code),
           s.energy_cost, s.power, s.value_atk, s.value_def, s.description, s.flavor_text
    FROM second_series_cards s
    ORDER BY s.name
    RETURNING id, name
)
INSERT INTO cards_arts (id_card, art_code, source_image, url_card_art)
SELECT c.id, 'STANDARD', s.source_image, s.image_url
FROM inserted_cards c
JOIN second_series_cards s ON s.name = c.name
ORDER BY c.id;
