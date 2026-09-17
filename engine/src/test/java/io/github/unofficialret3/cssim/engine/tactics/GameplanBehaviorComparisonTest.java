package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalogLoader;
import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Block I P3's own vertical-slice proof - deliberately not routed through
 * StandardRound/BatchRunner/LiveRound (no production path consumes a gameplan yet). */
class GameplanBehaviorComparisonTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static RoleCatalog roles() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return RoleCatalogLoader.load(dataDir.resolve("roles.json"));
    }

    private static GameplanDefinition load(String fileName, GridMap map) {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GameplanLoader.load(dataDir.resolve("tactics/" + fileName), map, roles()::contains);
    }

    /** Ticks of MID presence among a plan's five T players, over the round's first
     * 200 ticks (20 seconds), averaged over several seeds. */
    private static double averageMidPresenceTicks(GameplanDefinition plan, GridMap map, AiWeights weights,
            long seedBase, int seeds) {
        long totalMidTicks = 0;
        for (int s = 0; s < seeds; s++) {
            long seed = seedBase + s;
            List<Player> tPlayers = new ArrayList<>();
            var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
            for (int i = 0; i < 5; i++) {
                tPlayers.add(new Player(new PlayerId(i + 1), Side.T,
                        new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
            }
            List<Player> ctPlayers = new ArrayList<>();
            var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
            for (int i = 0; i < 5; i++) {
                ctPlayers.add(new Player(new PlayerId(i + 6), Side.CT,
                        new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
            }
            List<Player> all = new ArrayList<>();
            all.addAll(tPlayers);
            all.addAll(ctPlayers);

            var assignment = new GameplanAssignment(plan, tPlayers.stream().map(Player::id).toList());
            var zoneObjectives = assignment.zoneObjectivesByPlayer();
            var utilityObjectives = assignment.utilityObjectivesByPlayer();

            var engine = new Engine(new MatchSetup(map.mapId()), seed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                    RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                    List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
            var round = new RoundState(rules, map, all, tPlayers.getFirst().id());
            var tactical = new TacticalAi(map, all, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                    weights, engine.state().rng(),
                    Map.of(), zoneObjectives, utilityObjectives);
            var look = new KnowledgeBasedFacing(tactical, map, all);
            var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)),
                    dummyWeapon(), look);
            look.attachSimulator(simulator);
            tactical.attachSimulator(simulator);

            for (int tick = 0; tick < 200 && !round.isOver(); tick++) {
                simulator.advanceOneTick();
                for (Player p : tPlayers) {
                    if (!p.alive()) continue;
                    var cell = map.gridPositionOf(p.mover().position());
                    var zone = map.cellAt(cell.x(), cell.y()).zoneId();
                    if (zone != null && zone.equals(new ZoneId("MID"))) totalMidTicks++;
                }
            }
        }
        return totalMidTicks / (double) seeds;
    }

    private static io.github.unofficialret3.cssim.engine.combat.WeaponDefinition dummyWeapon() {
        return new io.github.unofficialret3.cssim.engine.combat.WeaponDefinition(
                "test_weapon", "Test Weapon", io.github.unofficialret3.cssim.engine.combat.WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    @Test
    void theMidPushPlanSpendsMeasurablyMoreEarlyTimeInMidThanTheDefaultPlan() {
        GridMap map = arena01();
        GameplanDefinition defaultPlan = load("measured-default-t.json", map);
        GameplanDefinition midPush = load("mid-push-t.json", map);
        AiWeights zeroWeights = new AiWeights("test-gameplan-comparison", Map.of());

        double defaultMid = averageMidPresenceTicks(defaultPlan, map, zeroWeights, 100L, 10);
        double midPushMid = averageMidPresenceTicks(midPush, map, zeroWeights, 100L, 10);

        assertTrue(midPushMid > defaultMid,
                () -> "expected mid-push plan (" + midPushMid + " avg MID ticks) to exceed default plan ("
                        + defaultMid + " avg MID ticks)");
    }

    @Test
    void theMidPushPlanSpendsMeasurablyMoreEarlyTimeInMidUnderRealAiWeightsToo() {
        GridMap map = arena01();
        GameplanDefinition defaultPlan = load("measured-default-t.json", map);
        GameplanDefinition midPush = load("mid-push-t.json", map);
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        AiWeights realWeights = io.github.unofficialret3.cssim.engine.ai.AiWeightsLoader.load(
                dataDir.resolve("ai_weights.json"));

        double defaultMid = averageMidPresenceTicks(defaultPlan, map, realWeights, 100L, 10);
        double midPushMid = averageMidPresenceTicks(midPush, map, realWeights, 100L, 10);

        assertTrue(midPushMid > defaultMid,
                () -> "under real AI weights, expected mid-push plan (" + midPushMid + " avg MID ticks) to exceed "
                        + "default plan (" + defaultMid + " avg MID ticks)");
    }
}
