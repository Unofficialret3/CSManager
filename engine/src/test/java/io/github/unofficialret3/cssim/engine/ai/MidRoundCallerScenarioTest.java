package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.tactics.*;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full-round integration scenarios for {@code MidRoundCaller} (roadmap gate 2, Phase
 * 4, Task 23) - one level above {@code MidRoundCallerTest}'s direct {@code choose}
 * calls: these drive real {@code RoundSimulator}/{@code advanceOneTick} cycles through
 * {@link GameplanPhaseExecutor}, exactly as a live match would. Fixture construction
 * mirrors {@link GameplanPhaseExecutorTest} and {@link GameplanPhaseExecutorMidRoundTest}
 * exactly (same package, same helpers, duplicated here since the originals are {@code
 * private} to those classes) - isolated filler entities (ten AVERAGE-attribute players,
 * an otherwise-empty map/round) so nothing outside the mechanism under test can
 * influence a result.
 */
class MidRoundCallerScenarioTest {

    private static GridMap arena01() {
        Path dataDir = Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static AiWeights weights() {
        return new AiWeights("test-midround-caller-scenario", Map.of());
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
    void aFragAtOneSiteAndSoundsAtTheOtherLeadsToASplitOnTheQuieterSite() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var splitA = new GameplanPhase("split-a", definition("split-a", map, "A_SITE"), List.of());
        var splitB = new GameplanPhase("split-b", definition("split-b", map, "B_SITE"), List.of());
        var gather = new GameplanPhase("gather", definition("gather", map, "T_SPAWN"), List.of(
                new PhaseTransition("split-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("split-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(gather, splitA, splitB), "gather");

        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // A frag (DEATH_INFO) is the strongest possible confirmation an enemy holds
        // A_SITE - MidRoundCaller's siteWeakness term (1 - confidence) scores that as
        // a heavily-defended, "loud" site not worth splitting into. Mere footsteps
        // (SOUND) at B_SITE are much lower-confidence evidence - scored as comparatively
        // weak/undefended, i.e. the "quieter" site, and favored for the split.
        simulator.beliefStateOf(new PlayerId(1)).update(
                new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), 0, 0.95, InfoSource.DEATH_INFO));
        simulator.beliefStateOf(new PlayerId(1)).update(
                new EnemyBelief(new PlayerId(7), new ZoneId("B_SITE"), 0, 0.1, InfoSource.SOUND));

        // Past MIN_PHASE_DURATION_TICKS (50) plus call delivery delay (5); the evidence
        // gap here (roughly 0.64 even after decay by tick 50) is far larger than the
        // 0.1 margin-to-call, so this clears margin on the very first evaluation - no
        // need to drive anywhere near a forced-call ceiling.
        for (int tick = 0; tick < 80; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("split-b", executor.currentPhaseIdForTesting(Side.T),
                "the quieter B_SITE (low decayed confidence -> high siteWeakness) must be favored over the loud, strongly-held A_SITE");
    }

    @Test
    void lowAdaptabilityKeepsThePreviouslyLeadingOptionAcrossReevaluations() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var optA = new GameplanPhase("opt-a", definition("opt-a", map, "A_SITE"), List.of());
        var optB = new GameplanPhase("opt-b", definition("opt-b", map, "B_SITE"), List.of());
        var gather = new GameplanPhase("gather", definition("gather", map, "T_SPAWN"), List.of(
                new PhaseTransition("opt-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("opt-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(gather, optA, optB), "gather");

        // adaptability 0.0 is maximally sticky, mirroring MidRoundCallerTest's own
        // "stubborn" fixture. patience 1.0 stretches the forced-call ceiling to its
        // max (900 ticks), so this scenario is decided by margin-clearing against a
        // slowly-decaying keepCurrent score, never by the forced-call floor - the
        // sticky bonus alone has to do the work.
        var profile = new IglProfile(List.of(), 0.0, 0.0, 1.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // Evaluation cycles 1 (ticks 0-199): A_SITE carries a steady sighting
        // (siteWeakness 0.20); B_SITE carries none (uncertainty-penalised, net
        // -0.15). The gap (0.35) is far wider than any single-tick noise swing
        // (+/-0.1 per candidate), so "opt-a" is recorded as the leading option from
        // the very first evaluation (tick 50, before any sticky bonus even applies)
        // and stays there through this whole window. A's own score (0.20, or 0.40
        // once stickied) stays well under keepCurrent's still-high early score plus
        // margin (worst case with noise, margin cannot clear before tick ~300), so no
        // call fires yet - this is deliberately weak enough to leave room for
        // evaluation cycle 2's mild shift before anything is decided.
        for (int tick = 0; tick < 200; tick++) {
            simulator.beliefStateOf(new PlayerId(1)).update(
                    new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), simulator.currentTick(), 0.80, InfoSource.SIGHT));
            simulator.advanceOneTick();
        }
        assertEquals("gather", executor.currentPhaseIdForTesting(Side.T),
                "evidence this early/weak must not have cleared margin yet");

        // Evaluation cycles 2 (ticks 200-229, a short window): evidence mildly shifts -
        // B_SITE now also carries a sighting (siteWeakness 0.201) that, taken alone,
        // edges out A_SITE's steady 0.20 - by design, only barely. "opt-a" (not
        // "opt-b") is the previousLeadingOptionId fed back into every evaluation, so
        // low adaptability grants it a fixed 0.2 sticky bonus every tick here, giving
        // a noise-vs-margin gap of stickyBonusMagnitude(0.2) - (B's raw edge over A,
        // here 0.001) = 0.199 between opt-a's total (0.401) and opt-b's un-stickied
        // 0.201 - deliberately as close to the un-reachable 0.2 ceiling (stickyBonus
        // itself, since noiseMagnitude*2 == stickyBonusMagnitude in this weight set)
        // as this scenario's non-vacuousness allows: the SMALLER B's raw edge over A,
        // the LARGER this gap, so making that edge razor-thin (rather than wider, as
        // it might seem intuitive to try) is what maximizes safety margin against
        // noise here - a wider raw edge for B would shrink the gap, not grow it.
        for (int tick = 200; tick < 230; tick++) {
            simulator.beliefStateOf(new PlayerId(1)).update(
                    new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), simulator.currentTick(), 0.80, InfoSource.SIGHT));
            simulator.beliefStateOf(new PlayerId(1)).update(
                    new EnemyBelief(new PlayerId(7), new ZoneId("B_SITE"), simulator.currentTick(), 0.799, InfoSource.SIGHT));
            simulator.advanceOneTick();
        }

        // Evaluation cycles 3 (ticks 230-499): the mild shift passes - B_SITE's
        // sighting is superseded by a much stronger one (siteWeakness 0.05), clearly
        // the worse option again, restoring a wide margin for the rest of the
        // evaluation window in which the eventual (margin-cleared) call is made.
        for (int tick = 230; tick < 500; tick++) {
            simulator.beliefStateOf(new PlayerId(1)).update(
                    new EnemyBelief(new PlayerId(6), new ZoneId("A_SITE"), simulator.currentTick(), 0.80, InfoSource.SIGHT));
            simulator.beliefStateOf(new PlayerId(1)).update(
                    new EnemyBelief(new PlayerId(7), new ZoneId("B_SITE"), simulator.currentTick(), 0.95, InfoSource.SIGHT));
            simulator.advanceOneTick();
        }

        assertEquals("opt-a", executor.currentPhaseIdForTesting(Side.T),
                "the option that led first must be the one eventually called, not opt-b's later, milder edge");
    }

    @Test
    void aNearTieBetweenTwoOptionsKeepsCurrentRatherThanCallingEither() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        var optA = new GameplanPhase("opt-a", definition("opt-a", map, "A_SITE"), List.of());
        var optB = new GameplanPhase("opt-b", definition("opt-b", map, "B_SITE"), List.of());
        var gather = new GameplanPhase("gather", definition("gather", map, "T_SPAWN"), List.of(
                new PhaseTransition("opt-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("opt-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(gather, optA, optB), "gather");

        // No IglProfile supplied -> IglProfile.NEUTRAL (patience 0.5, forced-call
        // ceiling 600 ticks). Neither site carries any evidence at all, so both
        // candidates score identically (an uncertainty-penalised -0.15) apart from
        // independent per-candidate noise (+/-0.1) - a genuine near-tie, and nowhere
        // near clearing margin against keepCurrent's score, which is still well
        // above 0.4 anywhere in this test's drive window (well short of the 600-tick
        // forced-call ceiling too).
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players);
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        for (int tick = 0; tick < 300; tick++) {
            simulator.advanceOneTick();
        }

        assertEquals("gather", executor.currentPhaseIdForTesting(Side.T),
                "a near-tie with weak evidence on both sides must keep the current phase rather than calling either option");
    }

    @Test
    void repeatedEvaluationDoesNotOscillateBetweenTwoCloseOptions() {
        GridMap map = arena01();
        List<Player> players = tenPlayers(map);
        var tactical = new TacticalAi(map, players, new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L));
        var wrapped = new NoOpDriver();

        // opt-a and opt-b each have a CALLER_ISSUED transition back to the other, so
        // real back-and-forth is structurally possible if the anti-oscillation
        // mechanism (keepCurrent's fresh, high score on every new phase entry, plus
        // the forced-call ceiling being far off) ever failed - this is the Review
        // Focus section's named risk.
        var optA = new GameplanPhase("opt-a", definition("opt-a", map, "A_SITE"),
                List.of(new PhaseTransition("opt-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var optB = new GameplanPhase("opt-b", definition("opt-b", map, "B_SITE"),
                List.of(new PhaseTransition("opt-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var gather = new GameplanPhase("gather", definition("gather", map, "T_SPAWN"), List.of(
                new PhaseTransition("opt-a", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED),
                new PhaseTransition("opt-b", new ElapsedRoundTicksAtLeast(0), TransitionKind.CALLER_ISSUED)));
        var plan = new GameplanPlan("p", "rev-1", map.mapId(), Side.T, "p", List.of(gather, optA, optB), "gather");

        // patience 0.0 keeps the forced-call ceiling at its minimum (300 ticks), so the
        // first commit (out of "gather") is reached quickly and deterministically. The
        // *second* ceiling (measured from whichever phase actually gets entered) falls
        // ~300 ticks after that entry, i.e. comfortably outside this test's 550-tick
        // drive window - enough room for "many evaluation cycles... well past several
        // evaluation cycles" without ever reaching a second forced decision point.
        var profile = new IglProfile(List.of(), 0.0, 0.0, 0.0);
        var executor = new GameplanPhaseExecutor(wrapped, tactical, Map.of(Side.T, plan),
                Map.of(Side.T, fiveT()), Map.of(Side.T, new PlayerId(1)), map, players, Map.of(Side.T, profile));
        var round = freshRound(map, players);
        var simulator = newSimulator(round, map, tactical, executor);
        executor.attachSimulator(simulator);

        // Neither site carries any evidence at all - both candidates score an
        // identically uncertainty-penalised base every tick, differing only by
        // independent per-candidate noise (+/-0.1): "within noiseMagnitude of each
        // other every tick" taken to its limit (zero base gap). That also keeps
        // every commit in this test strictly forced-ceiling-driven, never
        // margin-driven - a tied/negative base score can never clear
        // keepCurrentBaseMagnitude (0.6) + marginToCall (0.1) on its own, no matter
        // how the noise draws fall, so the *timing* of each commit is exactly
        // deterministic (every 300 ticks from a phase's own entry). Only the FIRST
        // commit's winner is a real noise-driven coin flip (no previousLeadingOptionId
        // exists yet at that first evaluation); the instant that first winner is
        // recorded, its own un-amplified base score plus a full stickyBonusMagnitude
        // (0.2, low adaptability) exactly equals the noise-difference range's own
        // supremum, which is never actually attained - so from the very next tick
        // onward that same option is locked in unconditionally, not just by
        // likelihood, until the next forced-call tick re-evaluates from a fresh phase.
        List<String> observed = new ArrayList<>();
        for (int tick = 0; tick < 550; tick++) {
            simulator.advanceOneTick();
            observed.add(executor.currentPhaseIdForTesting(Side.T));
        }

        int transitions = 0;
        for (int i = 1; i < observed.size(); i++) {
            if (!observed.get(i).equals(observed.get(i - 1))) transitions++;
        }
        assertTrue(transitions <= 1, "expected at most one phase change with tied evidence, saw " + transitions
                + " transitions across " + observed.stream().distinct().toList());
    }
}
