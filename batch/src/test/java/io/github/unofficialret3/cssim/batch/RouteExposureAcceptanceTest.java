package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundEnded;
import io.github.unofficialret3.cssim.engine.core.SpatialSnapshot;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Roadmap §2.1-D active-map route evidence on the same seven frozen BO1 fixtures Task 1's
 * {@code docs/j/spatial-2-1/baseline-failure-traces.md} traces 3 (unscored exposed route)
 * and 4 (long exposed retreat) were drawn from (seeds 210100–210106,
 * {@code SpatialAcceptance.fixture}).
 *
 * <p>Method, declared before results: every route-policy plan any player makes is read
 * from {@link SpatialSnapshot#routePlan()} the tick it is made (cached, never re-planned
 * by reading). Each routed plan carries the <em>direct</em> corridor's cost — exactly the
 * plain shortest A* route the pre-§2.1-D code would have taken for that same move — next
 * to the selected corridor's cost, so exposure is compared per decision against its own
 * counterfactual rather than across diverging whole matches. Hard assertions are the
 * policy's contract, not tuned outcomes: at most two queries per plan and no budget
 * refusals; selected risk never above direct risk; the detour cap holds; a risk-aware
 * corridor never misses a deadline the direct corridor met; and the risk-aware corridor
 * is really used on active maps. Long routes (direct ≥ 40 cells, trace 3's shape) and
 * Fallback routes (trace 4's shape) are reported separately. Results go to {@code
 * build/reports/route-exposure/results.txt}; the reference run is committed at {@code
 * docs/j/spatial-2-1/task-4-route-exposure/results.txt}.
 */
class RouteExposureAcceptanceTest {

    private static final class Tally {
        int plans, routed, riskAware, deadlinePlans, deadlineDirect, infeasible, queries;
        double directRisk, selectedRisk, directCells, selectedCells;
        final Map<String, Integer> reasons = new TreeMap<>();

        void add(SpatialSnapshot.RoutePlan plan) {
            plans++;
            queries += plan.queries();
            reasons.merge(plan.reason(), 1, Integer::sum);
            if (!plan.status().equals("routed")) return;
            routed++;
            SpatialSnapshot.RouteCost direct = plan.direct().orElseThrow();
            SpatialSnapshot.RouteCost selected = plan.kind().equals("risk-aware") ? plan.riskAware().orElseThrow() : direct;
            if (plan.kind().equals("risk-aware")) riskAware++;
            directRisk += direct.risk();
            selectedRisk += selected.risk();
            directCells += direct.cells();
            selectedCells += selected.cells();
            if (plan.deadlineTicks().isPresent()) {
                deadlinePlans++;
                if (plan.reason().startsWith("direct:deadline")) deadlineDirect++;
                if (plan.reason().endsWith("deadline-infeasible")) infeasible++;
            }
        }

        String row(String name) {
            return String.format(Locale.ROOT, "%-16s %6d %6d %6d %6.1f%% %9.1f %9.1f %6.1f%% %9.1f %9.1f %6.1f%% %5d %5d %5d %6.2f%n",
                    name, plans, routed, riskAware, routed == 0 ? 0 : 100.0 * riskAware / routed, directRisk, selectedRisk,
                    directRisk == 0 ? 0 : 100.0 * (directRisk - selectedRisk) / directRisk, directCells, selectedCells,
                    directCells == 0 ? 0 : 100.0 * (selectedCells - directCells) / directCells, deadlinePlans, deadlineDirect,
                    infeasible, plans == 0 ? 0 : (double) queries / plans);
        }
    }

    @Test
    void activeMapRoutesHonourThePolicyContractAndReduceExposureAgainstTheirDirectCounterfactual() throws Exception {
        var inputs = MatchInputs.load("", 1);
        Tally all = new Tally(), longRoutes = new Tally(), fallback = new Tally();
        Map<String, Tally> perFixture = new LinkedHashMap<>();
        Map<String, int[]> outcomes = new LinkedHashMap<>();
        for (int index = 0; index < 7; index++) {
            String name = "Map" + (index + 1) + "-BO1";
            var session = SpatialAcceptance.fixture(inputs, index, 210100L + index);
            Tally fixture = new Tally();
            int[] ends = new int[4];
            Map<PlayerId, SpatialSnapshot.RoutePlan> last = new LinkedHashMap<>();
            int seenEvents = 0;
            while (!session.engine().isFinished()) {
                session.advance(1, true);
                var events = session.engine().state().eventStream().events();
                for (int i = seenEvents; i < events.size(); i++) {
                    Event event = events.get(i);
                    if (event instanceof RoundEnded ended) ends[ended.outcome().reason().ordinal()]++;
                }
                seenEvents = events.size();
                if (!session.hasRound() || session.engine().round().isOver()) {
                    last.clear();
                    continue;
                }
                for (SpatialSnapshot snapshot : session.engine().spatialSnapshots()) {
                    var plan = snapshot.routePlan();
                    if (plan.isEmpty() || plan.get().equals(last.get(snapshot.player()))) continue;
                    last.put(snapshot.player(), plan.get());
                    check(name, plan.get());
                    fixture.add(plan.get());
                    all.add(plan.get());
                    if (plan.get().direct().map(c -> c.cells() >= 40).orElse(false)) longRoutes.add(plan.get());
                    if (plan.get().purpose().startsWith("FALLBACK|")) fallback.add(plan.get());
                }
            }
            perFixture.put(name, fixture);
            outcomes.put(name, ends);
        }

        StringBuilder text = new StringBuilder();
        text.append("# Route-policy active-map evidence (roadmap §2.1-D; Task 1 traces 3 and 4)\n");
        text.append("# Reproduce: ./gradlew :batch:test --tests '*RouteExposureAcceptanceTest'\n");
        text.append("# risk = summed exposure + own-team-smoke extra cost (declared units); 'direct' = the plain\n");
        text.append("# shortest route the pre-§2.1-D code would have taken for the same move; reduction/detour\n");
        text.append("# are selected vs direct.\n");
        text.append(String.format(Locale.ROOT, "%-16s %6s %6s %6s %7s %9s %9s %7s %9s %9s %7s %5s %5s %5s %6s%n",
                "fixture", "plans", "routed", "riskAw", "share", "dirRisk", "selRisk", "reduce", "dirCells", "selCells",
                "detour", "ddln", "dDir", "inf", "q/plan"));
        perFixture.forEach((name, tally) -> text.append(tally.row(name)));
        text.append(all.row("TOTAL"));
        text.append(longRoutes.row("long(direct>=40)"));
        text.append(fallback.row("Fallback"));
        text.append("\n# round outcomes, RoundEndReason order: " + java.util.Arrays.toString(
                io.github.unofficialret3.cssim.engine.core.RoundEndReason.values()) + "\n");
        outcomes.forEach((name, ends) -> text.append(String.format(Locale.ROOT, "%-16s %s%n", name,
                java.util.Arrays.toString(ends))));
        text.append("\n# selection reasons (all fixtures)\n");
        all.reasons.forEach((reason, count) -> text.append(String.format(Locale.ROOT, "%-44s %6d%n", reason, count)));
        System.out.println(text);
        Path out = Path.of("build/reports/route-exposure");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.txt"), text.toString());

        assertTrue(all.routed > 100, "a real sample of routed plans: " + all.routed);
        assertTrue(all.riskAware > 0, "the risk-aware corridor is really used on active maps");
        assertTrue(all.selectedRisk < all.directRisk, "exposure is reduced against the direct counterfactual");
        assertTrue(longRoutes.routed > 0, "the sample includes long (trace-3-shaped) routes");
        assertTrue(fallback.routed > 0, "the sample includes Fallback (trace-4-shaped) routes");
    }

    /** The per-plan policy contract, independent of tuning. */
    private static void check(String fixture, SpatialSnapshot.RoutePlan plan) {
        String where = fixture + " " + plan;
        assertTrue(plan.queries() <= 2, where);
        assertNotEquals("budget-refused", plan.status(), where);
        if (!plan.status().equals("routed")) return;
        SpatialSnapshot.RouteCost direct = plan.direct().orElseThrow(() -> new AssertionError(where));
        if (plan.kind().equals("risk-aware")) {
            SpatialSnapshot.RouteCost risk = plan.riskAware().orElseThrow(() -> new AssertionError(where));
            assertTrue(risk.risk() <= direct.risk() - 1.0 + 1e-9, "meaningful reduction: " + where);
            assertTrue(risk.cells() <= 1.5 * direct.cells() + 4.0 + 1e-9, "detour cap: " + where);
            plan.deadlineTicks().ifPresent(deadline -> assertTrue(risk.travelTicks() <= deadline,
                    "a risk-aware corridor never misses the deadline: " + where));
        }
    }
}
