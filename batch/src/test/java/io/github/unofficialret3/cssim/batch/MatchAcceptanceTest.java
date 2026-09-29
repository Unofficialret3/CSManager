package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.map.MapId;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Acceptance fixtures exercise real validators, then compare untouched twin engines. */
class MatchAcceptanceTest {
    @Test void activeBo1CanForceOneDeclaredMap(@org.junit.jupiter.api.io.TempDir java.nio.file.Path out) throws Exception {
        var cohort = out.resolve("cohort");
        MatchAcceptance.main(new String[]{cohort.toString(), "1", "4204100000", "", "1", "Map4"});
        var protocol = java.nio.file.Files.readString(cohort.resolve("protocol.json"));
        assertTrue(protocol.contains("\"bestOf\":1"));
        assertTrue(protocol.contains("\"forceMap\":\"Map4\""));
        var result = java.nio.file.Files.readString(cohort.resolve("series-0001/result.json"));
        var inputs = MatchInputs.load("", 1);
        var target = new MapId("Map4");
        var preferences = java.util.Map.of(inputs.setup().teamA().id(), java.util.List.of(target),
                inputs.setup().teamB().id(), java.util.List.of(target));
        var independent = new MatchSession(inputs, 4204100000L, preferences);
        while (!independent.engine().isFinished()) independent.advance(2000, true);
        assertEquals(java.util.List.of(target), independent.engine().seriesMapOrder());
        assertTrue(result.contains(independent.engine().state().eventStream().contentHash()));
    }

    @Test void postBuyLoadoutEvidenceCoversEveryPlayedRoundWithoutChangingEvents(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path out) throws Exception {
        var inputs = MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL, 1);
        var observed = new MatchSession(inputs, 5151);
        var snapshots = MatchAcceptance.finishWithLoadouts(observed, 2000);
        var automatic = new MatchSession(inputs, 5151);
        while (!automatic.engine().isFinished()) automatic.advance(2000, true);
        assertEquals(automatic.engine().state().eventStream().contentHash(),
                observed.engine().state().eventStream().contentHash());
        long played = observed.engine().state().eventStream().events().stream()
                .filter(RoundLifecycle.class::isInstance).map(RoundLifecycle.class::cast)
                .filter(e -> e.kind() == RoundLifecycle.Kind.STARTED).count();
        assertEquals(played, snapshots.size());
        for (var round : snapshots) {
            assertEquals(10, round.players().size());
            assertEquals(10, round.players().stream().map(MatchEvidence.PlayerGear::player).distinct().count());
            assertTrue(round.players().stream().allMatch(p -> p.armor() >= 0));
        }
        MatchEvidence.writeLoadouts(out, snapshots);
        var data = (java.util.Map<?, ?>) io.github.unofficialret3.cssim.engine.data.JsonParser.parse(
                java.nio.file.Files.readString(out.resolve("round-loadouts.json")));
        assertEquals(1.0, data.get("schemaVersion"));
        assertEquals(played, ((java.util.List<?>) data.get("rounds")).size());
    }

    @Test void zeroRoundSafetyAbortStillExportsHonestEvidence(@org.junit.jupiter.api.io.TempDir java.nio.file.Path out) throws Exception {
        var content = MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL, 1);
        var setup = content.setup();
        content = content.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), setup.mapPool(),
                new MatchFormat(1, 1, 1, 4, 1)));
        var session = new MatchSession(content, 101);
        while (!session.engine().isFinished()) session.advance(100, true);
        assertTrue(session.engine().isAborted());
        var directory = out.resolve("aborted");
        MatchExport.write(directory, session);
        MatchEvidence.write(directory, session);
        var report = java.nio.file.Files.readString(directory.resolve("result.json"));
        assertTrue(report.contains("\"completedRounds\":0"));
        assertTrue(report.contains("\"aborted\":true"));
        assertTrue(java.nio.file.Files.readString(directory.resolve("summary.txt")).startsWith("Series aborted"));
    }

    @Test void rejectedInputsAndReversedArrivalPreserveWholeSeriesAndRng() throws Exception {
        var loaded = MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL, 3);
        var setup = loaded.setup();
        var inputs = loaded.withSetup(new FullMatchSetup(setup.teamA(), setup.teamB(), setup.mapPool(),
                new MatchFormat(3, 1, 1, 20, 50_000)));
        var a = Engine.series(inputs.setup(), inputs.economy(), inputs.veto(), Map.of(), 101);
        var b = Engine.series(inputs.setup(), inputs.economy(), inputs.veto(), Map.of(), 101);
        drive(a, inputs, false, true);
        drive(b, inputs, true, false);
        assertEquals(a.state().eventStream().contentHash(), b.state().eventStream().contentHash());
        assertEquals(a.purchaseJournal(), b.purchaseJournal());
        assertEquals(a.matchJournal(), b.matchJournal());
        assertEquals(a.vetoJournal(), b.vetoJournal());
        assertEquals(a.sideChoiceJournal(), b.sideChoiceJournal());
        assertEquals(a.economy().accounts(), b.economy().accounts());
        assertEquals(a.seriesScore(), b.seriesScore());
        assertEquals(a.state().rng().nextDouble(), b.state().rng().nextDouble());
        assertTrue(a.seriesMapWinners().size() >= 2);
        // The immediate replay API must retain provenance too, not only the paced consumer.
        var saved = io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.write(a, inputs.setup(), 101,
                inputs.economy(), inputs.veto(), inputs.weapons(), inputs.roles(), inputs.weights());
        var loadedReplay = io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.read(saved,
                inputs.availableContent(), inputs.economy(), inputs.veto(), inputs.weapons(), inputs.roles(), inputs.weights());
        var replayed = io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.replay(loadedReplay, inputs.economy(), inputs.veto());
        assertEquals(a.purchaseJournal(), replayed.purchaseJournal());
        assertEquals(a.vetoJournal(), replayed.vetoJournal());
        assertEquals(saved, io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.write(replayed, inputs.setup(), 101,
                inputs.economy(), inputs.veto(), inputs.weapons(), inputs.roles(), inputs.weights()));
    }

    /** Test-only driver varies arrival order while preserving each accepted decision. */
    private static void drive(Engine engine, MatchInputs inputs, boolean reversed, boolean injectInvalid) {
        var first = inputs.setup().teamA().id();
        var second = inputs.setup().teamB().id();
        var order = reversed ? List.of(second, first) : List.of(first, second);
        while (!engine.isFinished()) {
            switch (engine.advanceToNextDecisionPoint()) {
                case MatchStart ignored -> engine.submit(new Acknowledge());
                case MapVetoStart ignored -> {
                    if (injectInvalid) rejectWithoutMutation(engine,
                            () -> engine.submitVetoChoice(new ExplicitMapChoice(new MapId("not-in-pool"))));
                    engine.submitVetoChoice(new AcceptVetoRecommendation());
                }
                case SideChoiceStart point -> engine.submitSideChoice(point.choosingTeam(), Side.CT);
                case BuyStart point -> {
                    var choices = new LinkedHashMap<TeamId, BuyDecision>();
                    for (var team : order) choices.put(team, new AcceptBuyRecommendation());
                    if (injectInvalid) {
                        var bad = new LinkedHashMap<>(choices);
                        var payer = inputs.setup().teamB().players().getFirst();
                        bad.put(second, new ExplicitPurchases(List.of(new Purchase(payer, payer,
                                Purchase.Kind.WEAPON, "missing-weapon"))));
                        rejectWithoutMutation(engine, () -> engine.submitBuyDecisions(point.context(), inputs.buys(), bad));
                        rejectWithoutMutation(engine, () -> engine.submitRecordedPurchases(point.context(),
                                Map.of(first, List.of(), second, List.of()), Map.of(first, AcceptedPurchases.Origin.RECOMMENDED)));
                        rejectWithoutMutation(engine, () -> engine.submitRecordedPurchases(point.context(),
                                Map.of(first, List.of(), second, List.of(new Purchase(payer, payer, Purchase.Kind.WEAPON, "missing-weapon"))),
                                Map.of(first, AcceptedPurchases.Origin.RECOMMENDED, second, AcceptedPurchases.Origin.OVERRIDE)));
                    }
                    engine.submitBuyDecisions(point.context(), inputs.buys(), choices);
                }
                case RoundStart ignored -> {
                    if (injectInvalid) {
                        rejectWithoutMutation(engine, () -> engine.submit(engine.roundContext(), first,
                                GameplanChoice.select("missing-plan")));
                        var c = engine.roundContext();
                        rejectWithoutMutation(engine, () -> engine.submit(
                                new RoundContext(c.mapIndex(), c.roundIndex() + 1, c.startTick(), c.sides()), first, new Acknowledge()));
                    }
                    for (var team : order) engine.submit(engine.roundContext(), team, new Acknowledge());
                    while (!engine.isFinished() && !engine.round().isOver()) engine.advanceOneTick();
                }
            }
        }
    }

    /** Check observable state immediately; the untouched twin later checks buffered state/RNG. */
    private static void rejectWithoutMutation(Engine engine, Runnable action) {
        var hash = engine.state().eventStream().contentHash();
        var veto = engine.vetoJournal(); var sides = engine.sideChoiceJournal();
        var buys = engine.purchaseJournal(); var tactics = engine.matchJournal();
        var ledger = engine.isVetoResolved() ? engine.economy() : null;
        int tick = engine.state().tickIndex();
        assertThrows(IllegalArgumentException.class, action::run);
        assertEquals(hash, engine.state().eventStream().contentHash());
        assertEquals(tick, engine.state().tickIndex());
        assertEquals(veto, engine.vetoJournal()); assertEquals(sides, engine.sideChoiceJournal());
        assertEquals(buys, engine.purchaseJournal()); assertEquals(tactics, engine.matchJournal());
        if (ledger != null) assertSame(ledger, engine.economy());
    }
}
