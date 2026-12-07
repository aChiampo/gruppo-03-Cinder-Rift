package com.benedetto.game_engine.effect;

import com.benedetto.game_engine.model.*;
import com.benedetto.game_engine.service.CombatEngine;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ConditionalEquipmentEffectsTest {
    private final EffectEngine effects = new EffectEngine();
    private final CombatEngine combat = new CombatEngine(effects);

    private CardEffect effect(String code, Map<String, Object> parameters) {
        return new CardEffect(100, code, parameters);
    }

    private CardEffect factions(int amount, String... names) {
        return effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", amount, "factions", List.of(names)));
    }

    private CardEffect lowDefense() {
        return effect("ATTACK_BONUS_WHEN_DEFENSE_LOW", Map.of("amount", 3, "threshold", 3));
    }

    private List<CardEffect> shell() {
        return List.of(effect("STARTING_DEFENSE_MODIFIER", Map.of("amount", 3, "minimum", 1)),
                effect("ATTACK_BONUS", Map.of("amount", -1)), effect("MINIMUM_ATTACK", Map.of("minimum", 1)));
    }

    private Creature creature(String name, Faction faction, int energy, int attack, int defense) {
        return new Creature(1, name, faction, energy, 99, attack, defense, defense, null);
    }

    private Player player(String name, Creature card, List<CardEffect> equipment) {
        PlayerDeck deck = new PlayerDeck();
        deck.setCreatureRounds(Map.of(1, List.of(card, card), 2, List.of(card)));
        Player result = new Player(name, deck);
        result.prepareForRound(1, new Equipment(2, "Equipment " + name, equipment));
        return result;
    }

    @ParameterizedTest
    @EnumSource(Faction.class)
    void factionEquipmentMatchesOnlyItsConfiguredFactions(Faction faction) {
        Creature host = creature("Host", Faction.SAPIENS, 1, 3, 5);
        Creature defender = creature("Opponent", faction, 1, 3, 5);
        int base = combat.calculateEffectiveAtk(host, defender);
        host.setEquipment(new Equipment(2, "Sight", List.of(factions(1, "CYBORG", "ALIENI"))));
        assertEquals(base + (Set.of(Faction.CYBORG, Faction.ALIENI).contains(faction) ? 1 : 0),
                combat.calculateEffectiveAtk(host, defender));
        host.setEquipment(new Equipment(3, "Knuckles", List.of(factions(2, "CULTISTI", "MOSTRI_RADIOATTIVI"))));
        assertEquals(base + (Set.of(Faction.CULTISTI, Faction.MOSTRI_RADIOATTIVI).contains(faction) ? 2 : 0),
                combat.calculateEffectiveAtk(host, defender));
    }

    @Test
    void energyUsesCardCostsAndReevaluatesEitherParticipantWithoutAccumulation() {
        Creature host = creature("Host", Faction.SAPIENS, 2, 3, 5);
        Creature defender = creature("Opponent", Faction.SAPIENS, 2, 3, 5);
        host.setEquipment(new Equipment(2, "Parity", List.of(effect("ATTACK_BONUS_WHEN_ENERGY_EQUAL", Map.of("amount", 2)))));
        defender.setPowerPoints(7);
        for (int i = 0; i < 10; i++) assertEquals(5, combat.calculateEffectiveAtk(host, defender));
        defender.setEnergyCost(3);
        assertEquals(3, combat.calculateEffectiveAtk(host, defender));
        host.setEnergyCost(3);
        assertEquals(5, combat.calculateEffectiveAtk(host, defender));
        assertEquals(0, host.getAttackModifier());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 4})
    void bracersUseRemainingDefenseIncludingTheExactThreshold(int defense) {
        Creature host = creature("Host", Faction.SAPIENS, 1, 3, 12);
        host.setEquipment(new Equipment(2, "Bracers", List.of(lowDefense())));
        host.setCurrentDef(defense);
        Creature defender = creature("Opponent", Faction.SAPIENS, 1, 3, 5);
        for (int i = 0; i < 10; i++) assertEquals(defense <= 3 ? 6 : 3, combat.calculateEffectiveAtk(host, defender));
        host.setCurrentDef(5);
        assertEquals(3, combat.calculateEffectiveAtk(host, defender));
    }

    @Test
    void thresholdCrossingAffectsTheNextExchangeAndBothSidesUsePreDamageDefense() {
        Player first = player("First", creature("First", Faction.SAPIENS, 1, 1, 4), List.of(lowDefense()));
        Player second = player("Second", creature("Second", Faction.SAPIENS, 1, 1, 4), List.of(lowDefense()));
        first.getCurrentRoundCreatures().clear();
        second.getCurrentRoundCreatures().clear();
        var result = combat.runRound(first, second);
        var exchanges = result.getLog().stream().filter(s -> s.startsWith("Scambio")).toList();
        assertEquals(List.of("Scambio 1: First (Atk: 1, Def: 4) vs Second (Atk: 1, Def: 4)",
                "Scambio 2: First (Atk: 4, Def: 3) vs Second (Atk: 4, Def: 3)"), exchanges);
        assertNull(result.getWinner());
        assertTrue(result.getLog().stream().anyMatch(s -> s.contains("remaining defense 4): attack +0")));
    }

    @Test
    void actualOpponentReplacementRemovesFactionBonusForTheSurvivingHost() {
        Player first = player("First", creature("Host", Faction.SAPIENS, 1, 1, 20), List.of(factions(1, "CYBORG")));
        Player second = player("Second", creature("Cyborg", Faction.CYBORG, 1, 0, 2), List.of());
        second.getCurrentRoundCreatures().clear();
        second.getCurrentRoundCreatures().add(creature("Sapiens", Faction.SAPIENS, 1, 0, 2));
        var exchanges = combat.runRound(first, second).getLog().stream().filter(s -> s.startsWith("Scambio")).toList();
        assertTrue(exchanges.get(0).contains("Host (Atk: 2, Def: 20) vs Cyborg"));
        assertTrue(exchanges.get(1).contains("Host (Atk: 1, Def: 18) vs Sapiens"));
        assertTrue(exchanges.get(2).contains("Host (Atk: 1, Def: 18) vs Sapiens"));
    }

    @Test
    void shellAppliesDefenseOncePerHostAndClampsAfterFactionAndOpeningBonuses() {
        var equipment = new ArrayList<>(shell());
        equipment.add(effect("FIRST_EXCHANGE_ATTACK_BONUS", Map.of("amount", 2)));
        Player first = player("First", creature("Host", Faction.SAPIENS, 1, 0, 5), equipment);
        Player second = player("Second", creature("Opponent", Faction.SAPIENS, 1, 0, 10), List.of());
        List<String> log = new ArrayList<>();
        effects.activateEntries(first, second, log);
        Creature host = first.getActiveCreature();
        assertEquals(8, host.getCurrentDef());
        assertEquals(1, combat.calculateEffectiveAtk(host, second.getActiveCreature()));
        effects.afterExchange(first, second, log);
        assertEquals(-1, host.getAttackModifier());
        assertEquals(1, combat.calculateEffectiveAtk(host, second.getActiveCreature()));
        second.getActiveCreature().setFaction(Faction.ALIENI);
        // 0 base - 1 penalty + 2 faction = 1; flooring before the faction would incorrectly give 3.
        assertEquals(1, combat.calculateEffectiveAtk(host, second.getActiveCreature()));
        host.takeDamage(2);
        effects.activateEntries(first, second, log);
        assertEquals(6, host.getCurrentDef());
        host.takeDamage(20);
        first.handleCreatureDeath(log);
        effects.activateEntries(first, second, log);
        assertEquals(8, first.getActiveCreature().getCurrentDef());
        assertEquals(1, first.getActiveCreature().getAttackModifier());
        Creature plain = creature("Plain", Faction.SAPIENS, 1, 0, 5);
        assertEquals(0, combat.calculateEffectiveAtk(plain, creature("Opponent", Faction.SAPIENS, 1, 1, 5)));
    }

    @Test
    void transferRoundsAndMatchesDoNotCarryConditionalStateOrChangeSnapshots() {
        Creature template = creature("Host", Faction.SAPIENS, 1, 3, 6);
        Player first = player("First", template, List.of(lowDefense()));
        Player second = player("Second", template, List.of());
        first.getActiveCreature().setCurrentDef(3);
        assertEquals(6, combat.calculateEffectiveAtk(first.getActiveCreature(), second.getActiveCreature()));
        first.getActiveCreature().takeDamage(3);
        first.handleCreatureDeath(new ArrayList<>());
        assertEquals(3, combat.calculateEffectiveAtk(first.getActiveCreature(), second.getActiveCreature()));
        first.prepareForRound(2, new Equipment(2, "Bracers", List.of(lowDefense())));
        assertEquals(3, combat.calculateEffectiveAtk(first.getActiveCreature(), second.getActiveCreature()));
        Player anotherMatch = player("Other", template, List.of(lowDefense()));
        assertEquals(3, combat.calculateEffectiveAtk(anotherMatch.getActiveCreature(), second.getActiveCreature()));
        assertEquals(6, template.getCurrentDef());
        assertEquals(0, template.getAttackModifier());
    }

    @Test
    void newEffectsStackWithExistingModifiersAndInnateEffects() {
        Player first = player("First", creature("Host", Faction.SAPIENS, 1, 3, 3),
                List.of(factions(1, "ALIENI"), effect("FIRST_EXCHANGE_ATTACK_BONUS", Map.of("amount", 2))));
        first.getActiveCreature().setEffects(List.of(lowDefense(), effect("ATTACK_BONUS", Map.of("amount", 1))));
        Player second = player("Second", creature("Opponent", Faction.ALIENI, 1, 1, 20), List.of());
        effects.activateEntries(first, second, new ArrayList<>());
        assertEquals(12, combat.calculateEffectiveAtk(first.getActiveCreature(), second.getActiveCreature()));
        effects.afterExchange(first, second, new ArrayList<>());
        assertEquals(10, combat.calculateEffectiveAtk(first.getActiveCreature(), second.getActiveCreature()));
    }

    @Test
    void rejectsMalformedTypedParametersForEveryNewCode() {
        for (var code : List.of("ATTACK_BONUS_AGAINST_FACTIONS", "ATTACK_BONUS_WHEN_ENERGY_EQUAL",
                "ATTACK_BONUS_WHEN_DEFENSE_LOW", "MINIMUM_ATTACK")) {
            assertThrows(IllegalArgumentException.class, () -> effects.validate(List.of(effect(code, Map.of()))));
            assertThrows(IllegalArgumentException.class, () -> effects.validate(List.of(effect(code, Map.of("extra", 1)))));
        }
        var invalid = List.of(
                effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", 1, "factions", List.of("CYB"))),
                effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", 1, "factions", List.of(1))),
                effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", 1, "factions", "CYBORG")),
                effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", 1, "factions", List.of())),
                factions(1, "CYBORG", "CYBORG"), factions(-1, "CYBORG"),
                effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", "1", "factions", List.of("CYBORG"))),
                effect("ATTACK_BONUS_WHEN_ENERGY_EQUAL", Map.of("amount", 1.0)),
                effect("ATTACK_BONUS_WHEN_ENERGY_EQUAL", Map.of("amount", 0)),
                effect("ATTACK_BONUS_WHEN_DEFENSE_LOW", Map.of("amount", 3, "threshold", -1)),
                effect("ATTACK_BONUS_WHEN_DEFENSE_LOW", Map.of("amount", 3, "threshold", "3")),
                effect("MINIMUM_ATTACK", Map.of("minimum", 0)),
                effect("MINIMUM_ATTACK", Map.of("minimum", 1, "extra", 2)));
        invalid.forEach(card -> assertThrows(IllegalArgumentException.class, () -> effects.validate(List.of(card))));
    }

    @Test
    void factionArraysAreImmutableAndJsonRoundTripsPreserveTypes() throws Exception {
        List<String> names = new ArrayList<>(List.of("CYBORG", "ALIENI"));
        CardEffect card = effect("ATTACK_BONUS_AGAINST_FACTIONS", Map.of("amount", 1, "factions", names));
        names.clear();
        assertEquals(List.of("CYBORG", "ALIENI"), card.parameters().get("factions"));
        assertThrows(UnsupportedOperationException.class, () -> ((List<?>) card.parameters().get("factions")).clear());
        ObjectMapper json = new ObjectMapper();
        CardEffect copy = json.readValue(json.writeValueAsString(card), CardEffect.class);
        effects.validate(List.of(copy));
        assertEquals(card, copy);
    }
}
