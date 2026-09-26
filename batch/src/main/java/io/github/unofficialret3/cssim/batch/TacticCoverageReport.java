package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.tactics.GameplanPlan;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * Per-map/site/side tactical coverage report (gate 2, Task 28): tabulates, from a
 * completed {@code batch match} run's {@code series-*} directories, every {@link
 * GameplanPlan} id either side ever selected on each map, whether each T plan ever
 * reached a plant, whether each CT plan (including {@code ct-retake}'s per-site
 * instances) ever reached a defuse or "prevented" a plant, {@code t-default}'s
 * follow-up call distribution, and retake-execute reach/defuse counts — gate 2's
 * own stated exit evidence ("plans that load but never plant or release utility are
 * not sufficient coverage").
 *
 * <p><strong>Plan-id attribution source (investigated per Task 28 step 1):</strong>
 * {@code batch match}'s own output ({@link MatchExport#write}) has no plan-id
 * column anywhere — {@code rounds.csv} is only {@code
 * map_index,round_index,winner_side,reason} — and {@code MatchCli} has no {@code
 * --events-out} equivalent (that flag exists only on the independent-round CLI in
 * {@link Main}, and is explicitly documented there as round-mode-only). The one
 * place a round's selected plan(s) are actually recorded is the event stream
 * itself, via {@link TacticEvent.Kind#SELECTED} (written once per side per round in
 * {@code Engine.submitRoundStart}, with {@code detail} equal to the selected plan's
 * id, optionally suffixed with {@code " override"} or {@code " suggested=...
 * reasons=..."}). Since {@code MatchExport.write} only persists that stream to disk
 * as {@code replay.json} (a decision-journal replay, not a raw event dump), this
 * report's only route to the data is replaying each series' {@code replay.json}
 * back through a fresh {@link MatchSession} to deterministically reconstruct the
 * full event stream, then reducing that stream exactly the way {@link
 * MatchStatistics#reduceRounds} already reduces it for round/player statistics —
 * this class does not invent a parallel reporting mechanism.
 */
public final class TacticCoverageReport {
    private TacticCoverageReport() { }

    /**
     * One completed round's tactical facts, reduced from the event slice between its
     * {@link RoundLifecycle.Kind#STARTED}/{@link RoundLifecycle.Kind#COMPLETED} pair.
     *
     * @param context      round identity (map/round index)
     * @param outcome      winner and reason
     * @param selectedPlan each side's selected plan id this round, absent for a side
     *                     with no tactics library selection recorded
     * @param bombPlanted  whether a {@link BombPlanted} event occurred this round
     * @param plantSite    the site the bomb was planted at, present iff {@code bombPlanted}
     * @param calls        every {@code CALL_ISSUED}/{@code CALL_DELIVERED} {@link
     *                     TacticEvent} this round, in emission order
     */
    public record RoundTacticFacts(RoundContext context, RoundOutcome outcome, Map<Side, String> selectedPlan,
            boolean bombPlanted, Optional<String> plantSite, List<TacticEvent> calls) {
        /** Copies mutable inputs.
         * @throws NullPointerException if any argument is null
         */
        public RoundTacticFacts {
            Objects.requireNonNull(context, "context");
            Objects.requireNonNull(outcome, "outcome");
            selectedPlan = Map.copyOf(Objects.requireNonNull(selectedPlan, "selectedPlan"));
            Objects.requireNonNull(plantSite, "plantSite");
            calls = List.copyOf(Objects.requireNonNull(calls, "calls"));
        }
    }

    /**
     * Reduces a complete event stream into one {@link RoundTacticFacts} per
     * completed round, in stream order. Mirrors {@link
     * MatchStatistics#reduceRounds}'s own {@code STARTED}/{@code COMPLETED}
     * delimiting exactly (a trailing {@code ABORTED} marker is a series/map-level
     * signal only, per that method's javadoc, and is likewise a no-op here).
     *
     * @param events a complete or partial event stream, in emission order
     * @return completed rounds' tactical facts, in stream order
     * @throws NullPointerException  if {@code events} is null
     * @throws IllegalStateException if a round between a {@code STARTED}/{@code
     *                                COMPLETED} pair never emitted a {@link RoundEnded}
     */
    public static List<RoundTacticFacts> reduceRounds(List<Event> events) {
        Objects.requireNonNull(events, "events");
        List<RoundTacticFacts> result = new ArrayList<>();
        RoundContext context = null;
        List<Event> slice = null;
        for (Event event : events) {
            if (event instanceof RoundLifecycle lifecycle) {
                switch (lifecycle.kind()) {
                    case STARTED -> { context = lifecycle.context(); slice = new ArrayList<>(); }
                    case COMPLETED -> { result.add(reduceOneRound(context, slice)); context = null; slice = null; }
                    case ABORTED -> { /* series/map-level signal only; see MatchStatistics.reduceRounds */ }
                }
            } else if (slice != null) {
                slice.add(event);
            }
        }
        return result;
    }

    private static RoundTacticFacts reduceOneRound(RoundContext context, List<Event> events) {
        Map<Side, String> selectedPlan = new LinkedHashMap<>();
        List<TacticEvent> calls = new ArrayList<>();
        boolean[] bombPlanted = {false};
        String[] plantSite = {null};
        RoundOutcome[] outcome = {null};
        for (Event event : events) {
            if (event instanceof TacticEvent tactic) {
                switch (tactic.kind()) {
                    case SELECTED -> selectedPlan.put(tactic.side(), tactic.detail().split(" ", 2)[0]);
                    case CALL_ISSUED, CALL_DELIVERED -> calls.add(tactic);
                    default -> { /* not needed for coverage */ }
                }
            } else if (event instanceof BombPlanted planted) {
                bombPlanted[0] = true;
                plantSite[0] = planted.site().value();
            } else if (event instanceof RoundEnded ended) {
                outcome[0] = ended.outcome();
            }
        }
        if (outcome[0] == null) throw new IllegalStateException("Completed round missing RoundEnded: " + context);
        return new RoundTacticFacts(context, outcome[0], selectedPlan, bombPlanted[0], Optional.ofNullable(plantSite[0]), calls);
    }

    /**
     * One T plan's observed coverage on one map.
     * @param planId        plan identity
     * @param timesSelected rounds where T selected this plan
     * @param plantsReached rounds where T selected this plan and a plant occurred
     */
    public record TPlanCoverage(String planId, int timesSelected, int plantsReached) { }

    /**
     * One CT plan's (including {@code ct-retake}) observed coverage on one map.
     * "Successfully prevented a plant" is operationally defined here as: CT won the
     * round, the reason was {@link RoundEndReason#ELIMINATION} or {@link
     * RoundEndReason#TIME_EXPIRED} (i.e. not a defuse — that is tracked separately —
     * and not an explosion, which cannot be a CT win), and no {@link BombPlanted}
     * event occurred that round. This is the only "CT actively stopped the plant"
     * signal available in the recorded data; it does not distinguish a genuine
     * tactical stop from, say, a lopsided elimination with no attempt made.
     *
     * @param planId          plan identity
     * @param timesSelected   rounds where CT selected this plan
     * @param defusesReached  rounds where CT selected this plan and the round ended
     *                        in {@link RoundEndReason#BOMB_DEFUSED}
     * @param plantsPrevented rounds where CT selected this plan and the operational
     *                        "prevented a plant" definition above held
     */
    public record CtPlanCoverage(String planId, int timesSelected, int defusesReached, int plantsPrevented) { }

    /**
     * Retake-specific coverage for one map (across whichever {@code ct-retake-<site>}
     * plans are eligible there). "Reached retake-execute" is operationally defined
     * as: a {@code CALL_DELIVERED} {@link TacticEvent} for {@code Side.CT} with
     * {@code detail equals "retake-execute"} occurred that round — {@code
     * "retake-execute"} is the literal, unprefixed phase id {@code
     * ct-retake.json}'s own {@code light-hold} phase transitions target (confirmed:
     * no other template defines a phase with that id, and {@code ct-retake} is
     * instantiated with an empty phase-id prefix since it isn't merged into {@code
     * t-default} the way {@code t-push}/{@code t-split} are), so this signal is
     * unambiguous regardless of which site's retake instance is active.
     *
     * @param executeReached    rounds where the CT side's retake-execute call was delivered
     * @param successfulDefuses among those, rounds that ended in {@link RoundEndReason#BOMB_DEFUSED}
     */
    public record RetakeCoverage(int executeReached, int successfulDefuses) { }

    /**
     * One map's full coverage tabulation.
     * @param mapId                 the map identity
     * @param mapIndex              zero-based pool index (matches {@code
     *                               RoundContext.mapIndex()} and the active pool's
     *                               Map1..Map7 JSON order)
     * @param tPlans                every T plan ever selected on this map, plant-reach included
     * @param ctPlans               every CT plan ever selected on this map, defuse/prevention-reach included
     * @param tDefaultFollowUpCalls delivered follow-up call target-phase-id counts, for rounds where T selected {@code t-default}
     * @param retake                retake-execute/defuse tally for this map
     * @param eligiblePlanIds       every plan id {@link MatchInputs} actually instantiated for this map (i.e. every
     *                               {@code MapAnalysis.eligibility()}-eligible template/site combination)
     * @param neverSelected         {@code eligiblePlanIds} entries that never appeared as a {@code SELECTED} plan
     *                               across the whole batch — a coverage gap
     */
    public record MapCoverage(String mapId, int mapIndex, List<TPlanCoverage> tPlans, List<CtPlanCoverage> ctPlans,
            Map<String, Integer> tDefaultFollowUpCalls, RetakeCoverage retake, Set<String> eligiblePlanIds,
            Set<String> neverSelected) { }

    private static boolean isFollowUpDetail(String detail) {
        return detail.startsWith("t-push-") || detail.startsWith("t-split-");
    }

    /**
     * Aggregates one map's rounds (already filtered to a single {@code mapIndex})
     * into a {@link MapCoverage}.
     *
     * @param mapId          the map identity
     * @param mapIndex       the pool index these rounds belong to
     * @param rounds         every completed round observed for this map across the whole batch
     * @param eligiblePlanIds every plan id {@link MatchInputs} instantiated for this map
     * @return this map's coverage tabulation
     * @throws NullPointerException if any argument is null
     */
    public static MapCoverage aggregate(String mapId, int mapIndex, List<RoundTacticFacts> rounds, Set<String> eligiblePlanIds) {
        Objects.requireNonNull(mapId); Objects.requireNonNull(rounds); Objects.requireNonNull(eligiblePlanIds);
        Map<String, int[]> tStats = new LinkedHashMap<>(); // [selected, plantsReached]
        Map<String, int[]> ctStats = new LinkedHashMap<>(); // [selected, defuses, prevented]
        Map<String, Integer> followUps = new LinkedHashMap<>();
        int retakeExecuteReached = 0, retakeSuccessfulDefuses = 0;
        Set<String> everSelected = new LinkedHashSet<>();

        for (RoundTacticFacts round : rounds) {
            String tPlan = round.selectedPlan().get(Side.T);
            String ctPlan = round.selectedPlan().get(Side.CT);
            boolean defused = round.outcome().reason() == RoundEndReason.BOMB_DEFUSED;
            boolean ctWin = round.outcome().winner() == Side.CT;
            boolean prevented = ctWin && !round.bombPlanted()
                    && (round.outcome().reason() == RoundEndReason.ELIMINATION || round.outcome().reason() == RoundEndReason.TIME_EXPIRED);

            if (tPlan != null) {
                everSelected.add(tPlan);
                int[] stat = tStats.computeIfAbsent(tPlan, ignored -> new int[2]);
                stat[0]++;
                if (round.bombPlanted()) stat[1]++;
                if (tPlan.equals("t-default")) {
                    for (TacticEvent call : round.calls()) {
                        if (call.kind() == TacticEvent.Kind.CALL_DELIVERED && call.side() == Side.T && isFollowUpDetail(call.detail())) {
                            followUps.merge(call.detail(), 1, Integer::sum);
                        }
                    }
                }
            }
            if (ctPlan != null) {
                everSelected.add(ctPlan);
                int[] stat = ctStats.computeIfAbsent(ctPlan, ignored -> new int[3]);
                stat[0]++;
                if (defused) stat[1]++;
                if (prevented) stat[2]++;
            }
            boolean retakeExecuted = round.calls().stream().anyMatch(call ->
                    call.kind() == TacticEvent.Kind.CALL_DELIVERED && call.side() == Side.CT && call.detail().equals("retake-execute"));
            if (retakeExecuted) {
                retakeExecuteReached++;
                if (defused) retakeSuccessfulDefuses++;
            }
        }

        List<TPlanCoverage> tPlans = new ArrayList<>();
        for (var entry : tStats.entrySet()) tPlans.add(new TPlanCoverage(entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
        tPlans.sort(Comparator.comparing(TPlanCoverage::planId));

        List<CtPlanCoverage> ctPlans = new ArrayList<>();
        for (var entry : ctStats.entrySet()) ctPlans.add(new CtPlanCoverage(entry.getKey(), entry.getValue()[0], entry.getValue()[1], entry.getValue()[2]));
        ctPlans.sort(Comparator.comparing(CtPlanCoverage::planId));

        Set<String> neverSelected = new LinkedHashSet<>(eligiblePlanIds);
        neverSelected.removeAll(everSelected);

        return new MapCoverage(mapId, mapIndex, tPlans, ctPlans, followUps,
                new RetakeCoverage(retakeExecuteReached, retakeSuccessfulDefuses), Set.copyOf(eligiblePlanIds), neverSelected);
    }

    /**
     * Drains a series' recorded {@code replay.json} to completion through a fresh
     * {@link MatchSession}, deterministically reconstructing its full event stream —
     * the same content the original run produced, since replay is {@code Seed +
     * MatchSetup + input sequence}, never stored frames (CLAUDE.md's determinism
     * rule).
     *
     * @param inputs     the same frozen content the original batch run used (same
     *                   {@code --config}/{@code --best-of})
     * @param replayJson the series directory's {@code replay.json} content
     * @return the reconstructed complete event stream
     * @throws IllegalArgumentException if the replay is invalid, stale, or a mere
     *                                    prefix (not a completed series)
     */
    public static List<Event> replayEvents(MatchInputs inputs, String replayJson) {
        MatchSession session = MatchSession.replay(inputs, replayJson);
        while (!session.engine().isFinished() && !session.atReplayPrefixEnd()) session.advance(2000, true);
        if (session.atReplayPrefixEnd()) throw new IllegalArgumentException("Replay is a valid prefix, not a completed series");
        return session.engine().state().eventStream().events();
    }

    /**
     * CLI entry point: replays every {@code series-*} directory's {@code
     * replay.json} under a {@code batch match --out} directory, aggregates
     * per-map coverage across the whole batch, and prints a full report.
     *
     * @param args {@code [seriesRootDir]}, or {@code [seriesRootDir, config,
     *             bestOf]} to match a {@code batch match} run that didn't use the
     *             bundled active pool / best-of 3 (defaults: {@code ""} = active
     *             pool, best-of 3)
     * @throws IOException if a series directory or its {@code replay.json} can't be read
     */
    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            System.err.println("Usage: TacticCoverageReport <seriesRootDir> [config] [bestOf]");
            System.exit(2);
            return;
        }
        Path root = Path.of(args[0]);
        String config = args.length > 1 ? args[1] : "";
        int bestOf = args.length > 2 ? Integer.parseInt(args[2]) : 3;
        MatchInputs inputs = MatchInputs.load(config, bestOf);
        run(root, inputs, System.out);
    }

    /**
     * Replays every {@code series-*} directory under {@code root}, aggregates
     * coverage per map across the whole batch, and prints the full report to
     * {@code out}. Equivalent to {@link #run(List, MatchInputs, PrintStream)} with a
     * single-element root list.
     *
     * @param root   a {@code batch match --out} directory containing {@code series-*} subdirectories
     * @param inputs the same frozen content the batch run used
     * @param out    report destination
     * @throws IOException if a series directory or its {@code replay.json} can't be read
     */
    public static void run(Path root, MatchInputs inputs, PrintStream out) throws IOException {
        run(List.of(root), inputs, out);
    }

    /**
     * Replays every {@code series-*} directory under each of {@code roots} (e.g.
     * several separate {@code batch match --out} directories, such as one covering
     * some maps by empty-preference veto tie-break and additional {@code
     * --force-map} runs supplementing the maps that tie-break never reached),
     * aggregates coverage per map across the combined batch, and prints the full
     * report to {@code out}. Series directory names are not assumed unique across
     * different roots; each root is listed and processed independently, so a
     * same-named {@code series-0001} in two roots is not a collision.
     *
     * @param roots  one or more {@code batch match --out} directories, each containing
     *               {@code series-*} subdirectories, combined before aggregation
     * @param inputs the same frozen content every combined batch run used (same
     *               {@code --config}/{@code --best-of}; {@code --force-map} only
     *               changes veto preferences, not loaded content)
     * @param out    report destination
     * @throws IOException if a series directory or its {@code replay.json} can't be read
     */
    public static void run(List<Path> roots, MatchInputs inputs, PrintStream out) throws IOException {
        Objects.requireNonNull(roots, "roots");
        List<Path> seriesDirs = new ArrayList<>();
        for (Path root : roots) {
            try (Stream<Path> children = Files.list(root)) {
                seriesDirs.addAll(children.filter(Files::isDirectory).filter(p -> p.getFileName().toString().startsWith("series-"))
                        .sorted().toList());
            }
        }
        int mapCount = inputs.setup().mapPool().size();
        List<List<RoundTacticFacts>> perMap = new ArrayList<>();
        for (int i = 0; i < mapCount; i++) perMap.add(new ArrayList<>());

        int seriesProcessed = 0, roundsProcessed = 0;
        for (Path dir : seriesDirs) {
            Path replayFile = dir.resolve("replay.json");
            if (!Files.exists(replayFile)) {
                out.println("WARNING: " + dir + " has no replay.json, skipping");
                continue;
            }
            String json = Files.readString(replayFile);
            List<Event> events;
            try {
                events = replayEvents(inputs, json);
            } catch (RuntimeException error) {
                out.println("WARNING: failed to replay " + dir + ": " + error.getMessage());
                continue;
            }
            for (RoundTacticFacts round : reduceRounds(events)) {
                perMap.get(round.context().mapIndex()).add(round);
                roundsProcessed++;
            }
            seriesProcessed++;
        }
        out.println("Series processed: " + seriesProcessed + " (" + seriesDirs.size() + " directories found)");
        out.println("Rounds processed: " + roundsProcessed);
        out.println();

        for (int mapIndex = 0; mapIndex < mapCount; mapIndex++) {
            var setup = inputs.setup().mapPool().get(mapIndex);
            String mapId = setup.map().mapId().value();
            Set<String> eligible = new LinkedHashSet<>();
            for (GameplanPlan plan : setup.tactics().plans()) eligible.add(plan.id());
            MapCoverage coverage = aggregate(mapId, mapIndex, perMap.get(mapIndex), eligible);
            print(coverage, out);
        }
    }

    private static void print(MapCoverage coverage, PrintStream out) {
        out.println("=== Map " + coverage.mapIndex() + " (" + coverage.mapId() + ") ===");
        out.println("Eligible plan ids (" + coverage.eligiblePlanIds().size() + "): " + coverage.eligiblePlanIds());
        out.println("T plans selected:");
        for (TPlanCoverage plan : coverage.tPlans())
            out.println("  " + plan.planId() + ": selected=" + plan.timesSelected() + " plantsReached=" + plan.plantsReached());
        out.println("CT plans selected:");
        for (CtPlanCoverage plan : coverage.ctPlans())
            out.println("  " + plan.planId() + ": selected=" + plan.timesSelected()
                    + " defusesReached=" + plan.defusesReached() + " plantsPrevented=" + plan.plantsPrevented());
        out.println("t-default follow-up calls delivered: " + coverage.tDefaultFollowUpCalls());
        out.println("Retake: executeReached=" + coverage.retake().executeReached() + " successfulDefuses=" + coverage.retake().successfulDefuses());
        if (coverage.neverSelected().isEmpty()) out.println("Coverage gap: none — every eligible plan id was selected at least once");
        else out.println("Coverage gap: NEVER SELECTED = " + coverage.neverSelected());
        out.println();
    }
}
