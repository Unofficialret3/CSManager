package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.LedgerEntry;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** J-08 statistics reducer acceptance (roadmap J5 &#167;10.1): synthetic event-stream
 * fixtures, not a full Engine run — {@link MatchStatistics} is a pure fold, so its
 * correctness is checked directly against hand-built streams whose "right answer" is
 * known by construction, matching J-prework's own explicit ask.
 */
class MatchStatisticsTest {
    private static final TeamId RED = new TeamId("red"), BLUE = new TeamId("blue");
    private static PlayerId p(int id) { return new PlayerId(id); }
    private static final WeaponDefinition RIFLE =
            new WeaponDefinition("ak_47", "AK-47", WeaponCategory.RIFLE, List.of(Side.T), 2700, 36, .775, .98, 4, 600);
    private static final RoundContext CONTEXT =
            new RoundContext(0, 0, 0, new SideAssignment(RED, BLUE));

    private static Map<PlayerId, TeamId> roster(List<PlayerId> red, List<PlayerId> blue) {
        var result = new LinkedHashMap<PlayerId, TeamId>();
        for (var id : red) result.put(id, RED);
        for (var id : blue) result.put(id, BLUE);
        return result;
    }
    private static List<Event> oneRound(RoundOutcome outcome, Event... body) {
        var events = new ArrayList<Event>();
        events.add(new RoundLifecycle(0, CONTEXT, RoundLifecycle.Kind.STARTED));
        events.addAll(List.of(body));
        events.add(new RoundEnded(100, outcome));
        events.add(new RoundLifecycle(101, CONTEXT, RoundLifecycle.Kind.COMPLETED));
        return events;
    }

    @Test void enemyKillsDeathsAndFriendlyFireAreCountedSeparately() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Kill(10, p(0), p(2), RIFLE, false),   // enemy kill
                new Kill(20, p(1), p(0), RIFLE, false));  // teamkill
        var rounds = MatchStatistics.reduceRounds(events, roster);
        assertEquals(1, rounds.size());
        var byId = byId(rounds.getFirst());
        assertEquals(1, byId.get(p(0)).enemyKills()); assertEquals(0, byId.get(p(0)).teamKills());
        assertFalse(byId.get(p(0)).survived());
        assertEquals(0, byId.get(p(1)).enemyKills()); assertEquals(1, byId.get(p(1)).teamKills());
        assertTrue(byId.get(p(1)).survived());
        assertFalse(byId.get(p(2)).survived()); // deaths are implied by !survived(), not a separate counter
    }

    @Test void assistRequiresTheDamageThresholdFromADifferentTeammate() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Damage(5, p(0), p(2), MatchStatistics.ASSIST_DAMAGE, RIFLE), // exactly threshold
                new Kill(10, p(1), p(2), RIFLE, false));
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        assertEquals(1, byId.get(p(0)).assists()); // damaged, did not land the kill
        assertEquals(0, byId.get(p(1)).assists()); // the killer never gets their own assist
    }

    @Test void assistBelowThresholdDoesNotCount() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Damage(5, p(0), p(2), MatchStatistics.ASSIST_DAMAGE - 1, RIFLE),
                new Kill(10, p(1), p(2), RIFLE, false));
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        assertEquals(0, byId.get(p(0)).assists());
    }

    @Test void aTeammatesRevengeKillWithinTheWindowMarksTheEarlierDeathTraded() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2)));
        var events = oneRound(new RoundOutcome(Side.CT, RoundEndReason.ELIMINATION),
                new Kill(10, p(2), p(0), RIFLE, false),                                    // p2 kills p0
                new Kill(10 + MatchStatistics.TRADE_WINDOW_TICKS, p(1), p(2), RIFLE, false)); // p1 avenges within the window
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        assertTrue(byId.get(p(0)).tradedDeath());
    }

    @Test void aRevengeKillOutsideTheWindowDoesNotCountAsATrade() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2)));
        var events = oneRound(new RoundOutcome(Side.CT, RoundEndReason.ELIMINATION),
                new Kill(10, p(2), p(0), RIFLE, false),
                new Kill(10 + MatchStatistics.TRADE_WINDOW_TICKS + 1, p(1), p(2), RIFLE, false));
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        assertFalse(byId.get(p(0)).tradedDeath());
    }

    @Test void multiKillHistogramCountsEnemyKillsOnlyInOneRound() {
        var roster = roster(List.of(p(0)), List.of(p(1), p(2), p(3)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Kill(10, p(0), p(1), RIFLE, false),
                new Kill(20, p(0), p(2), RIFLE, false),
                new Kill(30, p(0), p(3), RIFLE, false));
        var rounds = MatchStatistics.reduceRounds(events, roster);
        var stats = MatchStatistics.aggregate(rounds, Optional.empty());
        var p0 = stats.stream().filter(s -> s.id().equals(p(0))).findFirst().orElseThrow();
        assertEquals(Map.of(3, 1), p0.multiKillHistogram()); // one round with exactly 3 enemy kills
        assertEquals(3, p0.enemyKills());
    }

    @Test void loneSurvivorAgainstLivingOpponentsRegistersAClutchAttemptAndWin() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2), p(3)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Kill(10, p(2), p(1), RIFLE, false),  // red drops to 1 (p0) while blue still has 2 -> clutch attempt registers for p0, vs 2
                new Kill(20, p(0), p(2), RIFLE, false),
                new Kill(30, p(0), p(3), RIFLE, false)); // p0's team (red/T) wins
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        var p0 = byId.get(p(0));
        assertTrue(p0.clutchOpponents().isPresent());
        assertEquals(2, p0.clutchOpponents().getAsInt());
        assertTrue(p0.clutchWon());
    }

    @Test void aLostClutchAttemptIsNotAWin() {
        var roster = roster(List.of(p(0), p(1)), List.of(p(2), p(3)));
        var events = oneRound(new RoundOutcome(Side.CT, RoundEndReason.ELIMINATION),
                new Kill(10, p(2), p(1), RIFLE, false),  // red drops to 1 -> p0 attempts a 1v2
                new Kill(20, p(3), p(0), RIFLE, false)); // p0 dies, blue (CT) wins
        var byId = byId(MatchStatistics.reduceRounds(events, roster).getFirst());
        var p0 = byId.get(p(0));
        assertTrue(p0.clutchOpponents().isPresent());
        assertEquals(2, p0.clutchOpponents().getAsInt());
        assertFalse(p0.clutchWon());
        assertFalse(p0.survived());
    }

    @Test void fireDamageIsTrackedSeparatelyFromFirearmDamageAndExcludedFromAdr() throws Exception {
        var roster = roster(List.of(p(0)), List.of(p(1)));
        var events = oneRound(new RoundOutcome(Side.T, RoundEndReason.ELIMINATION),
                new Damage(5, p(0), p(1), 30, RIFLE),
                new FireDamage(6, p(0), p(1), 15),
                new FireKill(10, p(0), p(1)));
        var rounds = MatchStatistics.reduceRounds(events, roster);
        var byId = byId(rounds.getFirst());
        assertEquals(30, byId.get(p(0)).enemyFirearmDamage());
        assertEquals(15, byId.get(p(0)).enemyFireDamage());
        var stats = MatchStatistics.aggregate(rounds, Optional.empty());
        var p0 = stats.stream().filter(s -> s.id().equals(p(0))).findFirst().orElseThrow();
        assertEquals(30, p0.enemyFirearmDamage()); // ADR input excludes fire, per the class's documented scope
        assertEquals(1, p0.enemyKills()); // FireKill still counts as an enemy kill
    }

    @Test void economyReductionSeparatesSpendFromAwardsAndKeepsTheLastBalance() {
        var events = List.<Event>of(
                new EconomyAdjusted(0, new LedgerEntry(CONTEXT, RED, p(0), LedgerEntry.Reason.RESET, 800, 800, 800, "")),
                new EconomyAdjusted(1, new LedgerEntry(CONTEXT, RED, p(0), LedgerEntry.Reason.PURCHASE, -650, -650, 150, "KEVLAR")),
                new EconomyAdjusted(2, new LedgerEntry(CONTEXT, RED, p(0), LedgerEntry.Reason.KILL, 300, 300, 450, "")));
        var stats = MatchStatistics.reduceEconomy(events);
        assertEquals(1, stats.size());
        var p0 = stats.getFirst();
        assertEquals(650, p0.totalSpend());
        assertEquals(1100, p0.totalAwards()); // RESET (800) + KILL (300)
        assertEquals(450, p0.endBalance());
    }

    @Test void ratingMatchesTheHandComputedFormulaFromTheFrozenRules() throws Exception {
        var rules = io.github.unofficialret3.cssim.engine.core.RatingRules.load(
                Path.of(System.getProperty("cssim.dataDir"), "match-rules/simulator-mr12-v2.json"));
        // killWeight=0.40, damageWeight=0.35, survivalWeight=0.25; references 0.70 / 75.0 / 0.30
        var rating = rules.rating(14, 1500, 6, 20).orElseThrow(); // kpr=0.70, adr=75.0, survival=0.30 -> each component exactly 1.0
        assertEquals(1.0, rating, 1e-9);
        assertTrue(rules.rating(0, 0, 0, 0).isEmpty()); // zero rounds -> UNAVAILABLE
    }

    private static Map<PlayerId, MatchStatistics.PlayerRoundStats> byId(MatchStatistics.RoundStats round) {
        var result = new LinkedHashMap<PlayerId, MatchStatistics.PlayerRoundStats>();
        for (var player : round.players()) result.put(player.id(), player);
        return result;
    }
}
