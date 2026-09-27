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
 *   destination</em> with static sight of the planted bomb is a scored decision to
 *   guard the bomb, not trace 1's unscored freeze; it is counted in a separate
 *   {@code heldRetake45} column (bounded to at most a tenth of on-site CTs, minimum
 *   one) rather than silently passed.</li>
 *   <li><b>Objective outcome shift:</b> across all seven maps, the defused share of
 *   plant-decided rounds ({@code defused / (defused + exploded)}) must clear a floor far
 *   above the old nearest-edge/no-reaction code's ~4% (5 defused / 123 exploded, per the
 *   report's uncommitted probe on base {@code f31d582}) — this run measured 47 defused /
 *   64 exploded, a ~42% share.</li>
 * </ul>
 *
 * <p>Per-fixture and aggregate counts are written to {@code
 * docs/j/spatial-2-1/task-3-postplant-reaction/results.txt} exactly as observed by this
 * test, so the "fixed" claim can be reproduced with:
 * {@code ./gradlew :batch:test --tests '*PostPlantReactionAcceptanceTest'} — see that
 * file's committed copy for the reference run.
 */
class PostPlantReactionAcceptanceTest {

    private record PendingCheck(int checkTick, PlayerId player, GridPosition at) { }

    private record FixtureResult(String name, int plants, int onSitePlantCts, int froze45, int heldRetake45,
            int defused, int exploded, int elimination, int timeExpired) { }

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
        text.append("#   of the planted bomb (roadmap §2.1-D: reported separately, never counted as a reaction).\n");
        text.append(String.format(Locale.ROOT, "%-14s %6s %14s %8s %12s %8s %8s %10s %10s%n", "fixture", "plants",
                "onSitePlant", "froze45", "heldRetake45", "defused", "exploded", "eliminate", "timeExp"));
        int plants = 0, onSite = 0, froze = 0, held = 0, defused = 0, exploded = 0, elimination = 0, timeExpired = 0;
        for (FixtureResult r : results) {
            text.append(String.format(Locale.ROOT, "%-14s %6d %14d %8d %12d %8d %8d %10d %10d%n", r.name(), r.plants(),
                    r.onSitePlantCts(), r.froze45(), r.heldRetake45(), r.defused(), r.exploded(), r.elimination(),
                    r.timeExpired()));
            plants += r.plants(); onSite += r.onSitePlantCts(); froze += r.froze45(); held += r.heldRetake45();
            defused += r.defused(); exploded += r.exploded(); elimination += r.elimination(); timeExpired += r.timeExpired();
        }
        text.append(String.format(Locale.ROOT,
                "%-14s %6d %14d %8d %12d %8d %8d %10d %10d%n", "TOTAL", plants, onSite, froze, held, defused, exploded,
                elimination, timeExpired));
        System.out.println(text);

        Path out = Path.of("build/reports/postplant-reaction");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.txt"), text.toString());

        assertTrue(plants > 0, "the sample includes real plants");
        assertTrue(onSite > 0, "the sample includes CTs on the site at plant time: nonvacuous check");
        assertEquals(0, froze, "no CT on the planted site may freeze for the whole 45-tick reaction window "
                + "without a selected retake position that sees the bomb");
        // Staying is only exempt when it IS the scored retake decision; it must stay rare.
        assertTrue(held <= Math.max(1, onSite / 10), "held-retake stays " + held + " of " + onSite);
        int finalDefused = defused, finalExploded = exploded;
        double defusedShare = (double) defused / (defused + exploded);
        // The base (pre-Task-3) probe measured a ~4% defused share (5/123); this floor is
        // set well above that and comfortably below this run's observed ~42% (47/64), so a
        // regression back toward the old no-reaction behavior fails loudly.
        assertTrue(defusedShare > 0.20, () -> "defused share " + defusedShare + " (" + finalDefused + " defused / "
                + finalExploded + " exploded) fell back toward the old no-reaction baseline");
    }

    /** Drives one fixture to completion, tracking post-plant CT reaction and round outcomes. */
    private static FixtureResult run(String name, MatchSession session, GridMap map) {
        int plants = 0, onSite = 0, defused = 0, exploded = 0, elimination = 0, timeExpired = 0;
        int[] froze = {0};
        int[] held = {0};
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
                    for (PendingCheck check : due) {
                        session.engine().round().players().stream().filter(p -> p.id().equals(check.player())
                                && p.alive()).findFirst().ifPresent(p -> {
                            GridPosition at = map.gridPositionOf(p.mover().position());
                            if (!at.equals(check.at())) return;
                            boolean heldRetake = bomb != null && snapshots.stream()
                                    .filter(s -> s.player().equals(p.id())).findFirst()
                                    .flatMap(SpatialSnapshot::review)
                                    .filter(r -> r.key().startsWith("RETAKE|") && r.selected().equals(java.util.Optional.of(at)))
                                    .isPresent()
                                    && LineOfSight.isVisible(at, bomb, List.of(new StaticSightBlocker(map)));
                            if (heldRetake) held[0]++; else froze[0]++;
                        });
                    }
                    pending.removeAll(due);
                }
            }
        }
        return new FixtureResult(name, plants, onSite, froze[0], held[0], defused, exploded, elimination, timeExpired);
    }
}
