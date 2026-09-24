package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.LedgerEntry;
import java.util.*;

/** J-aware event-stream statistics (J-08, roadmap J5 &#167;10.1): "statistics are reducers,
 * not gameplay authority" — every method here is a pure fold over an already-produced,
 * already-hashed {@link Event} stream (typically {@link Engine#state()}{@code
 * .eventStream().events()}), never a second source of truth about what happened.
 * Round/map boundaries come from {@link RoundLifecycle}, already carrying stable
 * {@link RoundContext} identities; economy comes from {@link EconomyAdjusted}'s
 * embedded {@link LedgerEntry}, not a separate ledger reference.
 *
 * <p>Distinct from, and does not replace, the pre-J {@link Statistics}: that reducer
 * explicitly rejects {@code EconomyAdjusted}/{@code RoundLifecycle} (a J stream can't be
 * fed to it), uses a bare 1–10 {@code PlayerId} convention with no persistent-team
 * concept, and remains the reducer for pre-J fixed-loadout single-round batches.
 *
 * <p><strong>Trade definition</strong> (versioned, preserved from {@link Statistics}):
 * a death counts as traded when a teammate of the dead player kills that player's own
 * killer within {@link #TRADE_WINDOW_TICKS}. This is unrelated to {@link
 * Kill#wasTrade()}, an engine-internal "was the victim themselves a recent killer"
 * flag with no team awareness, computed for a different purpose inside the simulator.
 *
 * <p><strong>Scope</strong>: fire/utility damage is tracked separately from firearm
 * damage but deliberately excluded from ADR/rating inputs — J-prework &#167;10.1: "Fire
 * metrics must become correct before reporting fire support... Keep HE/decoy
 * unsupported until their effects exist." Clutches use a single, simple definition
 * (first lone-survivor moment against a still-living enemy team; win iff that player's
 * team wins the round) with no simultaneous-1v1 special case, a documented
 * simplification. Utility-damage totals beyond fire/firearm are not tracked at all
 * (grenades don't deal health damage in this engine yet).
 */
public final class MatchStatistics {
    /** Damage required for an assist — the same project definition {@link Statistics}
     * already uses, versioned here rather than silently redefined. */
    public static final double ASSIST_DAMAGE = Statistics.ASSIST_DAMAGE;
    /** A teammate must kill the killer within five simulation seconds of the death —
     * the same project definition {@link Statistics} already uses. */
    public static final int TRADE_WINDOW_TICKS = Statistics.TRADE_WINDOW_TICKS;

    private MatchStatistics() { }

    /** One player's complete reduction for one completed round.
     * @param id player identity
     * @param team persistent team
     * @param enemyKills firearm kills of an opposing-team player
     * @param teamKills firearm kills of a same-team player
     * @param assists damage-threshold assists on an enemy this player did not kill
     * @param enemyFirearmDamage firearm damage dealt to opposing-team players
     * @param friendlyFirearmDamage firearm damage dealt to same-team players
     * @param enemyFireDamage fire damage dealt to opposing-team players, tracked separately
     * @param friendlyFireDamage fire damage dealt to same-team players, tracked separately
     * @param survived alive at the round's terminal boundary
     * @param tradedDeath this player's own death was avenged by a teammate within the trade window
     * @param clutchOpponents living enemies at this player's first lone-survivor moment, if any this round
     * @param clutchWon whether a registered clutch attempt's team won the round
     */
    public record PlayerRoundStats(PlayerId id, TeamId team, int enemyKills, int teamKills, int assists,
            double enemyFirearmDamage, double friendlyFirearmDamage, double enemyFireDamage, double friendlyFireDamage,
            boolean survived, boolean tradedDeath, OptionalInt clutchOpponents, boolean clutchWon) {
    }

    /** One completed round's full reduction.
     * @param context round identity
     * @param outcome the round's actual terminal result
     * @param players every player's reduction, in the supplied roster order
     */
    public record RoundStats(RoundContext context, RoundOutcome outcome, List<PlayerRoundStats> players) {
        /** Copies players.
         * @throws NullPointerException if an argument or element is null
         */
        public RoundStats { Objects.requireNonNull(context); Objects.requireNonNull(outcome); players = List.copyOf(players); }
    }

    /** Reduces every completed round in an event stream into per-player round stats.
     * Rounds are delimited by {@link RoundLifecycle.Kind#STARTED}/{@link
     * RoundLifecycle.Kind#COMPLETED} pairs; a trailing {@code ABORTED} marker is a series/map-level signal
     * only (the match didn't conclude), not an invalidation of the rounds that already
     * completed before it — whether to exclude such a match's rounds from a larger
     * cross-match sample is the caller's decision (roadmap J5 &#167;10.1: exclude aborted
     * <em>maps</em> from completed-<em>match</em> aggregates, not individual completed
     * rounds within a run that later aborted).
     * @param events a complete or partial event stream, in emission order
     * @param roster every player's persistent team, in the order per-round results should list them
     * @return completed rounds, in stream order
     * @throws NullPointerException if either argument, or a roster value, is null
     * @throws IllegalArgumentException if a round's events reference a player absent from {@code roster}
     */
    public static List<RoundStats> reduceRounds(List<Event> events, Map<PlayerId, TeamId> roster) {
        Objects.requireNonNull(events); Objects.requireNonNull(roster);
        roster.values().forEach(Objects::requireNonNull);
        List<RoundStats> result = new ArrayList<>();
        RoundContext currentContext = null;
        List<Event> currentSlice = null;
        for (Event event : events) {
            if (event instanceof RoundLifecycle lifecycle) {
                switch (lifecycle.kind()) {
                    case STARTED -> { currentContext = lifecycle.context(); currentSlice = new ArrayList<>(); }
                    case COMPLETED -> {
                        result.add(reduceOneRound(currentContext, currentSlice, roster));
                        currentContext = null; currentSlice = null;
                    }
                    case ABORTED -> { /* series/map-level signal only; see javadoc above */ }
                }
            } else if (currentSlice != null) {
                currentSlice.add(event);
            }
        }
        return result;
    }

    private static RoundStats reduceOneRound(RoundContext context, List<Event> events, Map<PlayerId, TeamId> roster) {
        Map<PlayerId, Map<PlayerId, Double>> firearmDamage = new LinkedHashMap<>();
        for (PlayerId id : roster.keySet()) firearmDamage.put(id, new LinkedHashMap<>());
        Map<PlayerId, Integer> enemyKills = new LinkedHashMap<>(), teamKills = new LinkedHashMap<>(), assists = new LinkedHashMap<>();
        Map<PlayerId, Double> enemyFirearm = new LinkedHashMap<>(), friendlyFirearm = new LinkedHashMap<>();
        Map<PlayerId, Double> enemyFire = new LinkedHashMap<>(), friendlyFire = new LinkedHashMap<>();
        for (PlayerId id : roster.keySet()) {
            enemyKills.put(id, 0); teamKills.put(id, 0); assists.put(id, 0);
            enemyFirearm.put(id, 0.0); friendlyFirearm.put(id, 0.0); enemyFire.put(id, 0.0); friendlyFire.put(id, 0.0);
        }
        Set<PlayerId> dead = new LinkedHashSet<>();
        Set<PlayerId> traded = new LinkedHashSet<>();
        List<Kill> killHistory = new ArrayList<>();
        Map<TeamId, Integer> alive = new LinkedHashMap<>();
        for (var entry : roster.entrySet()) alive.merge(entry.getValue(), 1, Integer::sum);
        Map<PlayerId, Integer> clutchOpponents = new LinkedHashMap<>();
        RoundOutcome outcome = null;

        for (Event event : events) {
            switch (event) {
                case Damage hit -> {
                    boolean friendly = team(roster, hit.attacker()).equals(team(roster, hit.victim()));
                    (friendly ? friendlyFirearm : enemyFirearm).merge(hit.attacker(), hit.amount(), Double::sum);
                    if (!friendly) firearmDamage.get(hit.attacker()).merge(hit.victim(), hit.amount(), Double::sum);
                }
                case FireDamage hit -> {
                    boolean friendly = team(roster, hit.thrower()).equals(team(roster, hit.victim()));
                    (friendly ? friendlyFire : enemyFire).merge(hit.thrower(), hit.amount(), Double::sum);
                }
                case Kill kill -> {
                    boolean friendly = team(roster, kill.killer()).equals(team(roster, kill.victim()));
                    teamKills.merge(kill.killer(), friendly ? 1 : 0, Integer::sum);
                    enemyKills.merge(kill.killer(), friendly ? 0 : 1, Integer::sum);
                    if (!friendly) assistsFor(roster, firearmDamage, kill, assists);
                    for (Kill previous : killHistory) {
                        long delay = (long) kill.tickIndex() - previous.tickIndex();
                        if (previous.killer().equals(kill.victim()) && team(roster, previous.victim()).equals(team(roster, kill.killer()))
                                && delay >= 0 && delay <= TRADE_WINDOW_TICKS) traded.add(previous.victim());
                    }
                    killHistory.add(kill);
                    markDead(kill.victim(), roster, dead, alive, clutchOpponents);
                }
                case FireKill kill -> {
                    boolean friendly = team(roster, kill.thrower()).equals(team(roster, kill.victim()));
                    teamKills.merge(kill.thrower(), friendly ? 1 : 0, Integer::sum);
                    enemyKills.merge(kill.thrower(), friendly ? 0 : 1, Integer::sum);
                    markDead(kill.victim(), roster, dead, alive, clutchOpponents);
                }
                case RoundEnded ended -> outcome = ended.outcome();
                default -> { }
            }
        }
        if (outcome == null) throw new IllegalArgumentException("Round slice has no RoundEnded");
        List<PlayerRoundStats> players = new ArrayList<>();
        for (PlayerId id : roster.keySet()) {
            TeamId teamId = roster.get(id);
            boolean survived = !dead.contains(id);
            OptionalInt clutch = clutchOpponents.containsKey(id) ? OptionalInt.of(clutchOpponents.get(id)) : OptionalInt.empty();
            Side clutchTeamSide = context.sides().sideOf(teamId);
            boolean clutchWon = clutch.isPresent() && outcome.winner() == clutchTeamSide;
            players.add(new PlayerRoundStats(id, teamId, enemyKills.get(id), teamKills.get(id), assists.get(id),
                    enemyFirearm.get(id), friendlyFirearm.get(id), enemyFire.get(id), friendlyFire.get(id),
                    survived, traded.contains(id), clutch, clutchWon));
        }
        return new RoundStats(context, outcome, players);
    }

    /** Cumulative-damage assist, matching {@link Statistics}'s existing definition
     * exactly: any other teammate of the killer whose total enemy damage on this victim
     * reaches {@link #ASSIST_DAMAGE}, evaluated at the moment of the kill. */
    private static void assistsFor(Map<PlayerId, TeamId> roster, Map<PlayerId, Map<PlayerId, Double>> firearmDamage,
            Kill kill, Map<PlayerId, Integer> assists) {
        TeamId killerTeam = team(roster, kill.killer());
        for (PlayerId helper : roster.keySet()) {
            if (helper.equals(kill.killer()) || !roster.get(helper).equals(killerTeam)) continue;
            double amount = firearmDamage.get(helper).getOrDefault(kill.victim(), 0.0);
            if (amount >= ASSIST_DAMAGE) assists.merge(helper, 1, Integer::sum);
        }
    }

    /** Removes the dead player from their team's alive count and, if that team just
     * dropped to exactly one living player while the opposing team still has any,
     * registers that survivor's first clutch attempt (never overwritten by a later
     * trigger the same round). */
    private static void markDead(PlayerId victim, Map<PlayerId, TeamId> roster, Set<PlayerId> dead,
            Map<TeamId, Integer> alive, Map<PlayerId, Integer> clutchOpponents) {
        if (!dead.add(victim)) return; // already recorded (e.g. a bomb/environment death elsewhere); no double count
        TeamId victimTeam = roster.get(victim);
        int remaining = alive.merge(victimTeam, -1, Integer::sum);
        if (remaining != 1) return;
        for (var entry : alive.entrySet()) {
            if (entry.getKey().equals(victimTeam) || entry.getValue() <= 0) continue;
            PlayerId survivor = roster.entrySet().stream()
                    .filter(e -> e.getValue().equals(victimTeam) && !dead.contains(e.getKey())).findFirst()
                    .map(Map.Entry::getKey).orElse(null);
            if (survivor != null) clutchOpponents.putIfAbsent(survivor, entry.getValue());
        }
    }

    private static TeamId team(Map<PlayerId, TeamId> roster, PlayerId id) {
        TeamId team = roster.get(id);
        if (team == null) throw new IllegalArgumentException("Player absent from roster: " + id);
        return team;
    }

    /** One player's aggregated series/match totals — numerators and denominators kept
     * separate so a caller can further aggregate across matches correctly (roadmap J5
     * &#167;10.1: never average per-round or per-map percentages).
     * @param id player identity
     * @param team persistent team
     * @param roundsPlayed completed rounds included in this aggregate
     * @param enemyKills total enemy firearm kills
     * @param teamKills total teamkills
     * @param deaths total deaths (rounds not survived)
     * @param assists total assists
     * @param enemyFirearmDamage total firearm damage dealt to opponents
     * @param survivedRounds rounds survived to the terminal boundary
     * @param tradedDeaths deaths avenged by a teammate within the trade window
     * @param multiKillHistogram enemy-kill count in a single round mapped to how many rounds reached exactly that count
     * @param clutchAttempts rounds with a registered clutch attempt
     * @param clutchWins clutch attempts that won the round
     * @param rating this player's rating, or empty for zero rounds played
     */
    public record PlayerMatchStats(PlayerId id, TeamId team, int roundsPlayed, int enemyKills, int teamKills, int deaths,
            int assists, double enemyFirearmDamage, int survivedRounds, int tradedDeaths,
            Map<Integer, Integer> multiKillHistogram, int clutchAttempts, int clutchWins, Optional<Double> rating) {
        /** Copies the histogram.
         * @throws NullPointerException if an argument, or the histogram/rating, is null
         */
        public PlayerMatchStats { multiKillHistogram = Map.copyOf(multiKillHistogram); Objects.requireNonNull(rating); }
        /** Returns enemy kills per round played, or {@link Double#NaN} for zero rounds.
         * @return kills-per-round ratio
         */
        public double killsPerRound() { return roundsPlayed == 0 ? Double.NaN : (double) enemyKills / roundsPlayed; }
        /** Returns average firearm damage to opponents per round played (fire excluded;
         * see the class javadoc's scope note), or {@link Double#NaN} for zero rounds.
         * @return average-damage-per-round ratio
         */
        public double adr() { return roundsPlayed == 0 ? Double.NaN : enemyFirearmDamage / roundsPlayed; }
    }

    /** Aggregates completed-round reductions into per-player match totals.
     * @param rounds completed rounds to aggregate, typically {@link #reduceRounds}'s result
     * @param rating optional rating rules; a player's {@code rating()} is empty without them too
     * @return one aggregate per player that appeared in any round, in first-seen order
     * @throws NullPointerException if either argument, or a round, is null
     * @throws IllegalArgumentException if rounds is empty
     */
    public static List<PlayerMatchStats> aggregate(List<RoundStats> rounds, Optional<RatingRules> rating) {
        Objects.requireNonNull(rounds); Objects.requireNonNull(rating);
        if (rounds.isEmpty()) throw new IllegalArgumentException("No rounds to aggregate");
        Map<PlayerId, TeamId> teamOf = new LinkedHashMap<>();
        Map<PlayerId, Integer> playedCount = new LinkedHashMap<>(), enemyKills = new LinkedHashMap<>(), teamKills = new LinkedHashMap<>();
        Map<PlayerId, Integer> deaths = new LinkedHashMap<>(), assists = new LinkedHashMap<>(), survived = new LinkedHashMap<>(), traded = new LinkedHashMap<>();
        Map<PlayerId, Integer> clutchAttempts = new LinkedHashMap<>(), clutchWins = new LinkedHashMap<>();
        Map<PlayerId, Double> enemyDamage = new LinkedHashMap<>();
        Map<PlayerId, Map<Integer, Integer>> histograms = new LinkedHashMap<>();
        for (RoundStats round : rounds) {
            for (PlayerRoundStats player : round.players()) {
                teamOf.put(player.id(), player.team());
                playedCount.merge(player.id(), 1, Integer::sum);
                enemyKills.merge(player.id(), player.enemyKills(), Integer::sum);
                teamKills.merge(player.id(), player.teamKills(), Integer::sum);
                deaths.merge(player.id(), player.survived() ? 0 : 1, Integer::sum);
                assists.merge(player.id(), player.assists(), Integer::sum);
                survived.merge(player.id(), player.survived() ? 1 : 0, Integer::sum);
                traded.merge(player.id(), player.tradedDeath() ? 1 : 0, Integer::sum);
                clutchAttempts.merge(player.id(), player.clutchOpponents().isPresent() ? 1 : 0, Integer::sum);
                clutchWins.merge(player.id(), player.clutchWon() ? 1 : 0, Integer::sum);
                enemyDamage.merge(player.id(), player.enemyFirearmDamage(), Double::sum);
                histograms.computeIfAbsent(player.id(), ignored -> new LinkedHashMap<>())
                        .merge(player.enemyKills(), 1, Integer::sum);
            }
        }
        List<PlayerMatchStats> result = new ArrayList<>();
        for (PlayerId id : teamOf.keySet()) {
            int played = playedCount.get(id);
            Optional<Double> value = rating.map(r -> r.rating(enemyKills.get(id), enemyDamage.get(id), survived.get(id), played)).orElse(Optional.empty());
            result.add(new PlayerMatchStats(id, teamOf.get(id), played, enemyKills.get(id), teamKills.get(id), deaths.get(id),
                    assists.get(id), enemyDamage.get(id), survived.get(id), traded.get(id), histograms.get(id),
                    clutchAttempts.get(id), clutchWins.get(id), value));
        }
        return result;
    }

    /** One player's economy totals across a set of {@link EconomyAdjusted} entries.
     * @param id player identity
     * @param team persistent team
     * @param totalSpend total money spent on purchases (positive)
     * @param totalAwards total money received from kill/win/loss/plant/defuse/reset awards (positive)
     * @param endBalance the balance after the last recorded entry
     */
    public record PlayerEconomyStats(PlayerId id, TeamId team, int totalSpend, int totalAwards, int endBalance) {
    }

    /** Reduces every {@link EconomyAdjusted} event into per-player economy totals, in
     * commit order — spend and awards kept separate, matching roadmap J5 &#167;10.1's
     * economy contract ("start balance, spend, ... reasoned awards and end balance").
     * @param events a complete or partial event stream, in emission order
     * @return one aggregate per player that had at least one ledger entry, in first-seen order
     * @throws NullPointerException if events is null
     */
    public static List<PlayerEconomyStats> reduceEconomy(List<Event> events) {
        Objects.requireNonNull(events);
        Map<PlayerId, TeamId> teamOf = new LinkedHashMap<>();
        Map<PlayerId, Integer> spend = new LinkedHashMap<>(), awards = new LinkedHashMap<>(), balance = new LinkedHashMap<>();
        for (Event event : events) {
            if (!(event instanceof EconomyAdjusted adjusted)) continue;
            LedgerEntry entry = adjusted.entry();
            teamOf.put(entry.player(), entry.team());
            balance.put(entry.player(), entry.balance());
            if (entry.reason() == LedgerEntry.Reason.PURCHASE) spend.merge(entry.player(), -entry.appliedDelta(), Integer::sum);
            else if (entry.appliedDelta() > 0) awards.merge(entry.player(), entry.appliedDelta(), Integer::sum);
        }
        List<PlayerEconomyStats> result = new ArrayList<>();
        for (PlayerId id : teamOf.keySet()) result.add(new PlayerEconomyStats(id, teamOf.get(id),
                spend.getOrDefault(id, 0), awards.getOrDefault(id, 0), balance.get(id)));
        return result;
    }
}
