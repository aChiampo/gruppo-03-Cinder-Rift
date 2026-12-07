INSERT INTO effects (code, description)
VALUES
    ('ATTACK_BONUS', 'On entry, the host creature gains the configured attack modifier until it leaves battle.'),
    ('STARTING_DEFENSE_MODIFIER', 'On entry, modify the host creature starting defense, respecting the configured minimum.'),
    ('FIRST_EXCHANGE_ATTACK_BONUS', 'On entry, the host creature gains an attack modifier that expires after its first combat exchange.'),
    ('ATTACK_BONUS_AGAINST_FACTIONS', 'Before each exchange, grant attack only against a listed opposing faction.'),
    ('ATTACK_BONUS_WHEN_ENERGY_EQUAL', 'Before each exchange, grant attack when the active creatures have equal energy costs.'),
    ('ATTACK_BONUS_WHEN_DEFENSE_LOW', 'Before each exchange, grant attack while the host remaining defense is at or below the threshold.'),
    ('MINIMUM_ATTACK', 'Apply a minimum to effective attack after all modifiers and the faction bonus.');

-- Resolve the generated card ID within the initial expansion; never assume seed IDs.
-- A missing or ambiguous card fails instead of silently skipping its effects.
INSERT INTO card_effects (card_id, effect_id, parameters, execution_order)
SELECT (SELECT c.id FROM cards c JOIN expansions expansion ON expansion.id = c.id_expansion
        WHERE c.name = seed.card_name AND expansion.code = seed.expansion_code),
       e.id, seed.parameters, seed.execution_order
FROM (VALUES
    ('CR01', 'Pulse Blade', 'ATTACK_BONUS', '{"amount":1}'::jsonb, 1),
    ('CR01', 'Recovery Armor', 'STARTING_DEFENSE_MODIFIER', '{"amount":2,"minimum":1}'::jsonb, 1),
    ('CR01', 'Breach Capacitor', 'FIRST_EXCHANGE_ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR01', 'Overdrive Harness', 'ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR01', 'Overdrive Harness', 'STARTING_DEFENSE_MODIFIER', '{"amount":-1,"minimum":1}'::jsonb, 2),
    ('CR01', 'Bastion Rig', 'ATTACK_BONUS', '{"amount":1}'::jsonb, 1),
    ('CR01', 'Bastion Rig', 'STARTING_DEFENSE_MODIFIER', '{"amount":2,"minimum":1}'::jsonb, 2),
    ('CR02', 'Salvage Blade', 'ATTACK_BONUS', '{"amount":1}'::jsonb, 1),
    ('CR02', 'Slagproof Plate', 'STARTING_DEFENSE_MODIFIER', '{"amount":2,"minimum":1}'::jsonb, 1),
    ('CR02', 'Induction Sight', 'ATTACK_BONUS_AGAINST_FACTIONS', '{"amount":1,"factions":["CYBORG","ALIENI"]}'::jsonb, 1),
    ('CR02', 'Containment Shell', 'STARTING_DEFENSE_MODIFIER', '{"amount":3,"minimum":1}'::jsonb, 1),
    ('CR02', 'Containment Shell', 'ATTACK_BONUS', '{"amount":-1}'::jsonb, 2),
    ('CR02', 'Containment Shell', 'MINIMUM_ATTACK', '{"minimum":1}'::jsonb, 3),
    ('CR02', 'Cobalt Accelerator', 'ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR03', 'Arc Knuckles', 'ATTACK_BONUS_AGAINST_FACTIONS', '{"amount":2,"factions":["CULTISTI","MOSTRI_RADIOATTIVI"]}'::jsonb, 1),
    ('CR03', 'Layered Aegis', 'STARTING_DEFENSE_MODIFIER', '{"amount":1,"minimum":1}'::jsonb, 1),
    ('CR03', 'Breach Hammer', 'ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR03', 'Breach Hammer', 'STARTING_DEFENSE_MODIFIER', '{"amount":-1,"minimum":1}'::jsonb, 2),
    ('CR03', 'Parity Coupler', 'ATTACK_BONUS_WHEN_ENERGY_EQUAL', '{"amount":2}'::jsonb, 1),
    ('CR03', 'Lastlight Bracers', 'ATTACK_BONUS_WHEN_DEFENSE_LOW', '{"amount":3,"threshold":3}'::jsonb, 1)
) AS seed(expansion_code, card_name, effect_code, parameters, execution_order)
JOIN effects e ON e.code = seed.effect_code
ORDER BY seed.expansion_code, seed.card_name, seed.execution_order;

-- All 15 initial equipment cards have executable rules. Conditional contributions are
-- evaluated before simultaneous damage; starting defense is applied once per new host.
-- This rewritten V8 is for fresh databases or histories that have not applied V8.
-- An already applied V8 is not replayed; its conversion must be coordinated separately.
-- Creature faction bonuses already belong to the engine and must not be seeded twice.
