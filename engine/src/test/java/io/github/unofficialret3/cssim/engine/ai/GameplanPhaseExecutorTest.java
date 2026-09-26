package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GameplanPhaseExecutorTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-phase-executor", Map.of());
    }

    private static List<GameplanSlot> slotsAt(String zoneName) {
        List<GameplanSlot> slots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            slots.add(new GameplanSlot("", new ZoneId(zoneName), Optional.empty()));
        }
        return slots;
    }

    private static GameplanDefinition definition(String id, GridMap map, String zoneName) {
        return new GameplanDefinition(id, "rev-1", map.mapId(), Side.T, id, Set.of(TacticArchetype.DEFAULT), slotsAt(zoneName));
    }

    private static List<PlayerId> fiveT() {
        return List.of(new PlayerId(1), new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5));
    }

    private static class NoOpDriver implements RoundDriver {
        int ticks = 0;
        @Override public void advanceOneTick(RoundState round) { ticks++; }
        @Override public double facingDegrees(PlayerId playerId) { return 0; }
    }

    private static List<Player> tenPlayers(GridMap map) {
        List<Player> players = new ArrayList<>();
        var tSpawns = map.walkableCellsInZone(new ZoneId("T_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 1), Side.T, new Mover(map, map.cellCenter(tSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        var ctSpawns = map.walkableCellsInZone(new ZoneId("CT_SPAWN"));
        for (int i = 0; i < 5; i++) {
            players.add(new Player(new PlayerId(i + 6), Side.CT, new Mover(map, map.cellCenter(ctSpawns.get(i)), 200), Attributes.AVERAGE));
        }
        return players;
    }

    private static RoundState freshRound(GridMap map, List<Player> players) {
        var rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        return new RoundState(rules, map, players, new PlayerId(1));
    }

    private static WeaponDefinition dummyWeapon() {
        return new WeaponDefinition("test_weapon", "Test Weapon", WeaponCategory.RIFLE,
                List.of(Side.T, Side.CT), 0, 30, 0.7, 0.97, 4.0, 600);
    }

    private static RoundSimulator newSimulator(RoundState round, GridMap map, TacticalAi tactical, RoundDriver driver) {
        var engine = new Engine(new MatchSetup(map.mapId()), 1L);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        var simulator = new RoundSimulator(engine, round, map, List.of(new StaticSightBlocker(map)), dummyWeapon(), driver);
        tactical.attachSimulator(simulator);
        return simulator;
    }

    @Test
    void delegatesFacingDegreesAndAttentionZoneToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);

        assertEquals(0.0, executor.facingDegrees(new PlayerId(1)));
        assertEquals(Optional.empty(), executor.attentionZone(new PlayerId(1)));
    }

    @Test
    void withNoPlansAdvanceOneTickJustDelegatesToTheWrappedDriver() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(), Map.of(), Map.of(), map, players);
        var round = freshRound(map, players);

        executor.advanceOneTick(round);

        assertEquals(1, wrapped.ticks);
    }

    @Test
    void aPreAgreedTransitionFiresAfterMinimumPhaseDurationAndDeliversACallLater() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.PRE_AGREED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        // A designated (and, here, never-damaged) IGL is supplied, but this is no
        // longer required for a PRE_AGREED transition to be evaluated: the earlier
        // no-designated-IGL gap (a plan with only PRE_AGREED transitions and no
        // designated IGL never evaluating any transition) was closed in a later task
        // - advancePhaseGraph only gates CALLER_ISSUED transitions on a live IGL, not
        // PRE_AGREED ones. Player 1 here is alive throughout, so this test only
        // exercises the PRE_AGREED timing/delivery path either way.
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // Drive through the simulator, not executor.advanceOneTick(round) directly -
        // only RoundSimulator.advanceOneTick() ever bumps the engine's tick clock
        // (via Engine#advanceInternalTick()), and GameplanPhaseExecutor reads that
        // same clock (simulator.currentTick()) for "now". Calling the driver's own
        // advanceOneTick in a bare loop would leave "now" frozen at 0 forever.
        for (int tick = 0; tick < 80; tick++) {
            simulator.advanceOneTick();
        }

        boolean sawMidForPlayerOne = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(players.get(0));
            if (candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID")))) {
                sawMidForPlayerOne = true;
            }
        }
        assertTrue(sawMidForPlayerOne, "the delivered call must rebind player 1 to the new phase's MID objective");
    }

    @Test
    void aCallerIssuedTransitionDoesNotFireOnWeakEvidenceRegardlessOfIglLiveness() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var start = new GameplanPhase("start", definition("start", map, "A_SITE"),
                List.of(new PhaseTransition("end", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var end = new GameplanPhase("end", definition("end", map, "MID"), List.of());
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(start, end), "start");

        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);
        round.applyDamage(new PlayerId(1), 1000);

        // See the sibling test above for why this drives through the simulator rather
        // than calling executor.advanceOneTick(round) directly.
        for (int tick = 0; tick < 80; tick++) {
            simulator.advanceOneTick();
        }

        // There is no dead-IGL gate on CALLER_ISSUED transitions anymore (Task 22
        // removed it - buildView only checks igl != null, never isAlive). The call
        // still never fires here, but for a different reason: "end"'s target zone
        // ("MID") isn't a site, so MidRoundCaller.choose sees zero evidence for it
        // (only an uncertainty penalty, no siteWeakness term), and this test's 80
        // ticks - only ~30 of them past MIN_PHASE_DURATION_TICKS - fall far short of
        // the ~600-tick forced-call ceiling a NEUTRAL IglProfile's patience implies.
        // Weak/no evidence plus not enough elapsed time is what suppresses the call,
        // not the (now-removed) IGL-liveness check.
        List<TacticalAction> candidates = tactical.candidatesForTesting(players.get(1));
        assertFalse(candidates.stream().anyMatch(c -> c instanceof Push push && push.zone().equals(new ZoneId("MID"))),
                "a CALLER_ISSUED transition must not fire on weak evidence within so few elapsed ticks");
    }
}
