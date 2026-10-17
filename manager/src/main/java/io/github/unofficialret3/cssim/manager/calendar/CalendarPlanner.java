package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.data.WorldRules;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import java.util.*;
/** Deterministic season calendar of the large world, derived only from the rules and the season index.
 * <p>Weeks 1 to 3 are the transfer break, then 20 tournament weeks, then the three-week Major. In every tournament week one tier rests (rotating) and each other tier hosts a standard
 * tournament in its block, so at most four tournaments run per week. Every fourth tournament week is an S-tier big tournament (alternately 16 and 24 teams) that replaces the standard events of S and Tier 1.
 * In the two weeks after each such S week, a big tournament of a lower tier (Tier 1 to Tier 4, taking turns) replaces the standard events of that tier and the tier above it, so teams below S get chances to climb;
 * every fourth tournament week has only standard events.</p> */
public final class CalendarPlanner {
    /** Statics only. */
    private CalendarPlanner() { }
    /** Plans all tournaments of a season in calendar order (week, then block, then tier).
     * @param rules world rules
     * @param seasonIndex one-based season; it shifts which tier rests in which week
     * @return the calendar; the Major is last
     * @throws NullPointerException if rules is null
     * @throws IllegalArgumentException if the season is below one
     */
    public static List<ScheduledTournament> plan(WorldRules rules,int seasonIndex) {
        if(seasonIndex<1)throw new IllegalArgumentException("Season must be positive");
        var out=new ArrayList<ScheduledTournament>();int lower=0;
        for(int i=0;i<rules.tournamentWeeks();i++) {
            int week=rules.firstTournamentWeek()+i;int rest=(i+seasonIndex-1)%rules.tiers();
            var replaced=new TreeSet<Integer>();ScheduledTournament big=null;
            if(i%4==3) {
                big=new ScheduledTournament(week,(i/4)%2==0?Kind.BIG16:Kind.BIG24,0,rules.tierBlocks().get(0));replaced.add(0);replaced.add(1);
            } else if(i%4!=0) {
                int tier=1+lower%(rules.tiers()-1);
                big=new ScheduledTournament(week,(lower/(rules.tiers()-1))%2==0?Kind.BIG16:Kind.BIG24,tier,rules.tierBlocks().get(tier));replaced.add(tier);replaced.add(tier-1);lower++;
            }
            var week_=new ArrayList<ScheduledTournament>();
            for(int tier=0;tier<rules.tiers();tier++)if(tier!=rest&&!replaced.contains(tier))week_.add(new ScheduledTournament(week,Kind.STANDARD,tier,rules.tierBlocks().get(tier)));
            if(big!=null)week_.add(big);
            week_.sort(Comparator.comparingInt(ScheduledTournament::block).thenComparingInt(ScheduledTournament::tier));
            if(week_.size()>rules.maxTournamentsPerWeek())throw new IllegalStateException("Too many tournaments in week "+week);
            out.addAll(week_);
        }
        out.add(new ScheduledTournament(rules.firstTournamentWeek()+rules.tournamentWeeks(),Kind.MAJOR,-1,0));
        return List.copyOf(out);
    }
    /** Filters the tournaments that start in one week.
     * @param calendar a season calendar
     * @param week calendar week
     * @return the tournaments starting in that week in calendar order (block, tier)
     */
    public static List<ScheduledTournament> startingIn(List<ScheduledTournament> calendar,int week) { return calendar.stream().filter(t->t.week()==week).toList(); }
}
