INSERT INTO effects (code, description)
VALUES
    ('ATTACK_BONUS', 'On entry, the host creature gains the configured attack modifier until it leaves battle.'),
    ('STARTING_DEFENSE_MODIFIER', 'On entry, modify the host creature starting defense, respecting the configured minimum.'),
    ('FIRST_EXCHANGE_ATTACK_BONUS', 'On entry, the host creature gains an attack modifier that expires after its first combat exchange.');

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
    ('CR02', 'Cobalt Accelerator', 'ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR03', 'Layered Aegis', 'STARTING_DEFENSE_MODIFIER', '{"amount":1,"minimum":1}'::jsonb, 1),
    ('CR03', 'Breach Hammer', 'ATTACK_BONUS', '{"amount":2}'::jsonb, 1),
    ('CR03', 'Breach Hammer', 'STARTING_DEFENSE_MODIFIER', '{"amount":-1,"minimum":1}'::jsonb, 2)
) AS seed(expansion_code, card_name, effect_code, parameters, execution_order)
JOIN effects e ON e.code = seed.effect_code
ORDER BY seed.expansion_code, seed.card_name, seed.execution_order;

-- Preserve the remaining equipment rules as cards.description in V5. The engine has no
-- handlers for opponent-faction/energy/residual-defense conditions or a minimum-attack
-- modifier. Do not seed unsupported codes (battle validation rejects them), or turn a
-- conditional effect into an unconditional bonus. These five cards require engine work:
-- CR02: Induction Sight, Containment Shell (including its minimum attack of 1).
-- CR03: Arc Knuckles, Parity Coupler, Lastlight Bracers.
-- Creature faction bonuses already belong to the engine and must not be seeded twice.
