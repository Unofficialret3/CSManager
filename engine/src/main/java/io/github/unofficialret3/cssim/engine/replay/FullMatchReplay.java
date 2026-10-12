package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.ai.AiWeights;
import io.github.unofficialret3.cssim.engine.ai.RoleCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.economy.EconomyRules;
import io.github.unofficialret3.cssim.engine.economy.Purchase;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Full-series replay (J-08, roadmap J5 &#167;10.2): {@code Seed + FullMatchSetup + the
 * complete accepted-input journal}, never stored frames — a genuinely different, newer
 * schema from {@link ReplayWriter}/{@link ReplayLoader}'s single-round schemas 3/4,
 * which this codec does not reinterpret. Pre-J-09 series schema 1 requires its pinned
 * engine; the pressure policy is explicit in schema 2, retained for neutral knowledge.
 * Schema 3 pairs with manifest schema 3 to record complete per-map knowledge snapshots.
 * Every referenced content set (map pool, weapon catalog, role catalog, AI weights,
 * economy rules, veto rules) is fingerprinted; frozen map knowledge is embedded alongside the seed and the
 * four existing accepted-input journals ({@link Engine#vetoJournal()}, {@link
 * Engine#sideChoiceJournal()}, {@link Engine#purchaseJournal()}, {@link
 * Engine#matchJournal()}) are — each already records <em>resolved</em> content, so
 * replay never depends on recomputing a recommendation from a later planner
 * implementation, matching J-05's and J-07's own accept-vs-override journal contracts.
 *
 * <p>Scoped to {@link Engine#series}: the roadmap's own definition of done references
 * "a full BO3 ... replaying the accepted input sequence", the most complete J flow.
 * {@link Engine#regulationRounds}/{@link Engine#economyRounds}/{@link
 * Engine#fixedLoadoutRounds} single-map diagnostic modes remain a documented retained
 * limit — the same journal-driven technique would work, just isn't wired up here.
 */
public final class FullMatchReplay {
    private static final int SCHEMA_VERSION = 2;

    private FullMatchReplay() { }

    /** Everything a complete or prefix replay needs, decoded and content-verified.
     * @param setup the reconstructed persistent teams, map pool and format
     * @param seed the series seed
     * @param vetoJournal committed veto ban/pick steps, in script order
     * @param sideChoiceJournal committed starting-side choices, in commit order
     * @param purchaseJournal committed purchase batches, in commit order (team A then B per barrier)
     * @param matchJournal committed tactic decisions, in commit order (team A then B per barrier)
     * @param finalEventHash the canonical event-stream hash replay must reproduce, or
     *                       blank for a saved-while-waiting prefix with no known final hash
     */
    public record LoadedFullMatchReplay(FullMatchSetup setup, long seed, List<AcceptedVeto> vetoJournal,
            List<AcceptedSideChoice> sideChoiceJournal, List<AcceptedPurchases> purchaseJournal,
            List<MatchAcceptedInput> matchJournal, String finalEventHash) {
        /** Copies journals.
         * @throws NullPointerException if setup, finalEventHash or a journal (or an element) is null
         */
        public LoadedFullMatchReplay {
            Objects.requireNonNull(setup); Objects.requireNonNull(finalEventHash);
            vetoJournal = List.copyOf(vetoJournal); sideChoiceJournal = List.copyOf(sideChoiceJournal);
            purchaseJournal = List.copyOf(purchaseJournal); matchJournal = List.copyOf(matchJournal);
        }
    }

    /** Encodes a series-lifecycle engine's complete or in-progress replay as JSON.
     * @param engine a series-lifecycle engine, at any point after veto has started
     * @param setup the exact setup {@code engine} was constructed from
     * @param seed the exact seed {@code engine} was constructed from
     * @param rules the economy rules {@code engine} was constructed from
     * @param veto the veto rules {@code engine} was constructed from
     * @param weapons the weapon catalog every map's tactics resolve against
     * @param roles the role catalog every map's tactics resolve against
     * @param aiWeights the AI weights every map's tactics resolve against
     * @return the encoded replay
     * @throws NullPointerException if any argument is null
     * @throws IllegalStateException if {@code engine} is not series-lifecycle
     */
    public static String write(Engine engine, FullMatchSetup setup, long seed, EconomyRules rules, VetoRules veto,
            WeaponCatalog weapons, RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(engine); Objects.requireNonNull(setup); Objects.requireNonNull(rules);
        Objects.requireNonNull(veto); Objects.requireNonNull(weapons); Objects.requireNonNull(roles); Objects.requireNonNull(aiWeights);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", setup.mapPool().stream().allMatch(round -> round.mapKnowledge().isNeutral()) ? SCHEMA_VERSION : 3);
        root.put("pressurePolicy", io.github.unofficialret3.cssim.engine.ai.TacticalAi.PRESSURE_POLICY);
        root.put("seed", Long.toString(seed));
        root.put("economyRulesRevision", rules.revision());
        root.put("economyRulesHash", rules.contentHash());
        root.put("vetoRulesRevision", veto.revision());
        root.put("vetoRulesHash", veto.contentHash());
        root.put("weaponRevision", weapons.revision());
        root.put("roleCatalogRevision", roles.revision());
        root.put("aiWeightsRevision", aiWeights.revision());
        root.put("setup", JsonParser.parse(FullMatchManifest.write(setup)));
        root.put("vetoJournal", vetoJournal(engine.vetoJournal()));
        root.put("sideChoiceJournal", sideChoiceJournal(engine.sideChoiceJournal()));
        root.put("purchaseJournal", purchaseJournal(engine.purchaseJournal()));
        root.put("matchJournal", matchJournal(engine.matchJournal()));
        // An aborted match is still a well-defined, deterministic, hashable outcome —
        // "no winner" is a legitimate result to reproduce, not invalid data; blank is
        // reserved for a genuine saved-while-waiting prefix that hasn't reached either.
        root.put("finalEventHash", engine.isFinished() ? engine.state().eventStream().contentHash() : "");
        return JsonWriter.write(root);
    }

    /** Decodes and content-verifies a replay against caller-supplied, already-loaded content.
     * @param json the replay JSON text
     * @param availableContent map-ID lookup for the map pool's actual round templates
     * @param rules the economy rules to verify the recorded revision/hash against
     * @param veto the veto rules to verify the recorded revision/hash against
     * @param weapons the weapon catalog to verify the recorded revision against
     * @param roles the role catalog to verify the recorded revision against
     * @param aiWeights the AI weights to verify the recorded revision against
     * @return the reconstructed, content-verified replay
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException for malformed JSON, an unsupported schema version,
     *         missing/changed map content, or a revision/hash mismatch against supplied content
     */
    public static LoadedFullMatchReplay read(String json, Map<MapId, RoundSetup> availableContent, EconomyRules rules,
            VetoRules veto, WeaponCatalog weapons, RoleCatalog roles, AiWeights aiWeights) {
        Objects.requireNonNull(json); Objects.requireNonNull(availableContent); Objects.requireNonNull(rules);
        Objects.requireNonNull(veto); Objects.requireNonNull(weapons); Objects.requireNonNull(roles); Objects.requireNonNull(aiWeights);
        Object parsed = JsonParser.parse(json);
        if (!(parsed instanceof Map<?, ?> header) || !header.containsKey("schemaVersion")
                || (integer(header.get("schemaVersion")) != SCHEMA_VERSION && integer(header.get("schemaVersion")) != 3))
            throw bad("Unsupported replay schemaVersion; pre-J09 files require their pinned engine");
        var root = fields(parsed, "schemaVersion", "pressurePolicy", "seed", "economyRulesRevision", "economyRulesHash",
                "vetoRulesRevision", "vetoRulesHash", "weaponRevision", "roleCatalogRevision", "aiWeightsRevision",
                "setup", "vetoJournal", "sideChoiceJournal", "purchaseJournal", "matchJournal", "finalEventHash");
        requireMatch("pressurePolicy", string(root.get("pressurePolicy")), io.github.unofficialret3.cssim.engine.ai.TacticalAi.PRESSURE_POLICY);
        requireMatch("economyRulesRevision", string(root.get("economyRulesRevision")), rules.revision());
        requireMatch("economyRulesHash", string(root.get("economyRulesHash")), rules.contentHash());
        requireMatch("vetoRulesRevision", string(root.get("vetoRulesRevision")), veto.revision());
        requireMatch("vetoRulesHash", string(root.get("vetoRulesHash")), veto.contentHash());
        requireMatch("weaponRevision", string(root.get("weaponRevision")), weapons.revision());
        requireMatch("roleCatalogRevision", string(root.get("roleCatalogRevision")), roles.revision());
        requireMatch("aiWeightsRevision", string(root.get("aiWeightsRevision")), aiWeights.revision());
        long seed = Long.parseLong(string(root.get("seed")));
        if (integer(object(root.get("setup")).get("schemaVersion")) != integer(root.get("schemaVersion")))
            throw bad("Series and manifest schema versions must match");
        var setup = FullMatchManifest.read(JsonWriter.write(root.get("setup")), availableContent);
        var teamA = setup.teamA().id(); var teamB = setup.teamB().id();
        var vetoJournal = readVetoJournal(list(root.get("vetoJournal")), teamA, teamB);
        var sideChoiceJournal = readSideChoiceJournal(list(root.get("sideChoiceJournal")), teamA, teamB);
        var purchaseJournal = readPurchaseJournal(list(root.get("purchaseJournal")), setup, teamA, teamB);
        var matchJournal = readMatchJournal(list(root.get("matchJournal")), setup, teamA, teamB);
        return new LoadedFullMatchReplay(setup, seed, vetoJournal, sideChoiceJournal, purchaseJournal, matchJournal,
                string(root.get("finalEventHash")));
    }

    /** Drives a fresh {@link Engine#series} through exactly the recorded journals, in
     * the same decision-point order the engine itself demands — never a bespoke replay
     * loop that trusts file content over the engine's own validation, so a tampered
     * purchase, decision or veto choice is rejected by the real {@code submit*} methods
     * it would have been rejected by live. Stops once every journal is exhausted: a
     * complete replay reaches {@link Engine#isFinished()}; a saved-while-waiting prefix
     * stops at the next barrier the journal doesn't cover, correctly left pending for a
     * live caller to resume — this method itself does not distinguish the two, since
     * both are "drive until the journal runs out."
     * @param replay a loaded, content-verified replay
     * @param rules the same economy rules {@link #read} verified against
     * @param veto the same veto rules {@link #read} verified against
     * @return the driven engine, at completion or at the first barrier beyond the journal
     * @throws NullPointerException if any argument is null
     * @throws IllegalArgumentException if the resulting event-stream hash does not match
     *         a nonblank recorded {@link LoadedFullMatchReplay#finalEventHash()}, or if
     *         any journal entry is rejected by the engine's own validation
     */
    public static Engine replay(LoadedFullMatchReplay replay, EconomyRules rules, VetoRules veto) {
        Objects.requireNonNull(replay); Objects.requireNonNull(rules); Objects.requireNonNull(veto);
        Engine engine = Engine.series(replay.setup(), rules, veto, Map.of(), replay.seed());
        int vi = 0, si = 0, pi = 0, mi = 0;
        DecisionPoint point = engine.advanceToNextDecisionPoint();
        while (true) {
            switch (point) {
                case MatchStart ignored -> engine.submit(new Acknowledge());
                case MapVetoStart ignored -> {
                    if (vi >= replay.vetoJournal().size()) return prefix(engine, replay, vi, si, pi, mi);
                    engine.submitRecordedVeto(replay.vetoJournal().get(vi++));
                }
                case SideChoiceStart sidePoint -> {
                    if (si >= replay.sideChoiceJournal().size()) return prefix(engine, replay, vi, si, pi, mi);
                    var entry = replay.sideChoiceJournal().get(si++);
                    if (!entry.map().equals(sidePoint.map())) throw bad("Recorded side choice targets another map");
                    engine.submitSideChoice(entry.team(), entry.side());
                }
                case BuyStart ignored -> {
                    if (pi + 1 >= replay.purchaseJournal().size()) return prefix(engine, replay, vi, si, pi, mi);
                    var context = engine.roundContext();
                    var batch = new LinkedHashMap<TeamId, List<Purchase>>();
                    var origins = new LinkedHashMap<TeamId, AcceptedPurchases.Origin>();
                    for (int k = 0; k < 2; k++) {
                        var entry = replay.purchaseJournal().get(pi++);
                        requireContext("purchaseJournal", context, entry.context());
                        batch.put(entry.team(), entry.purchases());
                        origins.put(entry.team(), entry.origin());
                    }
                    engine.submitRecordedPurchases(context, batch, origins);
                }
                case RoundStart ignored -> {
                    if (mi + 1 >= replay.matchJournal().size()) return prefix(engine, replay, vi, si, pi, mi);
                    var context = engine.roundContext();
                    for (int k = 0; k < 2; k++) {
                        var entry = replay.matchJournal().get(mi++);
                        requireContext("matchJournal", context, entry.context());
                        engine.submit(context, entry.team(), entry.decision());
                    }
                    // Ticked here, not left to the next advanceToNextDecisionPoint()
                    // call's own internal tick loop: if this was the match's very last
                    // round, ticking drives roundPhase all the way to terminal FINISHED,
                    // and advanceToNextDecisionPoint() has no next barrier to report for
                    // that phase — it throws rather than reporting "now finished".
                    // Ticking manually here and checking isFinished() immediately after
                    // (same pattern SeriesEngineTest/RegulationLifecycleEngineTest use)
                    // avoids ever making that now-invalid call.
                    while (!engine.isFinished() && !engine.round().isOver()) engine.advanceOneTick();
                }
            }
            if (engine.isFinished()) break;
            point = engine.advanceToNextDecisionPoint();
        }
        requireExhausted(replay, vi, si, pi, mi);
        if (!replay.finalEventHash().isBlank() && !replay.finalEventHash().equals(engine.state().eventStream().contentHash()))
            throw bad("Replayed event stream does not match the recorded finalEventHash");
        return engine;
    }

    /** Only an exhausted journal without a completion hash is an intentional prefix. */
    private static Engine prefix(Engine engine, LoadedFullMatchReplay replay, int vi, int si, int pi, int mi) {
        if (!replay.finalEventHash().isBlank()) throw bad("Completed replay is missing recorded inputs");
        requireExhausted(replay, vi, si, pi, mi);
        return engine;
    }

    /** Missing/partial phase batches and unused suffixes cannot silently disappear. */
    private static void requireExhausted(LoadedFullMatchReplay replay, int vi, int si, int pi, int mi) {
        if (vi != replay.vetoJournal().size() || si != replay.sideChoiceJournal().size()
                || pi != replay.purchaseJournal().size() || mi != replay.matchJournal().size())
            throw bad("Replay contains unused, partial or out-of-order recorded inputs");
    }

    private static void requireContext(String journalName, RoundContext actual, RoundContext recorded) {
        if (actual.mapIndex() != recorded.mapIndex() || actual.roundIndex() != recorded.roundIndex())
            throw bad(journalName + " entry context does not match the engine's current round");
    }
    private static void requireMatch(String field, String recorded, String live) {
        if (!recorded.equals(live)) throw bad("Replay " + field + " " + recorded + " does not match supplied content's " + live);
    }

    private static List<Object> vetoJournal(List<AcceptedVeto> journal) {
        List<Object> result = new ArrayList<>();
        for (var entry : journal) result.add(object("stepIndex", entry.stepIndex(), "team", entry.team().value(),
                "action", entry.action().name(), "map", entry.map().value(), "origin", entry.origin().name()));
        return result;
    }
    private static List<AcceptedVeto> readVetoJournal(List<?> array, TeamId teamA, TeamId teamB) {
        List<AcceptedVeto> result = new ArrayList<>();
        for (var value : array) {
            var e = fields(value, "stepIndex", "team", "action", "map", "origin");
            result.add(new AcceptedVeto(integer(e.get("stepIndex")), team(string(e.get("team")), teamA, teamB),
                    VetoAction.valueOf(string(e.get("action"))), new MapId(string(e.get("map"))),
                    AcceptedPurchases.Origin.valueOf(string(e.get("origin")))));
        }
        return result;
    }
    private static List<Object> sideChoiceJournal(List<AcceptedSideChoice> journal) {
        List<Object> result = new ArrayList<>();
        for (var entry : journal) result.add(object("map", entry.map().value(), "team", entry.team().value(), "side", entry.side().name()));
        return result;
    }
    private static List<AcceptedSideChoice> readSideChoiceJournal(List<?> array, TeamId teamA, TeamId teamB) {
        List<AcceptedSideChoice> result = new ArrayList<>();
        for (var value : array) {
            var e = fields(value, "map", "team", "side");
            result.add(new AcceptedSideChoice(new MapId(string(e.get("map"))), team(string(e.get("team")), teamA, teamB), Side.valueOf(string(e.get("side")))));
        }
        return result;
    }
    private static List<Object> purchaseJournal(List<AcceptedPurchases> journal) {
        List<Object> result = new ArrayList<>();
        for (var entry : journal) result.add(object("mapIndex", entry.context().mapIndex(), "roundIndex", entry.context().roundIndex(),
                "team", entry.team().value(), "purchases", writePurchases(entry.purchases()), "origin", entry.origin().name()));
        return result;
    }
    private static List<AcceptedPurchases> readPurchaseJournal(List<?> array, FullMatchSetup setup, TeamId teamA, TeamId teamB) {
        List<AcceptedPurchases> result = new ArrayList<>();
        for (var value : array) {
            var e = fields(value, "mapIndex", "roundIndex", "team", "purchases", "origin");
            var context = context(setup, integer(e.get("mapIndex")), integer(e.get("roundIndex")));
            result.add(new AcceptedPurchases(context, team(string(e.get("team")), teamA, teamB),
                    readPurchases(list(e.get("purchases"))), AcceptedPurchases.Origin.valueOf(string(e.get("origin")))));
        }
        return result;
    }
    private static List<Object> writePurchases(List<Purchase> purchases) {
        List<Object> result = new ArrayList<>();
        for (var p : purchases) result.add(object("payer", p.payer().value(), "recipient", p.recipient().value(),
                "kind", p.kind().name(), "weaponId", p.weaponId()));
        return result;
    }
    private static List<Purchase> readPurchases(List<?> array) {
        List<Purchase> result = new ArrayList<>();
        for (var value : array) {
            var e = fields(value, "payer", "recipient", "kind", "weaponId");
            result.add(new Purchase(new PlayerId(integer(e.get("payer"))), new PlayerId(integer(e.get("recipient"))),
                    Purchase.Kind.valueOf(string(e.get("kind"))), string(e.get("weaponId"))));
        }
        return result;
    }
    private static List<Object> matchJournal(List<MatchAcceptedInput> journal) {
        List<Object> result = new ArrayList<>();
        for (var entry : journal) result.add(object("mapIndex", entry.context().mapIndex(), "roundIndex", entry.context().roundIndex(),
                "team", entry.team().value(), "decision", decision(entry.decision())));
        return result;
    }
    private static List<MatchAcceptedInput> readMatchJournal(List<?> array, FullMatchSetup setup, TeamId teamA, TeamId teamB) {
        List<MatchAcceptedInput> result = new ArrayList<>();
        for (var value : array) {
            var e = fields(value, "mapIndex", "roundIndex", "team", "decision");
            var context = context(setup, integer(e.get("mapIndex")), integer(e.get("roundIndex")));
            result.add(new MatchAcceptedInput(context, team(string(e.get("team")), teamA, teamB), decision(object(e.get("decision")))));
        }
        return result;
    }
    private static Map<String, Object> decision(Decision decision) {
        if (decision instanceof Acknowledge) return object("type", "Acknowledge");
        if (decision instanceof GameplanChoice choice) return object("type", "GameplanChoice", "planId", choice.planId(),
                "zoneObjectives", zoneObjectives(choice.zoneObjectives()));
        throw bad("Unsupported Decision type: " + decision.getClass());
    }
    private static Decision decision(Map<?, ?> value) {
        var e = object(value);
        return switch (string(e.get("type"))) {
            case "Acknowledge" -> new Acknowledge();
            case "GameplanChoice" -> new GameplanChoice(zoneObjectives(list(e.get("zoneObjectives"))), string(e.get("planId")));
            default -> throw bad("Unknown Decision type: " + e.get("type"));
        };
    }
    private static List<Object> zoneObjectives(Map<PlayerId, ZoneId> objectives) {
        List<Object> result = new ArrayList<>();
        objectives.entrySet().stream().sorted(java.util.Comparator.comparingInt(x -> x.getKey().value()))
                .forEach(entry -> result.add(object("playerId", entry.getKey().value(), "zone", entry.getValue().value())));
        return result;
    }
    private static Map<PlayerId, ZoneId> zoneObjectives(List<?> array) {
        Map<PlayerId, ZoneId> result = new LinkedHashMap<>();
        for (var value : array) {
            var e = fields(value, "playerId", "zone");
            result.put(new PlayerId(integer(e.get("playerId"))), new ZoneId(string(e.get("zone"))));
        }
        return result;
    }
    /** {@link RoundContext} requires some {@link SideAssignment}, but this reconstructed
     * journal entry's actual side (which may differ after a halftime/OT swap, unlike
     * this template-initial placeholder) is never consulted during replay: {@link
     * #replay} matches journal entries to live barriers by {@code mapIndex}/{@code
     * roundIndex} and resolved team, never by this field. */
    private static RoundContext context(FullMatchSetup setup, int mapIndex, int roundIndex) {
        return new RoundContext(mapIndex, roundIndex, 0, setup.initialSides(mapIndex));
    }
    private static TeamId team(String value, TeamId teamA, TeamId teamB) {
        var id = new TeamId(value);
        if (id.equals(teamA)) return teamA;
        if (id.equals(teamB)) return teamB;
        throw bad("Unknown team: " + value);
    }
    private static Map<String, Object> object(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }
    private static Map<?, ?> object(Object value) { if (!(value instanceof Map<?, ?> map)) throw bad("Expected object"); return map; }
    private static Map<?, ?> fields(Object value, String... names) {
        var m = object(value);
        if (m.size() != names.length) throw bad("Unexpected object fields");
        for (String name : names) if (!m.containsKey(name)) throw bad("Missing field: " + name);
        return m;
    }
    private static List<?> list(Object value) { if (!(value instanceof List<?> l)) throw bad("Expected array"); return l; }
    private static String string(Object value) { if (!(value instanceof String s)) throw bad("Expected string"); return s; }
    private static int integer(Object value) {
        if (!(value instanceof Number n)) throw bad("Expected integer");
        double d = n.doubleValue();
        if (!Double.isFinite(d) || d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) throw bad("Integer out of range");
        return (int) d;
    }
    private static IllegalArgumentException bad(String text) { return new IllegalArgumentException(text); }
}
