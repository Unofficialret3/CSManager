package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.calendar.Tiers;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** The calendar as one club sees it: every tournament of the season so far with its status, whether the club takes part, and the invitations it can still decline.
 * @param club viewed club
 * @param rank current ranking position, 1 = best
 * @param tier current tier, 0 = S; tiers follow the ranking
 * @param rows all tournaments in calendar order
 * @param invitations tournaments starting next week that the club is invited to and may decline
 */
public record CalendarView(ClubId club,int rank,int tier,List<Row> rows,List<Invitation> invitations) {
    /** One tournament.
     * @param id tournament identity
     * @param title readable title
     * @param week first week
     * @param block calendar block, 0 = A (weekend)
     * @param status {@code upcoming}, {@code running} or {@code finished}
     * @param takesPart whether the viewed club is in the field
     * @param champion champion name once decided
     */
    public record Row(TournamentId id,String title,int week,int block,String status,boolean takesPart,Optional<String> champion) { }
    /** An open invitation.
     * @param tournament tournament
     * @param title readable title
     * @param week start week
     * @param block calendar block
     * @param seed seed in the announced field
     */
    public record Invitation(TournamentId tournament,String title,int week,int block,int seed) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public CalendarView { rows=List.copyOf(rows);invitations=List.copyOf(invitations);Objects.requireNonNull(club); }
    /** Projects the calendar of a club.
     * @param state official season of the large world
     * @param club viewed club
     * @return calendar view
     * @throws IllegalArgumentException if the club is unknown
     */
    public static CalendarView of(SeasonState state,ClubId club) {
        state.world().club(club);var rows=new ArrayList<Row>();var invitations=new ArrayList<Invitation>();
        var order=state.ranking().ordered();int rank=1;for(var e:order) { if(e.club().equals(club))break;rank++; }
        int tier=state.rules().world().map(w->Tiers.tierOf(state.ranking(),w,club)).orElse(0);
        for(var t:state.tournaments()) {
            var v=TournamentView.of(state,t.id());boolean mine=t.seeding().contains(club);
            rows.add(new Row(t.id(),v.title(),t.week(),t.block(),v.status(),mine,v.champion()));
            if(mine&&t.week()==state.week()+1&&t.fixtures().stream().noneMatch(f->f.winner().isPresent())&&state.controlledClub().equals(Optional.of(club)))invitations.add(new Invitation(t.id(),v.title(),t.week(),t.block(),t.seeding().indexOf(club)+1));
        }
        return new CalendarView(club,rank,tier,rows,invitations);
    }
}
