package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.Kill;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.SpatialSnapshot;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-E active-map facing evidence for Task 1's trace 2 ("killed with a direct
 * 180° back turn", {@code docs/j/spatial-2-1/baseline-failure-traces.md}), on the same
 * seven frozen BO1 fixtures (seeds 210100–210106, {@code SpatialAcceptance.fixture}).
 *
 * <p>Method, declared before results: for every {@link Kill} event, the victim's facing
 * (read from {@link SpatialSnapshot#facingDegrees()} right after the kill tick; a dead
 * player's facing is frozen at its last pre-combat update) is compared with the bearing
 * from the victim to the killer. Kills are bucketed by that angular mismatch: inside the
 * 90° cone (≤45°), 45–90°, 90–135° and back-turn (>135°). Every outside-cone kill is
 * classified from the victim's state at the end of the <em>previous</em> tick: tracking
 * a different visible enemy (mandated target priority owns facing), no belief about the
 * killer (no permitted information), a stale/inaccurate belief, or a fresh belief naming
 * the killer's zone — only the last is a failure a permitted-information attention
 * policy could clearly have prevented. Whole matches diverge between code versions,
 * so this is a distribution comparison, not a per-kill one. Results go to {@code
 * build/reports/facing-kill-bearing/results.txt}; reference runs are committed under
 * {@code docs/j/spatial-2-1/task-5-facing/}.
 */
class FacingKillBearingAcceptanceTest {

    /** Why a victim was not facing its killer, judged from the end of the previous tick. */
    private enum Cause {
        /** Tracking a different, visible enemy: mandated target priority owned the facing. */
        ENGAGED,
        /** No belief at all about the killer: no permitted information to face. */
        NO_INFO,
        /** A belief, but older than {@link #FRESH_TICKS} or naming a zone the killer was not in. */
        STALE,
        /** A belief naming the killer's zone, but updated within {@link #TURN_TICKS}: too
         *  recent for even a 180° turn at the physical turn cap (typically the fatal
         *  engagement's own gunfire). */
        LATE,
        /** A fresh belief naming the killer's actual zone, old enough to have turned: the
         *  facing layer's own share. */
        FRESH
    }

    /** Ticks a 180° turn takes at {@code KnowledgeBasedFacing}'s 360°/s turn cap. */
    private static final int TURN_TICKS = 5;

    /** A belief at most this old (3 s) counts as fresh. */
    private static final int FRESH_TICKS = 30;

    private static final class Tally {
        int kills, inCone, side, rear, backTurn;
        final int[] outside = new int[Cause.values().length];
        final int[] back = new int[Cause.values().length];

        void add(double delta, Cause cause) {
            kills++;
            if (delta <= 45.0) { inCone++; return; }
            outside[cause.ordinal()]++;
            if (delta <= 90.0) side++;
            else if (delta <= 135.0) rear++;
            else { backTurn++; back[cause.ordinal()]++; }
        }

        String row(String name) {
            return String.format(Locale.ROOT, "%-18s %6d %6d %6.1f%% %6d %6d %6d %6.1f%% | %5d %5d %5d %5d %5d | %5d %5d %5d %5d %5d%n",
                    name, kills, inCone, kills == 0 ? 0 : 100.0 * inCone / kills, side, rear, backTurn,
                    kills == 0 ? 0 : 100.0 * backTurn / kills, outside[0], outside[1], outside[2], outside[3], outside[4],
                    back[0], back[1], back[2], back[3], back[4]);
        }
    }

    @Test
    void recordsVictimFacingAgainstKillerBearingOnActiveMaps() throws Exception {
        var inputs = MatchInputs.load("", 1);
        Tally all = new Tally();
        Map<String, Tally> perFixture = new LinkedHashMap<>();
        // Optional wider sample for analysis (FACING_SEEDS_PER_MAP=n adds seeds +1000, +2000, ...);
        // the committed reference runs use the default of one frozen fixture per map.
        String extra = System.getenv("FACING_SEEDS_PER_MAP");
        int seedsPerMap = extra == null ? 1 : Integer.parseInt(extra);
        for (int run = 0; run < 7 * seedsPerMap; run++) {
            int index = run % 7;
            long seed = 210100L + index + 1000L * (run / 7);
            String name = "Map" + (index + 1) + "-BO1" + (run < 7 ? "" : "/s" + seed);
            var session = SpatialAcceptance.fixture(inputs, index, seed);
            var map = inputs.setup().mapPool().get(index).map();
            Tally fixture = new Tally();
            Map<PlayerId, PlayerId> previousTarget = new LinkedHashMap<>();
            Map<String, EnemyBelief> previousBelief = new LinkedHashMap<>();
            int seenEvents = 0;
            while (!session.engine().isFinished()) {
                session.advance(1, true);
                var events = session.engine().state().eventStream().events();
                if (session.hasRound()) {
                    Map<PlayerId, SpatialSnapshot> snapshots = new LinkedHashMap<>();
                    for (SpatialSnapshot snapshot : session.engine().spatialSnapshots()) snapshots.put(snapshot.player(), snapshot);
                    for (int i = seenEvents; i < events.size(); i++) {
                        Event event = events.get(i);
                        if (!(event instanceof Kill kill)) continue;
                        SpatialSnapshot victim = snapshots.get(kill.victim());
                        SpatialSnapshot killer = snapshots.get(kill.killer());
                        if (victim == null || killer == null) continue;
                        double delta = mismatch(victim.facingDegrees(), victim.position(), killer.position());
                        var killerCell = map.gridPositionOf(killer.position());
                        ZoneId killerZone = map.cellAt(killerCell.x(), killerCell.y()).zoneId();
                        Cause cause = cause(previousTarget.get(kill.victim()), kill.killer(),
                                previousBelief.get(kill.victim().value() + ">" + kill.killer().value()), killerZone,
                                kill.tickIndex());
                        fixture.add(delta, cause);
                        all.add(delta, cause);
                    }
                    previousTarget.clear();
                    previousBelief.clear();
                    if (!session.engine().round().isOver()) {
                        var simulator = session.engine().simulator();
                        for (Player observer : session.engine().round().players()) {
                            if (!observer.alive()) continue;
                            PlayerId target = simulator.combatStatusOf(observer.id()).target();
                            if (target != null) previousTarget.put(observer.id(), target);
                            for (Player enemy : session.engine().round().players()) {
                                if (enemy.side() == observer.side()) continue;
                                simulator.beliefStateOf(observer.id()).beliefAbout(enemy.id()).ifPresent(belief ->
                                        previousBelief.put(observer.id().value() + ">" + enemy.id().value(), belief));
                            }
                        }
                    }
                }
                seenEvents = events.size();
            }
            perFixture.put(name, fixture);
        }

        StringBuilder text = new StringBuilder();
        text.append("# Victim facing vs killer bearing at the kill tick (roadmap §2.1-E; Task 1 trace 2)\n");
        text.append("# Reproduce: ./gradlew :batch:test --tests '*FacingKillBearingAcceptanceTest'\n");
        text.append("# cone = mismatch <= 45 deg (killer inside the 90 deg view cone); side 45-90; rear 90-135;\n");
        text.append("# back = >135 deg. Cause of each outside-cone (left block) / back-turn (right block) kill,\n");
        text.append("# judged at the end of the previous tick: eng = tracking a different visible enemy (mandated\n");
        text.append("# target priority); none = no belief about the killer; stale = belief older than 30 ticks or\n");
        text.append("# naming a zone the killer was not in; late = belief naming the killer's zone but updated\n");
        text.append("# <= 5 ticks before the kill (less than a 180 deg turn at the turn cap); fresh = older (but\n");
        text.append("# <= 30 ticks) belief naming the killer's zone - the share the facing layer could address.\n");
        text.append(String.format(Locale.ROOT, "%-18s %6s %6s %7s %6s %6s %6s %7s | %5s %5s %5s %5s %5s | %5s %5s %5s %5s %5s%n",
                "fixture", "kills", "cone", "cone%", "side", "rear", "back", "back%", "eng", "none", "stale", "late",
                "fresh", "eng", "none", "stale", "late", "fresh"));
        perFixture.forEach((name, tally) -> text.append(tally.row(name)));
        text.append(all.row("TOTAL"));
        System.out.println(text);
        Path out = Path.of("build/reports/facing-kill-bearing");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.txt"), text.toString());

        assertTrue(all.kills > 300, "a real sample of kills: " + all.kills);
    }

    /** Classifies one outside-cone kill from the victim's previous-tick state. */
    private static Cause cause(PlayerId target, PlayerId killer, EnemyBelief belief, ZoneId killerZone, int tick) {
        if (target != null && !target.equals(killer)) return Cause.ENGAGED;
        if (belief == null) return Cause.NO_INFO;
        int age = tick - belief.lastUpdatedTick();
        if (age > FRESH_TICKS || !belief.lastKnownZone().equals(killerZone)) return Cause.STALE;
        return age <= TURN_TICKS ? Cause.LATE : Cause.FRESH;
    }

    /** Absolute angular difference, in [0, 180], between a facing and the victim-to-killer bearing. */
    private static double mismatch(double facing, Position victim, Position killer) {
        double bearing = Math.toDegrees(Math.atan2(killer.y() - victim.y(), killer.x() - victim.x()));
        double diff = (facing - bearing) % 360.0;
        if (diff < -180.0) diff += 360.0;
        if (diff > 180.0) diff -= 360.0;
        return Math.abs(diff);
    }
}
