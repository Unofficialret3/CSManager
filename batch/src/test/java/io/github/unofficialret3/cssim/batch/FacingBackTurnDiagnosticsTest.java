package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.Kill;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.SpatialSnapshot;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Follow-up diagnostics for Task 1's trace 2 ("killed with a direct 180° back turn"),
 * built on {@link FacingKillBearingAcceptanceTest}'s method and cause taxonomy (the
 * {@code cause} rule below is a verbatim copy, so both tools bucket identically). Read-only:
 * it only observes public diagnostics ({@link SpatialSnapshot}, combat status, beliefs)
 * after each tick and never feeds anything back into the match.
 *
 * <p>Method, declared before results. For every back-turn kill (victim facing more than
 * 135° from the victim-to-killer bearing):
 * <ol>
 *   <li><b>Route direction split.</b> The victim's "route-ahead" bearing is recomputed
 *       from its previous-tick snapshot exactly as {@code GeometryFacingPlanner}'s route
 *       preview does it: the farthest waypoint within the first 24 remaining waypoints
 *       and 18 cells up to which the whole route stays statically visible (the route's
 *       next corner), else the next waypoint. A victim with no such bearing is {@code
 *       stationary}. A moving victim's killer is {@code ahead} when the killer bearing is
 *       within ±45° of route-ahead (half the 90° sight cone: the killer would have been in
 *       view had the victim simply looked at its route's next corner), {@code behind}
 *       beyond 135° and {@code side} in between.</li>
 *   <li><b>Why not route-ahead.</b> For each {@code none}-cause {@code ahead} kill the
 *       victim's last attention decision (the post-kill snapshot; a dead player's is
 *       frozen) is summarised: its intent source, whether its chosen anchor was itself
 *       within 45° of route-ahead, whether the actual facing still lagged the anchor by
 *       more than 10° (turn-rate), and which score terms were active.</li>
 *   <li><b>Exact-axis facings.</b> Victim facings of exactly 0.0°, 90°, 180°/-180° and
 *       -90° are counted, with whether an attention decision existed at all and whether
 *       the chosen anchor's own bearing was exactly that value (a decided facing) — a
 *       never-reviewed player would have no attention snapshot and keep the constructor
 *       default 0.0°.</li>
 * </ol>
 * Environment: {@code FACING_SEEDS_PER_MAP} (default 1), {@code FACING_FIRST_K} (first
 * seed block k, default 0; seed = 210100 + map index + 1000·k) and {@code FACING_MAPS}
 * (comma-separated 1-based map numbers, default all seven). Output: {@code
 * build/reports/facing-back-turn-diagnostics/results.txt}; reference runs are committed
 * under {@code docs/j/spatial-2-1/task-5-facing/trace2-investigation/}.
 */
class FacingBackTurnDiagnosticsTest {

    private enum Cause { ENGAGED, NO_INFO, STALE, LATE, FRESH }

    private enum Direction { STATIONARY, AHEAD, SIDE, BEHIND }

    private static final int TURN_TICKS = 5;
    private static final int FRESH_TICKS = 30;
    /** Same bounds as {@code GeometryFacingPlanner.ROUTE_PREVIEW_CELLS} / {@code HORIZON_CELLS}. */
    private static final int ROUTE_PREVIEW_CELLS = 24;
    private static final int HORIZON_CELLS = 18;
    private static final double AHEAD_DEGREES = 45.0;
    private static final int MAX_EXAMPLES = 25;

    /** Per-(cause, direction) and per-fixture counts plus the collected detail. */
    private static final class Tally {
        int kills, backTurn;
        final int[][] cells = new int[Cause.values().length][Direction.values().length];
        void add(Cause cause, Direction direction) { backTurn++; cells[cause.ordinal()][direction.ordinal()]++; }
    }

    @Test
    void splitsBackTurnKillsByRouteDirectionAndChecksExactAxisFacings() throws Exception {
        var inputs = MatchInputs.load("", 1);
        int seedsPerMap = env("FACING_SEEDS_PER_MAP", 1);
        int firstK = env("FACING_FIRST_K", 0);
        List<Integer> maps = new ArrayList<>();
        String mapFilter = System.getenv("FACING_MAPS");
        if (mapFilter == null) for (int i = 1; i <= 7; i++) maps.add(i);
        else for (String part : mapFilter.split(",")) maps.add(Integer.parseInt(part.trim()));

        Tally all = new Tally();
        Map<String, Tally> perFixture = new LinkedHashMap<>();
        Map<String, Integer> aheadWhy = new TreeMap<>();
        Map<String, Integer> axis = new TreeMap<>();
        Map<String, Integer> noneProfile = new TreeMap<>();
        List<String> examples = new ArrayList<>();
        int aliveReviews = 0, aliveNoAttention = 0, aliveNoAttentionZeroFacing = 0;

        for (int k = firstK; k < firstK + seedsPerMap; k++) {
            for (int mapNumber : maps) {
                int index = mapNumber - 1;
                long seed = 210100L + index + 1000L * k;
                String name = "Map" + mapNumber + "-BO1/s" + seed;
                var session = SpatialAcceptance.fixture(inputs, index, seed);
                GridMap map = inputs.setup().mapPool().get(index).map();
                List<SightBlocker> staticOnly = List.of(new StaticSightBlocker(map));
                Tally fixture = new Tally();
                Map<PlayerId, PlayerId> previousTarget = new LinkedHashMap<>();
                Map<String, EnemyBelief> previousBelief = new LinkedHashMap<>();
                Map<PlayerId, SpatialSnapshot> previousSnapshot = new LinkedHashMap<>();
                int seenEvents = 0;
                while (!session.engine().isFinished()) {
                    FacingKillBearingAcceptanceTest.step(session);
                    var events = session.engine().state().eventStream().events();
                    if (session.hasRound()) {
                        Map<PlayerId, SpatialSnapshot> snapshots = new LinkedHashMap<>();
                        for (SpatialSnapshot snapshot : session.engine().spatialSnapshots()) snapshots.put(snapshot.player(), snapshot);
                        for (int i = seenEvents; i < events.size(); i++) {
                            if (!(events.get(i) instanceof Kill kill)) continue;
                            SpatialSnapshot victim = snapshots.get(kill.victim());
                            SpatialSnapshot killer = snapshots.get(kill.killer());
                            // Same round as the kill: the victim must be its dead, frozen self, not a respawn.
                        assertTrue(victim != null && killer != null && !victim.alive(), "kill-tick snapshot of " + kill);
                            fixture.kills++;
                            all.kills++;
                            double killerBearing = bearing(victim.position(), killer.position());
                            double facing = victim.facingDegrees();
                            countAxis(axis, facing, victim, map, previousTarget.get(kill.victim()) != null);
                            if (angle(facing, killerBearing) <= 135.0) continue;
                            var killerCell = map.gridPositionOf(killer.position());
                            ZoneId killerZone = map.cellAt(killerCell.x(), killerCell.y()).zoneId();
                            Cause cause = cause(previousTarget.get(kill.victim()), kill.killer(),
                                    previousBelief.get(kill.victim().value() + ">" + kill.killer().value()), killerZone,
                                    kill.tickIndex());
                            SpatialSnapshot before = previousSnapshot.get(kill.victim());
                            Optional<Double> ahead = before == null ? Optional.empty() : routeAhead(before, map, staticOnly);
                            Direction direction = ahead.isEmpty() ? Direction.STATIONARY
                                    : angle(ahead.get(), killerBearing) <= AHEAD_DEGREES ? Direction.AHEAD
                                    : angle(ahead.get(), killerBearing) <= 135.0 ? Direction.SIDE : Direction.BEHIND;
                            fixture.add(cause, direction);
                            all.add(cause, direction);
                            if (cause == Cause.NO_INFO) noneProfile.merge(String.format(Locale.ROOT, "%-10s action=%-8s intent=%s",
                                    direction.name().toLowerCase(Locale.ROOT),
                                    before == null ? "-" : before.action().map(a -> a.getClass().getSimpleName()).orElse("-"),
                                    victim.attention().map(a -> a.intentSource()).orElse("-")), 1, Integer::sum);
                            if (cause == Cause.NO_INFO && direction == Direction.AHEAD) {
                                String why = why(victim, ahead.get(), map);
                                aheadWhy.merge(why, 1, Integer::sum);
                                if (examples.size() < MAX_EXAMPLES) examples.add(String.format(Locale.ROOT,
                                        "%s tick=%d killer=%d victim=%d action=%s facing=%.1f killerBearing=%.1f routeAhead=%.1f %s | %s",
                                        name, kill.tickIndex(), kill.killer().value(), kill.victim().value(),
                                        before.action().map(a -> a.getClass().getSimpleName()).orElse("-"), facing,
                                        killerBearing, ahead.get(), why, attentionText(victim, map)));
                            }
                        }
                        previousTarget.clear();
                        previousBelief.clear();
                        previousSnapshot.clear();
                        previousSnapshot.putAll(snapshots);
                        if (!session.engine().round().isOver()) {
                            var simulator = session.engine().simulator();
                            for (Player observer : session.engine().round().players()) {
                                if (!observer.alive()) continue;
                                SpatialSnapshot own = snapshots.get(observer.id());
                                aliveReviews++;
                                if (own != null && own.attention().isEmpty()) {
                                    aliveNoAttention++;
                                    if (own.facingDegrees() == 0.0) aliveNoAttentionZeroFacing++;
                                }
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
        }

        StringBuilder text = new StringBuilder();
        text.append("# Back-turn kill direction split and exact-axis facing check (trace 2 follow-up)\n");
        text.append(String.format(Locale.ROOT, "# seedsPerMap=%d firstK=%d maps=%s%n", seedsPerMap, firstK, maps));
        text.append("# Back-turn = victim facing >135 deg from killer bearing. Cause as in FacingKillBearingAcceptanceTest.\n");
        text.append("# Direction of the killer relative to the victim's previous-tick route-ahead bearing (route's next\n");
        text.append("# statically visible corner, as GeometryFacingPlanner previews it): stat = no route (stationary),\n");
        text.append("# ahd = within 45 deg, side = 45-135 deg, bhd = beyond 135 deg.\n\n");
        text.append(String.format(Locale.ROOT, "%-20s %6s %5s | %s%n", "fixture", "kills", "back", header()));
        perFixture.forEach((name, tally) -> text.append(String.format(Locale.ROOT, "%-20s %6d %5d | %s%n",
                name, tally.kills, tally.backTurn, row(tally))));
        text.append(String.format(Locale.ROOT, "%-20s %6d %5d | %s%n%n", "TOTAL", all.kills, all.backTurn, row(all)));
        text.append("# Per cause, back-turn kills by direction (stat / ahd / side / bhd):\n");
        for (Cause cause : Cause.values()) {
            int[] c = all.cells[cause.ordinal()];
            text.append(String.format(Locale.ROOT, "%-8s stat=%4d ahd=%4d side=%4d bhd=%4d%n",
                    cause.name().toLowerCase(Locale.ROOT), c[0], c[1], c[2], c[3]));
        }
        text.append("\n# none + ahd kills: victim's last attention decision (intent source; chosen anchor within 45 deg of\n");
        text.append("# route-ahead?; facing lagging anchor >10 deg?; active terms on the chosen anchor: ev = belief\n");
        text.append("# evidence, tm = teammate-coverage discount, smoke = known-smoke discount):\n");
        aheadWhy.forEach((why, count) -> text.append(String.format(Locale.ROOT, "%5d  %s%n", count, why)));
        text.append("\n# none-cause back-turn kills by direction, victim action (previous tick) and last attention intent source:\n");
        noneProfile.forEach((key, count) -> text.append(String.format(Locale.ROOT, "%5d  %s%n", count, key)));
        text.append("\n# Exact-axis victim facings over all kills (value: total / no attention snapshot / anchor bearing\n");
        text.append("# exactly equal to the facing, i.e. a decided facing):\n");
        axis.forEach((key, count) -> text.append(String.format(Locale.ROOT, "%5d  %s%n", count, key)));
        text.append(String.format(Locale.ROOT,
                "%n# Alive in-round player-ticks: %d; without any attention snapshot: %d (of which facing exactly 0.0: %d)%n",
                aliveReviews, aliveNoAttention, aliveNoAttentionZeroFacing));
        text.append("\n# First ").append(MAX_EXAMPLES).append(" none + ahd examples:\n");
        examples.forEach(line -> text.append(line).append('\n'));
        System.out.println(text);
        Path out = Path.of("build/reports/facing-back-turn-diagnostics");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.txt"), text.toString());

        assertTrue(all.kills > 100, "a real sample of kills: " + all.kills);
    }

    private static String header() {
        StringBuilder s = new StringBuilder();
        for (Cause cause : Cause.values()) s.append(String.format(Locale.ROOT, "%-19s ",
                cause.name().toLowerCase(Locale.ROOT).substring(0, Math.min(5, cause.name().length())) + " st/ah/sd/bh"));
        return s.toString();
    }

    private static String row(Tally tally) {
        StringBuilder s = new StringBuilder();
        for (Cause cause : Cause.values()) {
            int[] c = tally.cells[cause.ordinal()];
            s.append(String.format(Locale.ROOT, "%4d%4d%4d%4d    ", c[0], c[1], c[2], c[3]));
        }
        return s.toString();
    }

    /** Route-ahead bearing, mirroring GeometryFacingPlanner.routePreviewBearing from snapshot data. */
    private static Optional<Double> routeAhead(SpatialSnapshot snapshot, GridMap map, List<SightBlocker> staticOnly) {
        if (snapshot.remainingWaypointCount() == 0 || snapshot.route().isEmpty()) return Optional.empty();
        GridPosition observer = map.gridPositionOf(snapshot.position());
        GridPosition next = snapshot.route().get(0);
        GridPosition corner = null;
        List<GridPosition> preview = snapshot.route().subList(0, Math.min(ROUTE_PREVIEW_CELLS, snapshot.route().size()));
        for (GridPosition waypoint : preview) {
            if (waypoint.equals(observer)) continue;
            if (Math.hypot(waypoint.x() - observer.x(), waypoint.y() - observer.y()) > HORIZON_CELLS
                    || !LineOfSight.isVisible(observer, waypoint, staticOnly)) break;
            corner = waypoint;
        }
        if (corner == null && !next.equals(observer)) corner = next;
        return corner == null ? Optional.empty() : Optional.of(bearing(snapshot.position(), map.cellCenter(corner)));
    }

    /** Why a none-cause, route-ahead back-turn victim was not looking up its route. */
    private static String why(SpatialSnapshot victim, double ahead, GridMap map) {
        if (victim.attention().isEmpty()) return "no-attention-snapshot";
        var attention = victim.attention().get();
        double anchorBearing = bearing(victim.position(), map.cellCenter(attention.anchor()));
        boolean anchorAhead = angle(anchorBearing, ahead) <= AHEAD_DEGREES;
        boolean lagging = angle(anchorBearing, victim.facingDegrees()) > 10.0;
        StringBuilder terms = new StringBuilder();
        for (var term : attention.terms()) {
            if (term.label().equals("evidence") && term.value() > 0) terms.append(" ev");
            if (term.label().equals("teammate") && term.value() < 0) terms.append(" tm");
            if (term.label().equals("smoke") && term.value() < 0) terms.append(" smoke");
        }
        return "intent=" + attention.intentSource() + " anchorAhead=" + anchorAhead + " lagging=" + lagging
                + " decision=" + attention.decision() + " terms=[" + terms.toString().trim() + "]";
    }

    private static String attentionText(SpatialSnapshot victim, GridMap map) {
        if (victim.attention().isEmpty()) return "no attention";
        var a = victim.attention().get();
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "decisionTick=%d anchor=%s anchorBearing=%.1f cands=%d",
                a.tick(), a.anchor(), bearing(victim.position(), map.cellCenter(a.anchor())), a.candidateCount()));
        for (var term : a.terms()) s.append(String.format(Locale.ROOT, " %s=%.2f", term.label(), term.value()));
        return s.toString();
    }

    private static void countAxis(Map<String, Integer> axis, double facing, SpatialSnapshot victim, GridMap map,
                                  boolean tracking) {
        String value = facing == 0.0 ? "0" : facing == 90.0 ? "90" : facing == -90.0 ? "-90"
                : Math.abs(facing) == 180.0 ? "180" : null;
        if (value == null) return;
        axis.merge(String.format(Locale.ROOT, "%4s total", value), 1, Integer::sum);
        if (victim.attention().isEmpty()) {
            axis.merge(String.format(Locale.ROOT, "%4s no-attention", value), 1, Integer::sum);
            return;
        }
        double anchor = bearing(victim.position(), map.cellCenter(victim.attention().get().anchor()));
        if (angle(anchor, facing) == 0.0) axis.merge(String.format(Locale.ROOT, "%4s anchor-exact", value), 1, Integer::sum);
        else axis.merge(String.format(Locale.ROOT, "%4s anchor-differs, %s", value,
                tracking ? "tracking a combat target" : "no combat target"), 1, Integer::sum);
    }

    /** Verbatim copy of {@link FacingKillBearingAcceptanceTest}'s rule. */
    private static Cause cause(PlayerId target, PlayerId killer, EnemyBelief belief, ZoneId killerZone, int tick) {
        if (target != null && !target.equals(killer)) return Cause.ENGAGED;
        if (belief == null) return Cause.NO_INFO;
        int age = tick - belief.lastUpdatedTick();
        if (age > FRESH_TICKS || !belief.lastKnownZone().equals(killerZone)) return Cause.STALE;
        return age <= TURN_TICKS ? Cause.LATE : Cause.FRESH;
    }

    private static int env(String name, int fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : Integer.parseInt(value);
    }

    private static double bearing(Position from, Position to) {
        return Math.toDegrees(Math.atan2(to.y() - from.y(), to.x() - from.x()));
    }

    /** Absolute angular difference in [0, 180]. */
    private static double angle(double a, double b) {
        double diff = (a - b) % 360.0;
        if (diff < -180.0) diff += 360.0;
        if (diff > 180.0) diff -= 360.0;
        return Math.abs(diff);
    }
}
