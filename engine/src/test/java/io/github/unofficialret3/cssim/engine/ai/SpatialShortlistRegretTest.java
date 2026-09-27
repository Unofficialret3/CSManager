package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntryComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasJson;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives;
import io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputer;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-C shortlist quality: bounded discovery ({@code ≤32} candidates, {@code
 * ≤128} inspected entries) against the offline exhaustive reference (every legal
 * destination scored with the same scorer), on real Map1–Map7 packaged atlases.
 *
 * <p><b>Declared sample (fixed before results existed; do not tune to pass).</b> For each
 * map and each authored zone (lexical order): both sides; observers = the first CT_SPAWN
 * member, the first T_SPAWN member and the zone's middle member (sorted world IDs),
 * skipping observers outside the zone's component; teammate sets = none, or two anchors
 * at the zone members of sorted index {@code n/4} and {@code 3n/4} (aggression 0 and 0.8
 * respectively); profiles = HOLD/FALLBACK/TRADE/PEEK for CT and PUSH/FALLBACK/TRADE/PEEK
 * for T, threat = the enemy spawn zone. Post-plant: for A_SITE and B_SITE with the bomb at
 * the site's sorted members {@code n/3} and {@code 2n/3}, CT RETAKE (threat = bomb point,
 * critical anchors = CT SiteEntry hold/staging cells exactly as TacticalAi computes them)
 * and T BOMB_DEFENSE (threat = CT_SPAWN) with the same observers and teammate sets.
 *
 * <p><b>Acceptance (design spec, declared before implementation):</b> maximum regret
 * {@code 0.10} of the declared normalized score span {@code [0, 1]} and zero missed legal
 * objective-critical targets. Every query with nonzero regret ("miss") is retained in
 * {@code build/reports/spatial-regret/misses.txt}; the summary goes to {@code
 * summary.txt} beside it.
 */
class SpatialShortlistRegretTest {
    private static final Path DATA = Path.of(System.getProperty("cssim.dataDir", "../data"));
    private static final double MAX_REGRET = 0.10;

    private record Outcome(String query, double regret, int shortlistSize, int inspected, int domainSize,
            int criticalMissing) {
    }

    @Test
    void boundedShortlistsStayWithinTheDeclaredRegretOnMap1ToMap7() throws Exception {
        List<Outcome> outcomes = new ArrayList<>();
        StringBuilder perMap = new StringBuilder();
        for (int n = 1; n <= 7; n++) {
            String name = "Map" + n;
            GridMap map = GridMapLoader.load(Files.readString(DATA.resolve("maps/" + name + ".json")));
            SpatialAtlas atlas = SpatialAtlasJson.decode(
                    Files.readString(DATA.resolve("maps/analysis/spatial/" + name + ".spatial.json")), map);
            SpatialObjectives objectives = SpatialObjectives.compute(map, atlas);
            SpatialEvaluator evaluator = new SpatialEvaluator(map, atlas, objectives);
            int before = outcomes.size();
            sample(name, map, atlas, objectives, evaluator, outcomes);
            List<Outcome> mine = outcomes.subList(before, outcomes.size());
            perMap.append(String.format(Locale.ROOT, "%s queries=%d misses=%d maxRegret=%.4f meanRegret=%.5f%n", name,
                    mine.size(), mine.stream().filter(o -> o.regret > 0).count(),
                    mine.stream().mapToDouble(Outcome::regret).max().orElse(0),
                    mine.stream().mapToDouble(Outcome::regret).average().orElse(0)));
        }

        double max = outcomes.stream().mapToDouble(Outcome::regret).max().orElse(0);
        double mean = outcomes.stream().mapToDouble(Outcome::regret).average().orElse(0);
        List<Double> sorted = outcomes.stream().map(Outcome::regret).sorted().toList();
        double p95 = sorted.get((int) Math.floor(0.95 * (sorted.size() - 1)));
        double p99 = sorted.get((int) Math.floor(0.99 * (sorted.size() - 1)));
        long misses = outcomes.stream().filter(o -> o.regret > 0).count();
        long overBudget = outcomes.stream().filter(o -> o.regret > MAX_REGRET).count();
        long criticalMissing = outcomes.stream().mapToLong(Outcome::criticalMissing).sum();
        int maxShortlist = outcomes.stream().mapToInt(Outcome::shortlistSize).max().orElse(0);
        int maxInspected = outcomes.stream().mapToInt(Outcome::inspected).max().orElse(0);
        String summary = String.format(Locale.ROOT,
                "queries=%d misses(regret>0)=%d overBudget(regret>%.2f)=%d maxRegret=%.4f p99=%.4f p95=%.4f meanRegret=%.5f"
                        + " criticalTargetsMissed=%d maxShortlist=%d maxInspected=%d%n%s",
                outcomes.size(), misses, MAX_REGRET, overBudget, max, p99, p95, mean, criticalMissing, maxShortlist,
                maxInspected, perMap);
        Path out = Path.of("build/reports/spatial-regret");
        Files.createDirectories(out);
        Files.writeString(out.resolve("summary.txt"), summary);
        StringBuilder missText = new StringBuilder("regret\tshortlist\tinspected\tdomain\tquery\n");
        outcomes.stream().filter(o -> o.regret > 0)
                .sorted((a, b) -> Double.compare(b.regret, a.regret))
                .forEach(o -> missText.append(String.format(Locale.ROOT, "%.5f\t%d\t%d\t%d\t%s%n",
                        o.regret, o.shortlistSize, o.inspected, o.domainSize, o.query)));
        Files.writeString(out.resolve("misses.txt"), missText);
        System.out.println("SPATIAL-REGRET " + summary);

        assertTrue(outcomes.size() > 1000, "the declared sample is substantial: " + outcomes.size());
        assertTrue(maxShortlist <= 32 && maxInspected <= 128);
        assertEquals(0, criticalMissing, "zero missed legal objective-critical targets");
        assertTrue(max <= MAX_REGRET, () -> "max regret " + max + " exceeds the declared 0.10 budget; see misses.txt");
    }

    private static void sample(String name, GridMap map, SpatialAtlas atlas, SpatialObjectives objectives,
            SpatialEvaluator evaluator, List<Outcome> outcomes) {
        ZoneId tSpawn = new ZoneId("T_SPAWN");
        ZoneId ctSpawn = new ZoneId("CT_SPAWN");
        int tObserver = objectives.memberCellIdsSorted(tSpawn).get(0);
        int ctObserver = objectives.memberCellIdsSorted(ctSpawn).get(0);
        for (ZoneId zone : objectives.zones()) {
            List<Integer> members = objectives.memberCellIdsSorted(zone);
            if (members.isEmpty()) continue;
            for (Side side : Side.values()) {
                ZoneId threat = side == Side.T ? ctSpawn : tSpawn;
                List<SpatialProfile> profiles = side == Side.T
                        ? List.of(SpatialProfile.PUSH, SpatialProfile.FALLBACK, SpatialProfile.TRADE, SpatialProfile.PEEK)
                        : List.of(SpatialProfile.HOLD, SpatialProfile.FALLBACK, SpatialProfile.TRADE, SpatialProfile.PEEK);
                for (SpatialProfile profile : profiles) {
                    run(name, zone, profile, side, new SpatialEvaluator.ThreatRef(threat, -1, "spawn"), -1, List.of(),
                            members, tObserver, ctObserver, atlas, evaluator, outcomes);
                }
            }
        }
        List<Integer> ctSpawnCells = new ArrayList<>();
        map.walkableCellsInZone(ctSpawn).forEach(c -> ctSpawnCells.add(atlas.cellId(c)));
        var ctField = TravelTimeComputer.compute(map, ctSpawn);
        for (String siteName : List.of("A_SITE", "B_SITE")) {
            ZoneId site = new ZoneId(siteName);
            List<Integer> members = objectives.memberCellIdsSorted(site);
            LinkedHashSet<Integer> anchors = new LinkedHashSet<>();
            for (SiteEntry entry : SiteEntryComputer.compute(map, site, Side.CT, ctField)) {
                anchors.add(atlas.cellId(entry.holdPosition()));
                anchors.add(atlas.cellId(entry.stagingPoint()));
            }
            List<Integer> critical = anchors.stream().filter(id -> id >= 0).limit(TacticalAi.MAX_RETAKE_ANCHORS).toList();
            for (int bomb : List.of(members.get(members.size() / 3), members.get(2 * members.size() / 3))) {
                run(name, site, SpatialProfile.RETAKE, Side.CT, new SpatialEvaluator.ThreatRef(null, bomb, "bomb"), bomb,
                        critical, members, tObserver, ctObserver, atlas, evaluator, outcomes);
                run(name, site, SpatialProfile.BOMB_DEFENSE, Side.T, new SpatialEvaluator.ThreatRef(ctSpawn, -1, "spawn"),
                        bomb, List.of(), members, tObserver, ctObserver, atlas, evaluator, outcomes);
            }
        }
    }

    private static void run(String name, ZoneId zone, SpatialProfile profile, Side side, SpatialEvaluator.ThreatRef threat,
            int bomb, List<Integer> critical, List<Integer> members, int tObserver, int ctObserver, SpatialAtlas atlas,
            SpatialEvaluator evaluator, List<Outcome> outcomes) {
        int middle = members.get(members.size() / 2);
        List<List<Integer>> teammateSets = List.of(List.of(),
                List.of(members.get(members.size() / 4), members.get(3 * members.size() / 4)));
        for (int observer : new int[]{ctObserver, tObserver, middle}) {
            if (!atlas.reachable(observer, middle)) continue;
            for (int t = 0; t < teammateSets.size(); t++) {
                double aggression = t == 0 ? 0.0 : 0.8;
                var request = new SpatialEvaluator.Request(observer, zone, profile, threat, bomb, teammateSets.get(t), -1,
                        critical, aggression);
                var shortlist = evaluator.shortlist(request);
                var exhaustive = evaluator.exhaustive(request);
                if (exhaustive.isEmpty()) continue;
                double best = exhaustive.get(0).total();
                double found = shortlist.scored().isEmpty() ? 0 : shortlist.scored().get(0).total();
                int component = atlas.component(observer);
                int missingCritical = (int) critical.stream()
                        .filter(id -> atlas.isWalkableCellId(id) && atlas.component(id) == component)
                        .filter(id -> !shortlist.discovery().candidateIds().contains(id)).count();
                String query = name + " zone=" + zone.value() + " side=" + side + " profile=" + profile
                        + " observer=" + atlas.cell(observer) + " teammates=" + teammateSets.get(t).size()
                        + (bomb >= 0 ? " bomb=" + atlas.cell(bomb) : "") + " best=" + atlas.cell(exhaustive.get(0).cellId())
                        + String.format(Locale.ROOT, " bestTotal=%.4f shortlistTotal=%.4f", best, found);
                outcomes.add(new Outcome(query, Math.max(0, best - found), shortlist.scored().size(),
                        shortlist.discovery().inspectedEntries(), exhaustive.size(), missingCritical));
            }
        }
    }
}
