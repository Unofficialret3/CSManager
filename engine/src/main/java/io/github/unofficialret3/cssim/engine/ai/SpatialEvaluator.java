package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.Approach;
import io.github.unofficialret3.cssim.engine.map.analysis.DiscoveryQuery;
import io.github.unofficialret3.cssim.engine.map.analysis.DiscoveryResult;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialDiscovery;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The deterministic spatial destination evaluator of roadmap §2.1-C: given an action the
 * existing Gaussian action selector has <em>already</em> chosen, it discovers a bounded
 * candidate shortlist through {@link SpatialDiscovery} (at most {@value
 * SpatialDiscovery#MAX_CANDIDATES} candidates from at most {@value
 * SpatialDiscovery#MAX_INSPECTED} inspected index entries) and scores each with eight
 * normalized, capped terms — objective, cover (inverse directional exposure), useful
 * angles, support/trade, escape, role fit, travel and teammate spacing — weighted by a
 * {@link SpatialProfile} into a total in the declared span {@code [0, 1]}. Ties break on
 * ascending world cell ID, so the ordering is total and stable.
 *
 * <p><b>Ownership.</b> This class never adds an action candidate, never touches the
 * match {@code Rng}, never runs A* (route queries belong to {@link RouteBudget}'s owner)
 * and never mutates anything but its own immutable-per-key static index cache.
 *
 * <p><b>Information.</b> Inputs are static atlas geometry, the observer's own cell and
 * disposition, own-team anchor cells, public objective state (the planted bomb cell)
 * and a single threat reference chosen by the caller from permitted information only
 * (decayed beliefs, public bomb state, or the static enemy spawn). Directional exposure
 * and useful angles are computed from the atlas's sampled {@link Approach}
 * opportunities against that reference — geometry only: this slice deliberately has no
 * hazard or smoke knowledge (roadmap §2.1-D/E wire observer-limited hazards later), and
 * line-of-sight terms use {@link StaticSightBlocker} alone so an unseen dynamic
 * occluder cannot leak into a preference.
 *
 * <p>Package-private: owned by {@link TacticalAi}; results surface through
 * {@code SpatialSnapshot} diagnostics.
 */
final class SpatialEvaluator {

    /** Minimum normalized score lead a challenger needs over a still-legal committed
     *  destination before the commitment switches (roadmap §2.1-C "switching margins"). */
    static final double SWITCH_MARGIN = 0.05;
    /** Larger switch margin protecting a destination freshly chosen by a {@link
     *  Reposition}, so the next ordinary review does not simply walk back to the cell
     *  the player deliberately left. */
    static final double REPOSITION_STICKY_MARGIN = 0.15;
    /** Travel estimate (cells) at which the travel term reaches zero. Placeholder. */
    static final double TRAVEL_NORM_CELLS = 40.0;
    /** A sector counts as threatward/retreat only if its anchor is at least this many
     *  cells nearer/farther from the threat reference than the cell itself. */
    static final double DIRECTION_DELTA_CELLS = 1.5;
    /** Sectors shorter than this (cells) are too short to be a real angle. */
    static final double MIN_SECTOR_RANGE = 2.0;
    /** A sector at least this long (cells) counts toward general openness. */
    static final double OPEN_RANGE = 6.0;
    /** Threatward sightline length (cells) at which the useful-angle term saturates. */
    static final double USEFUL_RANGE_NORM = 10.0;
    /** Teammate distance band (cells) that counts as a trade/support opportunity. */
    static final double SUPPORT_MIN_CELLS = 2.0;
    /** Upper end of {@link #SUPPORT_MIN_CELLS}'s band. */
    static final double SUPPORT_MAX_CELLS = 16.0;
    /** Radius (cells) inside which a teammate anchor softly penalizes a candidate. */
    static final double SPACING_RADIUS_CELLS = 4.0;
    /** Upper bound on one zone index's static representative list. */
    static final int MAX_REPRESENTATIVES = 96;
    /** Approximate number of spatial tiles a zone index is split into. */
    static final int TARGET_TILES = 12;
    /** Bounded per-evaluator cache of static zone indexes (deterministic eviction). */
    static final int INDEX_CACHE_LIMIT = 32;

    /** Term indexes into {@link SpatialProfile#TERM_LABELS}. */
    static final int OBJECTIVE = 0, COVER = 1, ANGLES = 2, SUPPORT = 3, ESCAPE = 4, ROLE = 5, TRAVEL = 6, SPACING = 7;
    private static final int TERMS = 8;

    private final GridMap map;
    private final SpatialAtlas atlas;
    private final SpatialObjectives objectives;
    private final List<SightBlocker> staticBlockers;
    private final LinkedHashMap<String, ZoneIndex> indexCache = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ZoneIndex> eldest) {
            return size() > INDEX_CACHE_LIMIT;
        }
    };

    /**
     * Creates an evaluator over one map's immutable atlas and objective catalog.
     *
     * @param map        the effective map (derived zones installed)
     * @param atlas      the map's static atlas
     * @param objectives the map's effective objective catalog
     */
    SpatialEvaluator(GridMap map, SpatialAtlas atlas, SpatialObjectives objectives) {
        this.map = Objects.requireNonNull(map, "map");
        this.atlas = Objects.requireNonNull(atlas, "atlas");
        this.objectives = Objects.requireNonNull(objectives, "objectives");
        this.staticBlockers = List.of(new StaticSightBlocker(map));
    }

    /** @return the atlas this evaluator scores against */
    SpatialAtlas atlas() {
        return atlas;
    }

    /** @return the objective catalog this evaluator scores against */
    SpatialObjectives objectives() {
        return objectives;
    }

    // ---- Inputs ----------------------------------------------------------------------

    /**
     * The single permitted-information threat reference directional terms are measured
     * against: a zone (travel-distance field), a point (e.g. the public planted bomb
     * cell), or none (directional terms fall back to neutral values).
     *
     * @param zone    the reference zone, or null
     * @param pointId the reference world cell ID, or -1
     * @param label   short evidence label naming the permitted source
     */
    record ThreatRef(ZoneId zone, int pointId, String label) {
        /** @return a reference with no directional information */
        static ThreatRef none() {
            return new ThreatRef(null, -1, "none");
        }

        /** @return whether this reference carries directional information */
        boolean present() {
            return zone != null || pointId >= 0;
        }

        /** @return this reference's cache/identity key */
        String key() {
            return zone != null ? "z:" + zone.value() : pointId >= 0 ? "p:" + pointId : "none";
        }
    }

    /**
     * One destination query.
     *
     * @param observerId   the observer's current world cell ID
     * @param zone         the action's target zone
     * @param profile      the scoring profile
     * @param threat       permitted-information threat reference
     * @param bombId       the public planted bomb cell's world ID, or -1
     * @param teammateIds  own-team anchor cells (committed destination or position)
     * @param commitmentId the still-valid committed destination, or -1
     * @param criticalIds  objective-critical cells discovery must retain when legal
     * @param aggression   the observer's disposition aggression, {@code [-1, 1]}
     */
    record Request(int observerId, ZoneId zone, SpatialProfile profile, ThreatRef threat, int bombId,
            List<Integer> teammateIds, int commitmentId, List<Integer> criticalIds, double aggression) {
        Request {
            Objects.requireNonNull(zone, "zone");
            Objects.requireNonNull(profile, "profile");
            Objects.requireNonNull(threat, "threat");
            teammateIds = List.copyOf(teammateIds);
            criticalIds = List.copyOf(criticalIds);
        }
    }

    /**
     * One scored candidate.
     *
     * @param cellId the candidate's world cell ID
     * @param total  the weighted-mean score in {@code [0, 1]}
     * @param terms  the eight normalized terms, {@link SpatialProfile#TERM_LABELS} order
     * @param member whether the cell is a member of the query's zone
     */
    record Scored(int cellId, double total, List<Double> terms, boolean member) {
        Scored {
            terms = List.copyOf(terms);
        }
    }

    /**
     * A bounded discovery result plus the scored shortlist.
     *
     * @param discovery the raw bounded discovery result
     * @param scored    the discovered candidates, scored and sorted best-first
     */
    record Shortlist(DiscoveryResult discovery, List<Scored> scored) {
        Shortlist {
            scored = List.copyOf(scored);
        }
    }

    // ---- Discovery -------------------------------------------------------------------

    /**
     * Discovers and scores a bounded shortlist for one query: preserved commitment and
     * critical targets first, then (when a zone member) the observer's own cell — staying
     * put is always a legal option — then the representatives of the zone tiles nearest
     * the observer, then the zone's static tile representatives, all bounded by {@link
     * SpatialDiscovery}.
     *
     * @param request the query
     * @return the bounded, scored shortlist (possibly empty if the zone is unreachable)
     */
    Shortlist shortlist(Request request) {
        ZoneIndex index = index(request.zone(), request.threat());
        LinkedHashSet<Integer> support = new LinkedHashSet<>();
        if (index.isMember(request.observerId())) {
            support.add(request.observerId());
        }
        support.addAll(index.nearestTileRepresentatives(atlas.cell(request.observerId()), 2));
        support.addAll(index.representatives);
        List<Integer> anchors = new ArrayList<>(support);
        if (anchors.size() > SpatialDiscovery.MAX_INSPECTED) {
            anchors = anchors.subList(0, SpatialDiscovery.MAX_INSPECTED);
        }
        List<Integer> critical = request.criticalIds().stream()
                .filter(id -> id != request.commitmentId()).distinct().toList();
        DiscoveryResult discovery = SpatialDiscovery.discover(atlas, objectives, new DiscoveryQuery(
                request.observerId(), request.zone(), request.commitmentId(), critical, anchors,
                SpatialDiscovery.MAX_CANDIDATES));
        return new Shortlist(discovery, score(request, discovery.candidateIds()));
    }

    /**
     * Offline/test-only exhaustive reference: scores every legal destination for a
     * query — every zone member in the observer's component plus legal critical targets
     * and commitment. Never called by {@link TacticalAi} during simulation.
     *
     * @param request the query
     * @return every legal destination, scored and sorted best-first
     */
    List<Scored> exhaustive(Request request) {
        int component = atlas.component(request.observerId());
        LinkedHashSet<Integer> domain = new LinkedHashSet<>();
        if (request.commitmentId() >= 0) {
            domain.add(request.commitmentId());
        }
        domain.addAll(request.criticalIds());
        domain.addAll(objectives.memberCellIdsSorted(request.zone()));
        List<Integer> legal = domain.stream()
                .filter(id -> atlas.isWalkableCellId(id) && atlas.component(id) == component).toList();
        return score(request, legal);
    }

    // ---- Scoring ---------------------------------------------------------------------

    /**
     * Scores candidates for one query and sorts them best-first (total descending,
     * then world cell ID ascending — a total, stable order).
     *
     * @param request the query
     * @param ids     candidate world cell IDs (each must be walkable)
     * @return the scored candidates
     */
    List<Scored> score(Request request, List<Integer> ids) {
        ZoneIndex index = index(request.zone(), request.threat());
        GridPosition observer = atlas.cell(request.observerId());
        List<GridPosition> teammates = request.teammateIds().stream().map(atlas::cell).toList();
        GridPosition bomb = request.bombId() >= 0 ? atlas.cell(request.bombId()) : null;
        double weightSum = request.profile().weightSum();
        List<Scored> result = new ArrayList<>(ids.size());
        for (int id : ids) {
            GridPosition cell = atlas.cell(id);
            boolean member = index.isMember(id);
            Features f = member ? index.features(id) : features(id, request.threat());
            double[] t = new double[TERMS];
            t[OBJECTIVE] = objective(request, id, cell, member, bomb);
            t[COVER] = cover(f, request.threat().present());
            t[ANGLES] = angles(f, request.threat().present());
            t[SUPPORT] = support(cell, teammates);
            t[ESCAPE] = escape(f, request.threat().present());
            t[ROLE] = role(f, index, request);
            t[TRAVEL] = travel(octile(observer, cell));
            t[SPACING] = spacing(cell, teammates);
            double weighted = 0;
            List<Double> terms = new ArrayList<>(TERMS);
            for (int i = 0; i < TERMS; i++) {
                double v = clamp01(t[i]);
                terms.add(v);
                weighted += request.profile().weight(i) * v;
            }
            result.add(new Scored(id, weighted / weightSum, terms, member));
        }
        result.sort(Comparator.comparingDouble(Scored::total).reversed().thenComparingInt(Scored::cellId));
        return result;
    }

    /**
     * Re-scores one candidate with an actual route length in place of its straight-line
     * travel estimate — used for A*-verified route finalists.
     *
     * @param request   the query
     * @param scored    the candidate as originally scored
     * @param pathCells the actual route length, in cells
     * @return the candidate with its travel term and total recomputed
     */
    Scored withRouteTravel(Request request, Scored scored, double pathCells) {
        List<Double> terms = new ArrayList<>(scored.terms());
        terms.set(TRAVEL, clamp01(travel(pathCells)));
        double weighted = 0;
        for (int i = 0; i < TERMS; i++) {
            weighted += request.profile().weight(i) * terms.get(i);
        }
        return new Scored(scored.cellId(), weighted / request.profile().weightSum(), terms, scored.member());
    }

    private double objective(Request request, int id, GridPosition cell, boolean member, GridPosition bomb) {
        SpatialProfile profile = request.profile();
        if (bomb != null && profile == SpatialProfile.RETAKE) {
            double proximity = 1 - Math.min(1, octile(cell, bomb) / 14.0);
            if (!member && request.criticalIds().contains(id)) {
                return 0.8; // an authored-analysis CT entry hold/staging cell (SiteEntry)
            }
            boolean sees = LineOfSight.isVisible(cell, bomb, staticBlockers);
            if (!member) {
                return 0.3 * proximity;
            }
            return sees ? 0.7 + 0.3 * proximity : 0.4 * proximity;
        }
        if (bomb != null && profile == SpatialProfile.BOMB_DEFENSE) {
            double d = octile(cell, bomb);
            double sweet = d < 4 ? 0.5 + 0.125 * d : d <= 12 ? 1.0 : Math.max(0.3, 1 - (d - 12) / 12.0);
            boolean sees = LineOfSight.isVisible(cell, bomb, staticBlockers);
            double value = sees ? sweet : 0.2 * sweet;
            return member ? value : 0.5 * value;
        }
        return member ? 1.0 : 0.3;
    }

    private static double cover(Features f, boolean threatPresent) {
        double openness = Math.min(1, f.openSectors / 16.0);
        double excess = threatPresent ? Math.min(1, Math.max(0, f.threatSectors - 1) / 4.0) : 0;
        return 1 - 0.7 * excess - 0.3 * openness;
    }

    private static double angles(Features f, boolean threatPresent) {
        if (!threatPresent) {
            return 0.5;
        }
        return f.threatSectors >= 1 ? Math.min(1, f.bestThreatRange / USEFUL_RANGE_NORM) : 0;
    }

    private static double escape(Features f, boolean threatPresent) {
        double branches = Math.min(1, f.escapeBranches / 3.0);
        double retreat = threatPresent ? (f.retreat ? 1 : 0) : 0.5;
        return 0.6 * branches + 0.4 * retreat;
    }

    private double support(GridPosition cell, List<GridPosition> teammates) {
        int count = 0;
        for (GridPosition teammate : teammates) {
            double d = octile(cell, teammate);
            if (d >= SUPPORT_MIN_CELLS && d <= SUPPORT_MAX_CELLS && LineOfSight.isVisible(cell, teammate, staticBlockers)) {
                count++;
            }
        }
        return Math.min(1, count / 2.0);
    }

    private static double spacing(GridPosition cell, List<GridPosition> teammates) {
        double crowding = 0;
        for (GridPosition teammate : teammates) {
            crowding += Math.max(0, (SPACING_RADIUS_CELLS - octile(cell, teammate)) / SPACING_RADIUS_CELLS);
        }
        return 1 - Math.min(1, crowding);
    }

    private static double role(Features f, ZoneIndex index, Request request) {
        if (!request.threat().present() || !(index.maxThreatDistance > index.minThreatDistance)
                || !Double.isFinite(f.threatDistance)) {
            return 0.5;
        }
        double forward = (index.maxThreatDistance - f.threatDistance) / (index.maxThreatDistance - index.minThreatDistance);
        forward = clamp01(forward);
        double aggression = Math.max(-1, Math.min(1, request.aggression()));
        return 0.5 + 0.5 * aggression * (2 * forward - 1);
    }

    private static double travel(double cells) {
        return 1 - Math.min(1, cells / TRAVEL_NORM_CELLS);
    }

    private static double clamp01(double v) {
        return Double.isFinite(v) ? Math.max(0, Math.min(1, v)) : 0;
    }

    /** Octile grid distance in cells — the admissible straight-line travel estimate
     *  matching Pathfinder's 8-neighbor step costs. */
    static double octile(GridPosition a, GridPosition b) {
        int dx = Math.abs(a.x() - b.x());
        int dy = Math.abs(a.y() - b.y());
        return Math.max(dx, dy) + (Math.sqrt(2) - 1) * Math.min(dx, dy);
    }

    // ---- Static per-cell features ----------------------------------------------------

    /** Static geometric features of one cell relative to one threat reference. */
    private record Features(double threatDistance, int threatSectors, double bestThreatRange, int openSectors,
            boolean retreat, int escapeBranches) {
    }

    /** Package-private so {@link RoutePolicy}'s exposure field measures "threatward" with
     *  exactly this evaluator's definition: travel distance to a threat zone, octile
     *  distance to a threat point, NaN without a reference.
     * @param threat the permitted-information threat reference
     * @param id     a walkable world cell ID
     * @return the cell's threat distance in cells (possibly infinite or NaN) */
    double threatDistance(ThreatRef threat, int id) {
        if (threat.zone() != null) {
            return objectives.distanceCells(threat.zone(), id);
        }
        if (threat.pointId() >= 0) {
            return octile(atlas.cell(id), atlas.cell(threat.pointId()));
        }
        return Double.NaN;
    }

    private Features features(int id, ThreatRef threat) {
        double own = threatDistance(threat, id);
        boolean directional = threat.present() && Double.isFinite(own);
        int threatSectors = 0;
        int open = 0;
        double best = 0;
        boolean retreat = false;
        for (Approach approach : atlas.approaches(id)) {
            if (approach.rangeCells() >= OPEN_RANGE) {
                open++;
            }
            if (!directional || approach.rangeCells() < MIN_SECTOR_RANGE) {
                continue;
            }
            double anchor = threatDistance(threat, approach.anchorId());
            if (!Double.isFinite(anchor)) {
                continue;
            }
            if (anchor < own - DIRECTION_DELTA_CELLS) {
                threatSectors++;
                best = Math.max(best, approach.rangeCells());
            } else if (anchor > own + DIRECTION_DELTA_CELLS) {
                retreat = true;
            }
        }
        return new Features(own, threatSectors, best, open, retreat, atlas.geometry(id).escapeBranchCount());
    }

    // ---- Static zone index -----------------------------------------------------------

    /** Drops the static zone-index memo cache. Package-private: only {@link
     *  TacticalAi#releaseRoundCaches()} calls it, once the round is over. Every index is a
     *  pure function of its key and immutable static data, so a later lookup rebuilds an
     *  identical one (as after an eviction). */
    void clearIndexCache() {
        indexCache.clear();
    }

    /** Returns (building once, then caching) the static index of one zone relative to
     *  one threat reference. Built once per key per evaluator, never per review.
     * @throws IllegalArgumentException if {@code zone} is not in the objective catalog */
    ZoneIndex index(ZoneId zone, ThreatRef threat) {
        String key = zone.value() + "|" + threat.key();
        ZoneIndex cached = indexCache.get(key);
        if (cached != null) {
            return cached;
        }
        ZoneIndex built = new ZoneIndex(zone, threat);
        indexCache.put(key, built);
        return built;
    }

    /**
     * A zone's immutable static index against one threat reference: every member's
     * static features (the "objective/component static-feature extrema" index the atlas
     * proposal recommends) plus a bounded, stable, tile-stratified representative list.
     * Built once per (zone, threat) key; discovery then inspects at most {@value
     * SpatialDiscovery#MAX_INSPECTED} of its entries per review.
     */
    final class ZoneIndex {
        private final LinkedHashMap<Integer, Features> byId = new LinkedHashMap<>();
        private final List<Integer> representatives;
        private final List<Tile> tiles = new ArrayList<>();
        private final double minThreatDistance;
        private final double maxThreatDistance;

        private record Tile(int tx, int ty, double centerX, double centerY, List<Integer> reps) {
        }

        private ZoneIndex(ZoneId zone, ThreatRef threat) {
            List<Integer> members = objectives.memberCellIdsSorted(zone);
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (int id : members) {
                Features f = SpatialEvaluator.this.features(id, threat);
                byId.put(id, f);
                if (Double.isFinite(f.threatDistance)) {
                    min = Math.min(min, f.threatDistance);
                    max = Math.max(max, f.threatDistance);
                }
            }
            this.minThreatDistance = min;
            this.maxThreatDistance = max;
            this.representatives = buildRepresentatives(members, threat.present());
        }

        /** Package-private for the enclosing evaluator only: whether {@code id} is a
         *  member of this index's zone. */
        boolean isMember(int id) {
            return byId.containsKey(id);
        }

        /** Package-private for the enclosing evaluator only: the precomputed static
         *  features of member {@code id} (null for a non-member). */
        Features features(int id) {
            return byId.get(id);
        }

        /** @return this index's bounded representative list, best static tiles first */
        List<Integer> representatives() {
            return representatives;
        }

        private double staticScore(Features f, boolean threatPresent) {
            return (cover(f, threatPresent) + angles(f, threatPresent) + escape(f, threatPresent)) / 3.0;
        }

        private List<Integer> buildRepresentatives(List<Integer> members, boolean threatPresent) {
            if (members.isEmpty()) {
                return List.of();
            }
            int size = Math.max(2, (int) Math.ceil(Math.sqrt(members.size() / (double) TARGET_TILES)));
            LinkedHashMap<Long, List<Integer>> byTile = new LinkedHashMap<>();
            for (int id : members) {
                GridPosition cell = atlas.cell(id);
                long key = ((long) (cell.y() / size) << 32) | (cell.x() / size);
                byTile.computeIfAbsent(key, k -> new ArrayList<>()).add(id);
            }
            List<List<Integer>> rankLists = new ArrayList<>();
            for (int rank = 0; rank < 4; rank++) {
                rankLists.add(new ArrayList<>());
            }
            List<Map.Entry<Long, List<Integer>>> entries = new ArrayList<>(byTile.entrySet());
            entries.sort(Map.Entry.comparingByKey());
            for (Map.Entry<Long, List<Integer>> entry : entries) {
                List<Integer> cells = entry.getValue();
                double cx = 0, cy = 0;
                for (int id : cells) {
                    cx += atlas.cell(id).x();
                    cy += atlas.cell(id).y();
                }
                cx /= cells.size();
                cy /= cells.size();
                final double fcx = cx, fcy = cy;
                int bestStatic = best(cells, id -> staticScore(byId.get(id), threatPresent));
                int central = best(cells, id -> -StrictMath.hypot(atlas.cell(id).x() - fcx, atlas.cell(id).y() - fcy));
                int bestCover = best(cells, id -> cover(byId.get(id), threatPresent));
                int bestAngle = best(cells, id -> angles(byId.get(id), threatPresent) + 0.01 * cover(byId.get(id), threatPresent));
                List<Integer> reps = new ArrayList<>(new LinkedHashSet<>(List.of(bestStatic, central, bestCover, bestAngle)));
                tiles.add(new Tile((int) (entry.getKey() & 0xffffffffL), (int) (entry.getKey() >>> 32), fcx, fcy, List.copyOf(reps)));
                rankLists.get(0).add(bestStatic);
                rankLists.get(1).add(central);
                rankLists.get(2).add(bestCover);
                rankLists.get(3).add(bestAngle);
            }
            // First ranks ordered by their tile's best static score, so a truncated list
            // keeps the strongest tiles; later ranks keep tile order for spatial spread.
            List<Integer> firstRank = new ArrayList<>(rankLists.get(0));
            firstRank.sort(Comparator.<Integer>comparingDouble(id -> -staticScore(byId.get(id), threatPresent))
                    .thenComparingInt(id -> id));
            LinkedHashSet<Integer> ordered = new LinkedHashSet<>(firstRank);
            for (int rank = 1; rank < 4; rank++) {
                ordered.addAll(rankLists.get(rank));
            }
            return ordered.stream().limit(MAX_REPRESENTATIVES).toList();
        }

        /** @return the representatives of the {@code count} tiles whose centroid is
         *          nearest {@code observer} (ties by tile order) */
        List<Integer> nearestTileRepresentatives(GridPosition observer, int count) {
            List<Tile> sorted = new ArrayList<>(tiles);
            sorted.sort(Comparator.comparingDouble(
                    (Tile t) -> StrictMath.hypot(t.centerX - observer.x(), t.centerY - observer.y())));
            List<Integer> result = new ArrayList<>();
            for (int i = 0; i < Math.min(count, sorted.size()); i++) {
                result.addAll(sorted.get(i).reps);
            }
            return result;
        }

        private int best(List<Integer> cells, java.util.function.ToDoubleFunction<Integer> value) {
            int bestId = cells.get(0);
            double bestValue = value.applyAsDouble(bestId);
            for (int id : cells) {
                double v = value.applyAsDouble(id);
                if (v > bestValue || (v == bestValue && id < bestId)) {
                    bestValue = v;
                    bestId = id;
                }
            }
            return bestId;
        }
    }
}
