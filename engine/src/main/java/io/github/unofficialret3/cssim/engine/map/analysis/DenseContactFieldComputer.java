package io.github.unofficialret3.cssim.engine.map.analysis;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Computes a DENSE, exhaustive-over-a-sampled-grid T/CT contact-timing field, deliberately
 * NOT bounded to site-entry staging points the way {@link ContactPointComputer} is.
 *
 * <p>This is explicitly out-of-band research data for a future facing-integration
 * follow-up — wiring richer "who can see whom, when" data into
 * {@code engine.core.KnowledgeBasedFacing} (see {@code FACING-prework.md} and this gate's
 * design doc §0/§2.6, which scopes approach-lane/contact-geometry computation into this
 * gate but explicitly defers wiring it into facing). It is NOT consumed by {@link
 * MapAnalysis}, templates, or match loading — nothing in the normal editor/match-loading
 * path calls this class. Regenerate it via the {@code :tools:regenerateDenseContactField}
 * Gradle task, which writes one file per map under {@code data/maps/analysis/dense-contact/}
 * via {@link DenseContactFieldJson}.
 *
 * <p>Cost is deliberately accepted here in exchange for density: {@link
 * ContactPointComputer} is bounded to a handful of staging points per design doc §2.9's
 * cost note, but this class instead samples every {@link #SAMPLE_STRIDE}th walkable cell
 * in both axes and checks every pair drawn from that same sampled set — roughly the
 * sampled cell count squared, not the full map's cell count squared. This is acceptable
 * only because it is run by choice, offline, never on the editor or match-loading path.
 *
 * <p>No {@code HashMap}/{@code HashSet} is used — candidates are collected into an {@link
 * ArrayList} in row-major scan order, and the result is sorted via an explicit {@link
 * Comparator}, matching {@link ContactPointComputer}'s own determinism discipline
 * (CLAUDE.md 1.1), even though this output is never consumed by decision-relevant engine
 * code.
 */
public final class DenseContactFieldComputer {

    /**
     * Every {@code SAMPLE_STRIDE}th cell in both axes is a candidate — a 3x3 grid
     * subsample, per the project owner's explicit choice. This keeps the exhaustive
     * pairwise check to roughly 1/81st of the full O(n^2) cost while staying dense
     * enough to be useful as research data (see {@code DECISIONS.md}).
     */
    public static final int SAMPLE_STRIDE = 3;

    private DenseContactFieldComputer() {
    }

    /**
     * Computes contact timing for every visible pair drawn from a sampled candidate
     * grid.
     *
     * <p>The candidate set is every walkable cell {@code (x, y)} on {@code map} where
     * {@code x % SAMPLE_STRIDE == 0 && y % SAMPLE_STRIDE == 0}. Both the T and CT sides
     * of every pair are drawn from this SAME sampled set — any sampled point could in
     * principle be occupied by either side — unlike {@link ContactPointComputer}, which
     * draws each side from that side's own site-entry staging points.
     *
     * <p>For every pair {@code (tCandidate, ctCandidate)} in the candidate set (including
     * a candidate paired with itself — a legitimate "both sides could physically meet at
     * this exact point" entry, not a bug to filter out), a cell unreachable by that side
     * (non-finite travel time) is skipped; otherwise the pair is checked for line of
     * sight and, if visible, recorded at tick {@code floor(max(tArrival, ctArrival))}.
     *
     * @param map     the map to sample candidates from and check line of sight against
     * @param tField  T-side travel time, used to skip candidates unreachable by T and to
     *                compute contact tick
     * @param ctField CT-side travel time, used to skip candidates unreachable by CT and
     *                to compute contact tick
     * @return every visible, reachable-by-both sampled pair's contact timing, sorted by
     *         tick ascending then by T cell then CT cell (deterministic tie-break,
     *         matching {@link ContactPointComputer}'s exact ordering)
     * @throws NullPointerException if any argument is null
     */
    public static List<ContactPoint> compute(GridMap map, TravelTimeField tField, TravelTimeField ctField) {
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(tField, "tField");
        Objects.requireNonNull(ctField, "ctField");

        List<GridPosition> candidates = new ArrayList<>();
        for (int y = 0; y < map.height(); y++) {
            if (y % SAMPLE_STRIDE != 0) continue;
            for (int x = 0; x < map.width(); x++) {
                if (x % SAMPLE_STRIDE != 0) continue;
                if (map.cellAt(x, y).walkable()) {
                    candidates.add(new GridPosition(x, y));
                }
            }
        }

        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        List<ContactPoint> result = new ArrayList<>();
        for (GridPosition tCandidate : candidates) {
            double tArrival = tField.at(tCandidate);
            if (!Double.isFinite(tArrival)) continue;
            for (GridPosition ctCandidate : candidates) {
                double ctArrival = ctField.at(ctCandidate);
                if (!Double.isFinite(ctArrival)) continue;
                if (!LineOfSight.isVisible(tCandidate, ctCandidate, blockers)) continue;
                int tick = (int) Math.floor(Math.max(tArrival, ctArrival));
                result.add(new ContactPoint(tCandidate, ctCandidate, tick));
            }
        }
        result.sort(Comparator.comparingInt(ContactPoint::tick)
                .thenComparingInt(p -> p.tCell().y()).thenComparingInt(p -> p.tCell().x())
                .thenComparingInt(p -> p.ctCell().y()).thenComparingInt(p -> p.ctCell().x()));
        return result;
    }
}
