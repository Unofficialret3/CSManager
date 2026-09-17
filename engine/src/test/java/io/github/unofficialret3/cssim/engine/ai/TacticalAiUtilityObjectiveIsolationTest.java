package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.MatchSetup;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.RoundDriver;
import io.github.unofficialret3.cssim.engine.core.RoundRules;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Proves {@code TacticalAi.addUtilityCandidates}'s per-kind filtering (roadmap I, P3):
 * a SMOKE-kind gameplan utility objective must bias only the SMOKE search, never the
 * independently-run FLASH search, for an otherwise identical player/belief state.
 * Uses {@link TacticalAi#utilityCandidatesForTesting} to read the ThrowSmoke/ThrowFlash
 * candidates directly, and seeds belief state via {@code BeliefState.update} rather
 * than driving real combat ticks - deterministic and avoids depending on facing/LOS
 * timing that has nothing to do with what this test is actually checking.
 */
class TacticalAiUtilityObjectiveIsolationTest {

    /** Mirrors {@code UtilityPlannerRequestedZoneTest.twoZoneMap()}: a 5-wide single-row
     * map with two zones symmetric about a center origin zone, so two mirrored enemy
     * beliefs (one per side) produce genuinely tied raw opportunity in both zones -
     * necessary for a requested zone's multiplier to actually flip target selection
     * rather than just confirm an already-winning zone. */
    private static GridMap twoZoneMap() {
        String json = """
                {
                  "mapId": "test",
                  "cellSize": 32,
                  "width": 5,
                  "height": 1,
                  "legend": { ".": { "walkable": true, "blocksSight": false } },
                  "cells": ["....."],
                  "zoneLegend": { "L": "ZONE_LEFT", "C": "ORIGIN_ZONE", "R": "ZONE_RIGHT" },
                  "zones": ["LLCRR"]
                }
                """;
        return GridMapLoader.load(json);
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    /** Fixed, side-based facing - real values don't matter here since this test never
     * exercises LOS/FOV-driven belief formation, only {@code addUtilityCandidates}'s
     * own reads of already-seeded belief state and ally facing. */
    private static RoundDriver fixedFacing(List<Player> players) {
        return new RoundDriver() {
            @Override public void advanceOneTick(RoundState round) { }
            @Override public double facingDegrees(PlayerId id) {
                return players.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow()
                        .side() == Side.T ? 0 : 180;
            }
        };
    }

    /** One built scenario's driver plus the actual subject {@link Player} instance it
     * registered. {@link TacticalAi} itself only ever looks a player up by
     * {@link PlayerId} value, so passing back a fresh {@code Player} with the same id
     * would work too - pairing them here just avoids ever constructing a second,
     * divergent {@code Player} for the same id by accident. */
    private record Scenario(TacticalAi tactical, Player subject) { }

    /** Builds one complete, isolated scenario: a lone T player (bound to a SMOKE
     * objective toward ZONE_LEFT when {@code bound} is true, unbound otherwise) plus
     * two CT enemies, one believed to be in each of the map's two symmetric zones, so
     * both ZONE_LEFT and ZONE_RIGHT carry genuinely equal raw opportunity for both
     * SMOKE and FLASH before any gameplan bonus is applied. */
    private static Scenario scenario(GridMap map, boolean bound) {
        GridPosition originCell = new GridPosition(2, 0);
        GridPosition leftCell = new GridPosition(0, 0);
        GridPosition rightCell = new GridPosition(4, 0);
        Player subject = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(originCell), 200),
                Attributes.AVERAGE);
        Player ctLeft = new Player(new PlayerId(2), Side.CT, new Mover(map, map.cellCenter(leftCell), 200),
                Attributes.AVERAGE);
        Player ctRight = new Player(new PlayerId(3), Side.CT, new Mover(map, map.cellCenter(rightCell), 200),
                Attributes.AVERAGE);
        List<Player> all = List.of(subject, ctLeft, ctRight);

        RoundRules rules = new RoundRules(300, 32, 100, 400, List.of());
        RoundState round = new RoundState(rules, map, all, subject.id());
        Engine engine = new Engine(new MatchSetup(map.mapId()), 7L);
        RoundSimulator simulator = new RoundSimulator(engine, round, map,
                List.of(new StaticSightBlocker(map)), dummyWeapon(), fixedFacing(all));

        Map<PlayerId, UtilityObjective> utilityObjectives = bound
                ? Map.of(subject.id(), new UtilityObjective(UtilityKind.SMOKE, new ZoneId("ZONE_LEFT")))
                : Map.of();
        TacticalAi tactical = new TacticalAi(map, all, new ZoneId("ZONE_LEFT"), new ZoneId("ZONE_RIGHT"),
                new AiWeights("test-utility-isolation", Map.of()), new Rng(1L), Map.of(), Map.of(), utilityObjectives);
        tactical.attachSimulator(simulator);

        // Two mirrored, equally confident sightings - one enemy per side zone - give both
        // ThrowSmoke and ThrowFlash a genuine tie between ZONE_LEFT and ZONE_RIGHT absent
        // any gameplan bonus.
        simulator.beliefStateOf(subject.id())
                .update(new EnemyBelief(ctLeft.id(), new ZoneId("ZONE_LEFT"), 0, 1.0, InfoSource.SIGHT));
        simulator.beliefStateOf(subject.id())
                .update(new EnemyBelief(ctRight.id(), new ZoneId("ZONE_RIGHT"), 0, 1.0, InfoSource.SIGHT));

        return new Scenario(tactical, subject);
    }

    @Test
    void aSmokeUtilityObjectiveNeverBiasesAFlashSearch() {
        GridMap map = twoZoneMap();
        Scenario bound = scenario(map, true);
        Scenario unbound = scenario(map, false);

        List<TacticalAction> boundCandidates = bound.tactical().utilityCandidatesForTesting(bound.subject(), 0);
        List<TacticalAction> unboundCandidates = unbound.tactical().utilityCandidatesForTesting(unbound.subject(), 0);

        ZoneId boundFlashZone = boundCandidates.stream()
                .filter(ThrowFlash.class::isInstance).map(c -> ((ThrowFlash) c).zone()).findFirst().orElseThrow();
        ZoneId unboundFlashZone = unboundCandidates.stream()
                .filter(ThrowFlash.class::isInstance).map(c -> ((ThrowFlash) c).zone()).findFirst().orElseThrow();
        assertEquals(unboundFlashZone, boundFlashZone,
                "a SMOKE-kind gameplan objective must never bias the independently-run FLASH search");

        ZoneId boundSmokeZone = boundCandidates.stream()
                .filter(ThrowSmoke.class::isInstance).map(c -> ((ThrowSmoke) c).zone()).findFirst().orElseThrow();
        ZoneId unboundSmokeZone = unboundCandidates.stream()
                .filter(ThrowSmoke.class::isInstance).map(c -> ((ThrowSmoke) c).zone()).findFirst().orElseThrow();
        assertNotEquals(unboundSmokeZone, boundSmokeZone,
                "the SMOKE-kind gameplan objective must visibly change SMOKE target selection");
        assertEquals(new ZoneId("ZONE_LEFT"), boundSmokeZone,
                "the bound player's SMOKE objective requests ZONE_LEFT, which must win its tie with ZONE_RIGHT");
    }
}
