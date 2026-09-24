package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.ArrayList;
import java.util.List;

/** Deterministic reductions of typed events, independent of how workers finish. */
public final class Statistics {
    /** Damage required for an assist; an explicit project definition, not an HLTV claim. */
    public static final double ASSIST_DAMAGE = 20;
    /** A teammate must kill the killer within five simulation seconds of the death. */
    public static final int TRADE_WINDOW_TICKS = 5000 / Engine.TICK_MS;
    private Statistics() { }

    /**
     * Reduces one finished round. IDs 1–5 identify A, 6–10 B; list order breaks same-tick ties.
     * @param index batch index
     * @param seed actual seed
     * @param scenario roster/side inputs
     * @param stream completed event stream
     * @return compact round result
     * @throws IllegalArgumentException if the stream lacks a round ending or has invalid player IDs
     */
    public static RoundSample analyze(int index, long seed, Scenario scenario, EventStream stream) {
        double[][] damage = new double[10][10];
        int[] kills = new int[10], deaths = new int[10], assists = new int[10], openingKills = new int[10], openingDeaths = new int[10];
        boolean[] traded = new boolean[10];
        List<Kill> history = new ArrayList<>();
        RoundEnded end = null;
        boolean planted = false;
        for (Event event : stream.events()) {
            switch (event) {
                case Damage hit -> {
                    int a = slot(hit.attacker()), b = slot(hit.victim());
                    if (a / 5 != b / 5) damage[a][b] += hit.amount();
                }
                case Kill kill -> {
                    int a = slot(kill.killer()), b = slot(kill.victim());
                    kills[a]++; deaths[b]++;
                    for (int helper = 0; helper < 10; helper++) {
                        if (helper != a && helper / 5 == a / 5 && damage[helper][b] >= ASSIST_DAMAGE) assists[helper]++;
                    }
                    if (history.isEmpty()) { openingKills[a]++; openingDeaths[b]++; }
                    for (Kill previous : history) {
                        int dead = slot(previous.victim());
                        int delay = kill.tickIndex() - previous.tickIndex();
                        if (previous.killer().equals(kill.victim()) && dead / 5 == a / 5 && delay >= 0 && delay <= TRADE_WINDOW_TICKS) traded[dead] = true;
                    }
                    history.add(kill);
                }
                case BombPlanted ignored -> planted = true;
                case RoundEnded ended -> end = ended;
                case io.github.unofficialret3.cssim.engine.core.EconomyAdjusted ignored -> throw new IllegalArgumentException("Round-only consumer cannot consume economy events");
                case io.github.unofficialret3.cssim.engine.core.RoundLifecycle ignored -> throw new IllegalArgumentException("Round-only consumer cannot consume a repeated-round stream");
                case io.github.unofficialret3.cssim.engine.core.CombatActivity ignored -> { }
                case Tick ignored -> { }
                // Utility (Block H) isn't reflected in stats yet - a scoped follow-up, not this item's job.
                case UtilityThrown ignored -> { }
                case UtilityActive ignored -> { }
                case PlayerBlinded ignored -> { }
                case FireDamage ignored -> { }
                case io.github.unofficialret3.cssim.engine.core.TacticEvent ignored -> { }
                case FireKill ignored -> { }
            }
        }
        if (end == null) throw new IllegalArgumentException("Cannot analyze an unfinished round");
        List<PlayerRound> players = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            double totalDamage = 0;
            for (double amount : damage[i]) totalDamage += amount;
            var roster = i < 5 ? scenario.a() : scenario.b();
            Side side = i < 5 ? scenario.aSide() : other(scenario.aSide());
            players.add(new PlayerRound(i + 1, i < 5 ? "A" : "B", roster.players().get(i % 5).name(), side,
                    kills[i], deaths[i], assists[i], totalDamage, deaths[i] == 0, traded[i], openingKills[i], openingDeaths[i]));
        }
        return new RoundSample(index, seed, scenario.aSide(), end.outcome().winner(), end.outcome().reason(), end.tickIndex(),
                planted, stream.contentHash(), players);
    }

    /**
     * Aggregates in sample order; no parallel floating-point reductions.
     * @param rounds nonempty ordered round samples
     * @return immutable report
     * @throws IllegalArgumentException if the list is empty
     * @throws NullPointerException if rounds or an entry is null
     */
    public static BatchReport summarize(List<RoundSample> rounds) {
        if (rounds.isEmpty()) throw new IllegalArgumentException("No rounds to summarize");
        int n = rounds.size();
        List<PlayerSummary> players = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            double kills = 0, deaths = 0, assists = 0, damage = 0, kast = 0, openingKills = 0, openingDeaths = 0;
            for (RoundSample round : rounds) {
                var p = round.players().get(i);
                kills += p.kills(); deaths += p.deaths(); assists += p.assists(); damage += p.damage();
                if (p.kills() > 0 || p.assists() > 0 || p.survived() || p.tradedDeath()) kast++;
                openingKills += p.openingKills(); openingDeaths += p.openingDeaths();
            }
            var p = rounds.getFirst().players().get(i);
            players.add(new PlayerSummary(p.id(), p.team(), p.name(), kills/n, deaths/n, assists/n, damage/n, kast/n,
                    (openingKills+openingDeaths)/n, ratio(openingKills, openingKills+openingDeaths)));
        }
        List<TeamSummary> teams = new ArrayList<>();
        for (int team = 0; team < 2; team++) {
            int wins = 0, plants = 0, openings = 0, openingWins = 0;
            for (RoundSample round : rounds) {
                Side side = team == 0 ? round.aSide() : other(round.aSide());
                if (round.winner() == side) wins++;
                if (round.planted() && side == Side.T) plants++;
                int attempts = 0;
                for (int i = team * 5; i < team * 5 + 5; i++) {
                    var p = round.players().get(i);
                    attempts += p.openingKills() + p.openingDeaths();
                    openingWins += p.openingKills();
                }
                if (attempts > 0) openings++;
            }
            double kills = 0, adr = 0, kast = 0;
            for (int i = team * 5; i < team * 5 + 5; i++) {
                kills += players.get(i).killsPerRound(); adr += players.get(i).adr(); kast += players.get(i).kast();
            }
            teams.add(new TeamSummary(team == 0 ? "A" : "B", wins, wilson(wins, n), kills, adr/5, kast/5,
                    (double)openings/n, ratio(openingWins, openings), (double)plants/n));
        }
        double[] seconds = rounds.stream().mapToDouble(round -> round.ticks()*Engine.TICK_MS/1000.0).sorted().toArray();
        double sum = 0;
        for (double value : seconds) sum += value;
        var duration = new DurationSummary(sum/n, seconds[0], seconds[(int)StrictMath.ceil(n*.5)-1], seconds[(int)StrictMath.ceil(n*.9)-1], seconds[n-1]);
        return new BatchReport(rounds, teams, players, duration);
    }

    /**
     * Computes a 95% Wilson score interval (z = 1.959963984540054).
     * @param successes observed successes
     * @param trials positive number of independent trials
     * @return estimate and bounded confidence interval
     * @throws IllegalArgumentException if trials or successes are outside their domains
     */
    public static Interval wilson(int successes, int trials) {
        if (trials < 1 || successes < 0 || successes > trials) throw new IllegalArgumentException("Invalid binomial counts");
        double z = 1.959963984540054, z2 = z*z, p = (double)successes/trials, divisor = 1+z2/trials;
        double center = (p+z2/(2*trials))/divisor;
        double half = z*StrictMath.sqrt(p*(1-p)/trials+z2/(4*trials*(double)trials))/divisor;
        return new Interval(p, Math.max(0, center-half), Math.min(1, center+half));
    }

    private static int slot(PlayerId id) {
        if (id.value() < 1 || id.value() > 10) throw new IllegalArgumentException("Expected player IDs 1–10");
        return id.value()-1;
    }
    private static double ratio(double numerator, double denominator) { return denominator == 0 ? Double.NaN : numerator/denominator; }
    private static Side other(Side side) { return side == Side.T ? Side.CT : Side.T; }
}
