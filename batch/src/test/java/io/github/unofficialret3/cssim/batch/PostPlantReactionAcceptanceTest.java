package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-C, review Finding 1: a real, committed, reproducible replacement for the
 * task-3 implementer's uncommitted probe. Drives the same seven frozen BO1 fixtures
 * {@code SpatialAcceptance} uses (seeds 210100–210106, the same fixtures Task 1's
 * {@code docs/j/spatial-2-1/baseline-failure-traces.md} traces 1 and 4 were drawn from),
 * tick by tick, and directly asserts the two objective-outcome claims the review asked to
 * be reproducible:
 *
 * <ul>
 *   <li><b>Trace 1 (post-plant no-reaction):</b> every CT alive and standing on the
 *   planted site at the moment of a completed plant, who is still alive 45 ticks later
 *   in the same (still-running) round, must have left that exact grid cell — no CT
 *   silently freezes on the site for the whole post-plant reaction window. Roadmap
 *   §2.1-D refinement: a CT whose plant-time cell is its own <em>selected RETAKE
 *   destination</em> with static sight of the planted bomb, while at least one T is
 *   still alive to contest a defuse (or a teammate's defuse is in progress), is a
 *   scored decision to guard the bomb, not trace 1's unscored freeze; it is counted in
 *   a separate {@code heldRetake45} column rather than silently passed. The exemption is bounded structurally, not by a tuned count:
 *   at most <em>one</em> guard per plant (one CT watching the bomb is a guard; further
 *   stationary CTs on the same plant are the frozen-team shape and count as {@code
 *   froze45}), and none once every T is dead (the public living count then makes
 *   standing instead of defusing wrong). Guards must also stay a strict minority of
 *   on-site CTs, so reacting remains the norm.</li>
 *   <li><b>Uncontested stays ({@code uncontested45}):</b> a CT still on its plant-time
 *   cell 45 ticks after the plant while <em>no</em> T is alive and the bomb is not
 *   being defused should have been defusing. This is a separate, retained defect
 *   column, not a hold. The Task 4 fix-round tightening exposed exactly one such case
 *   (Map3-BO1, player 5 at (107,65), one cell from the bomb at (107,66), tick 13866,
 *   4 CTs / 0 Ts alive), which the previous RETAKE-hold exemption had silently
 *   credited as a guard. Its probable root cause (not yet traced tick by tick) is
 *   action selection — Defuse is Gaussian-scored like any action and the §2.1-C
 *   urgent-defuse override only fires at the last safe review — outside route policy;
 *   the count is pinned to {@link
 *   #KNOWN_UNCONTESTED_STAYS} so any change — the fix or a new occurrence — must be
 *   reviewed and the pin updated, never absorbed.</li>
 *   <li><b>Objective outcome shift:</b> across all seven maps, the defused share of
 *   plant-decided rounds ({@code defused / (defused + exploded)}) must clear a floor far
 *   above the old nearest-edge/no-reaction code's ~4% (5 defused / 123 exploded, per the
 *   report's uncommitted probe on base {@code f31d582}) — the committed reference run
 *   (Task 4, commit {@code 17a5b3e} onward) measures 53 defused / 59 exploded, a ~47%
 *   share.</li>
 * </ul>
 *
 * <p>Per-fixture and aggregate counts are written to {@code
 * docs/j/spatial-2-1/task-3-postplant-reaction/results.txt} exactly as observed by this
 * test, so the "fixed" claim can be reproduced with:
 * {@code ./gradlew :batch:test --tests '*PostPlantReactionAcceptanceTest'} — see that
 * file's committed copy for the reference run.
 */
class PostPlantReactionAcceptanceTest {

    /** Retained, reviewed count of uncontested stays (see the class Javadoc): a known
     *  action-selection defect, pinned rather than bounded so it cannot drift silently. */
    private static final int KNOWN_UNCONTESTED_STAYS = 1;

    private record PendingCheck(int checkTick, PlayerId player, GridPosition at) { }

    private record FixtureResult(String name, int plants, int onSitePlantCts, int froze45, int heldRetake45,
            int uncontested45, int defused, int exploded, int elimination, int timeExpired) { }

    @Test
    void ctsOnTheSiteAtPlantReactWithin45TicksAndDefusesOutnumberExplosions() throws Exception {
        var inputs = MatchInputs.load("", 1);
        List<FixtureResult> results = new ArrayList<>();
        for (int index = 0; index < 7; index++) {
            long seed = 210100L + index;
            String name = "Map" + (index + 1) + "-BO1";
            GridMap map = inputs.setup().mapPool().get(index).map();
            var session = SpatialAcceptance.fixture(inputs, index, seed);
            results.add(run(name, session, map));
        }

        StringBuilder text = new StringBuilder();
        text.append("# Post-plant reaction evidence (roadmap §2.1-C review Finding 1)\n");
        text.append("# Reproduce: ./gradlew :batch:test --tests '*PostPlantReactionAcceptanceTest'\n");
        text.append("# froze45: stayed on its plant-time cell without a scored retake reason (the trace-1 shape).\n");
        text.append("# heldRetake45: stayed because that cell IS its selected RETAKE destination with static sight\n");
        text.append("#   of the planted bomb while a T lives or a teammate defuses; at most one per plant (roadmap\n");
        text.append("#   §2.1-D: reported separately, never counted as a reaction).\n");
        text.append("# uncontested45: stayed although no T was alive and nobody defused -- should have defused\n");
        text.append("#   (retained known action-selection defect, pinned; see the test's Javadoc).\n");
        text.append(String.format(Locale.ROOT, "%-14s %6s %14s %8s %12s %13s %8s %8s %10s %10s%n", "fixture", "plants",
                "onSitePlant", "froze45", "heldRetake45", "uncontested45", "defused", "exploded", "eliminate", "timeExp"));
        int plants = 0, onSite = 0, froze = 0, held = 0, uncontested = 0, defused = 0, exploded = 0, elimination = 0,
                timeExpired = 0;
        for (FixtureResult r : results) {
            text.append(String.format(Locale.ROOT, "%-14s %6d %14d %8d %12d %13d %8d %8d %10d %10d%n", r.name(),
                    r.plants(), r.onSitePlantCts(), r.froze45(), r.heldRetake45(), r.uncontested45(), r.defused(),
                    r.exploded(), r.elimination(), r.timeExpired()));
            plants += r.plants(); onSite += r.onSitePlantCts(); froze += r.froze45(); held += r.heldRetake45();
            uncontested += r.uncontested45();
            defused += r.defused(); exploded += r.exploded(); elimination += r.elimination(); timeExpired += r.timeExpired();
        }
        text.append(String.format(Locale.ROOT,
                "%-14s %6d %14d %8d %12d %13d %8d %8d %10d %10d%n", "TOTAL", plants, onSite, froze, held, uncontested,
                defused, exploded, elimination, timeExpired));
        System.out.println(text);

        Path out = Path.of("build/reports/postplant-reaction");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.txt"), text.toString());

        assertTrue(plants > 0, "the sample includes real plants");
        assertTrue(onSite > 0, "the sample includes CTs on the site at plant time: nonvacuous check");
        assertEquals(0, froze, "no CT on the planted site may freeze for the whole 45-tick reaction window "
                + "without a selected retake position that sees the bomb");
        // Staying is only exempt as one contested bomb guard per plant (classifier above);
        // guards must stay a strict minority of on-site CTs so reacting remains the norm.
        assertTrue(2 * held < onSite, "held-retake stays " + held + " of " + onSite);
        assertEquals(KNOWN_UNCONTESTED_STAYS, uncontested, "uncontested stays changed: review the retained defect "
                + "(a fix lowers it, a new occurrence raises it) and update the pin deliberately");
        int finalDefused = defused, finalExploded = exploded;
        double defusedShare = (double) defused / (defused + exploded);
        // The base (pre-Task-3) probe measured a ~4% defused share (5/123); this floor is
        // set well above that and comfortably below the reference run's ~47% (53/59), so a
        // regression back toward the old no-reaction behavior fails loudly.
        assertTrue(defusedShare > 0.20, () -> "defused share " + defusedShare + " (" + finalDefused + " defused / "
                + finalExploded + " exploded) fell back toward the old no-reaction baseline");
    }

    /** Drives one fixture to completion, tracking post-plant CT reaction and round outcomes. */
    private static FixtureResult run(String name, MatchSession session, GridMap map) {
        int plants = 0, onSite = 0, defused = 0, exploded = 0, elimination = 0, timeExpired = 0;
        int[] froze = {0};
        int[] held = {0};
        int[] uncontested = {0};
        List<PendingCheck> pending = new ArrayList<>();
        int seenEvents = 0;
        while (!session.engine().isFinished()) {
            session.advance(1, true);
            var events = session.engine().state().eventStream().events();
            for (int i = seenEvents; i < events.size(); i++) {
                Event event = events.get(i);
                if (event instanceof BombPlanted planted) {
                    plants++;
                    for (Player p : session.engine().round().players()) {
                        if (p.side() != Side.CT || !p.alive()) continue;
                        GridPosition at = map.gridPositionOf(p.mover().position());
                        ZoneId zone = map.cellAt(at.x(), at.y()).zoneId();
                        if (planted.site().equals(zone)) {
                            onSite++;
                            pending.add(new PendingCheck(planted.tickIndex() + 45, p.id(), at));
                        }
                    }
                } else if (event instanceof RoundEnded ended) {
                    pending.clear(); // any check that did not mature before round end is dropped, not counted
                    switch (ended.outcome().reason()) {
                        case BOMB_DEFUSED -> defused++;
                        case BOMB_EXPLODED -> exploded++;
                        case ELIMINATION -> elimination++;
                        case TIME_EXPIRED -> timeExpired++;
                    }
                }
            }
            seenEvents = events.size();
            if (session.hasRound() && !session.engine().round().isOver()) {
                int now = session.engine().state().tickIndex();
                var due = pending.stream().filter(c -> c.checkTick() == now).toList();
                if (!due.isEmpty()) {
                    GridPosition bomb = switch (session.engine().round().bomb().state()) {
                        case Planted planted -> planted.position();
                        case Defusing defusing -> defusing.position();
                        default -> null;
                    };
                    List<SpatialSnapshot> snapshots = session.engine().spatialSnapshots();
                    // A hold only guards something while a T could still contest the
                    // defuse (the living-T count is public: kill feed/scoreboard) or a
                    // teammate's defuse is in progress; otherwise the stay is uncontested
                    // and the CT should have been defusing.
                    boolean contested = !session.engine().round().livingPlayers(Side.T).isEmpty()
                            || session.engine().round().bomb().state() instanceof Defusing;
                    // All due checks share one plant (same plant tick + 45): at most one
                    // CT per plant may be credited as that plant's bomb guard.
                    boolean[] guardCredited = {false};
                    for (PendingCheck check : due) {
                        session.engine().round().players().stream().filter(p -> p.id().equals(check.player())
                                && p.alive()).findFirst().ifPresent(p -> {
                            GridPosition at = map.gridPositionOf(p.mover().position());
                            if (!at.equals(check.at())) return;
                            boolean heldRetake = bomb != null && contested && !guardCredited[0] && snapshots.stream()
                                    .filter(s -> s.player().equals(p.id())).findFirst()
                                    .flatMap(SpatialSnapshot::review)
                                    .filter(r -> r.key().startsWith("RETAKE|") && r.selected().equals(java.util.Optional.of(at)))
                                    .isPresent()
                                    && LineOfSight.isVisible(at, bomb, List.of(new StaticSightBlocker(map)));
                            if (!contested) {
                                uncontested[0]++;
                            } else if (heldRetake) {
                                held[0]++;
                                guardCredited[0] = true;
                            } else {
                                froze[0]++;
                            }
                        });
                    }
                    pending.removeAll(due);
                }
            }
        }
        return new FixtureResult(name, plants, onSite, froze[0], held[0], uncontested[0], defused, exploded, elimination,
                timeExpired);
    }
}
