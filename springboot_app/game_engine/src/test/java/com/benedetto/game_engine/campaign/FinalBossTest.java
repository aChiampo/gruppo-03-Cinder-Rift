package com.benedetto.game_engine.campaign;

import com.benedetto.game_engine.campaign.service.CampaignStageLoaderService;
import com.benedetto.game_engine.model.Creature;
import com.benedetto.game_engine.service.CardLoaderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.DefaultResourceLoader;

import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class FinalBossTest {
    private final CampaignStageLoaderService stages = new CampaignStageLoaderService(new DefaultResourceLoader());
    private final CardLoaderService cards = new CardLoaderService(new DefaultResourceLoader());

    @ParameterizedTest
    @ValueSource(strings = {"6", "stage_06", "stage_06_the_cobalt_sovereign", "stage_06_the_cobalt_sovereign.json"})
    void resolvesFinalBossUsingEverySupportedIdentifier(String identifier) {
        var stage = stages.loadStageByIdentifier(identifier);
        assertEquals(6, stage.getStageNumber());
        assertEquals("THE COBALT SOVEREIGN", stage.getTitle());
        assertEquals(stage.getTitle(), stage.getEnemyName());
        assertNull(stage.getRequiredEventCode());
        assertEquals("stage_06", cards.loadDeck(stage.getEnemyDeckPath()).getPlayerId());
    }

    @Test
    void finalBossHasStrongerCreaturesThanEveryMinibossInEveryRound() {
        var boss = cards.loadDeck(stages.loadStageByIdentifier("6").getEnemyDeckPath());
        for (int number = 1; number <= 5; number++) {
            var miniboss = cards.loadDeck(stages.loadStageByIdentifier(String.valueOf(number)).getEnemyDeckPath());
            for (int round = 1; round <= 5; round++) {
                var bossRound = boss.getCreatureRounds().get(round);
                var minibossRound = miniboss.getCreatureRounds().get(round);
                assertTrue(bossRound.stream().mapToInt(Creature::getPowerPoints).sum()
                        > minibossRound.stream().mapToInt(Creature::getPowerPoints).sum());
                assertTrue(bossRound.stream().mapToInt(c -> c.getBaseAtk() + c.getInitialDef()).sum()
                        > minibossRound.stream().mapToInt(c -> c.getBaseAtk() + c.getInitialDef()).sum());
            }
        }
    }

    @Test
    void finalBossPreservesDeckStructureEnergyBudgetsAndNormalShuffling() {
        var boss = cards.loadDeck(stages.loadStageByIdentifier("6").getEnemyDeckPath());
        assertFalse(boss.isDeterministic());
        assertEquals(5, boss.getCreatureRounds().size());
        assertEquals(5, boss.getEquipmentDeck().size());
        assertEquals(5, boss.getEquipmentDeck().stream().map(c -> c.getId()).distinct().count());
        boss.getCreatureRounds().forEach((round, creatures) -> {
            assertEquals(5, creatures.size());
            assertTrue(creatures.stream().allMatch(c -> c.getEnergyCost() <= round));
            assertTrue(creatures.stream().mapToInt(Creature::getPowerPoints).sum() <= 14);
        });
        var creatures = boss.getCreatureRounds().values().stream().flatMap(c -> c.stream()).toList();
        assertEquals(60, creatures.stream().mapToInt(Creature::getPowerPoints).sum());
        assertTrue(creatures.stream().map(Creature::getId)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .values().stream().allMatch(count -> count <= 2));
    }
}
