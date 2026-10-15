package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Roster projections: exact data only for the human club, names only for everybody else.
 * @param club viewed club
 * @param name club name
 * @param development own development, empty in public views
 * @param players players in slot order
 * @param bench registered players who are not in the lineup, exact only in own views
 */
public record RosterView(ClubId club,String name,List<Line> players,Optional<DevelopmentView> development,List<Line> bench) {
    /** One player row; hidden skill data is {@code null} in public views.
     * @param slot zero-based slot in the match order
     * @param id career identity
     * @param name display name
     * @param age age in years, only in own views
     * @param attributes exact attributes, only in own views
     * @param disposition exact disposition, only in own views
     * @param igl whether this player is the designated caller
     * @param entitled whether the player is registered and under an effective contract, i.e. may start a match
     */
    public record Line(int slot,CareerPlayerId id,String name,Integer age,Attributes attributes,Disposition disposition,boolean igl,boolean entitled) {
        /** Creates an entitled row.
         * @param slot zero-based slot, minus one on the bench
         * @param id career identity
         * @param name display name
         * @param age age in years, only in own views
         * @param attributes exact attributes, only in own views
         * @param disposition exact disposition, only in own views
         * @param igl whether this player is the caller
         */
        public Line(int slot,CareerPlayerId id,String name,Integer age,Attributes attributes,Disposition disposition,boolean igl) { this(slot,id,name,age,attributes,disposition,igl,true); }
    }
    /** Copies the rows.
     * @throws NullPointerException if input is null
     */
    public RosterView { players=List.copyOf(players);Objects.requireNonNull(club);Objects.requireNonNull(name);Objects.requireNonNull(development);bench=List.copyOf(bench); }
    /** Compatibility roster without development evidence.
     * @param club viewed club
     * @param name club name
     * @param players player rows
     * @throws NullPointerException if any required component is null
     */
    public RosterView(ClubId club,String name,List<Line> players) {this(club,name,players,Optional.empty(),List.of());}
    /** Shows the human club with exact attributes.
     * @param state official season
     * @param club the human club
     * @return full own roster
     * @throws IllegalArgumentException if the club is not the controlled club
     */
    public static RosterView own(SeasonState state,ClubId club) {
        if(!state.controlledClub().equals(Optional.of(club)))throw new IllegalArgumentException("Exact data is only shown for the own club");
        var c=state.world().club(club);var lines=new ArrayList<Line>();
        int week=state.absoluteWeek();var bench=new ArrayList<Line>();
        for(int i=0;i<5;i++) { var p=state.world().player(c.activeRoster().get(i));lines.add(new Line(i,p.id(),p.name(),p.age(),p.attributes(),p.disposition(),p.id().equals(c.designatedIgl()),entitled(state,club,p.id(),week))); }
        for(var id:c.registeredRoster())if(!c.activeRoster().contains(id)) { var p=state.world().player(id);bench.add(new Line(-1,p.id(),p.name(),p.age(),p.attributes(),p.disposition(),false,entitled(state,club,id,week))); }
        return new RosterView(club,c.name(),lines,Optional.of(DevelopmentView.of(state,club)),bench);
    }
    /** Registration plus an effective contract in the current week. */
    private static boolean entitled(SeasonState state,ClubId club,CareerPlayerId id,int week) {
        return state.world().ownerOf(id).equals(Optional.of(club))&&io.github.unofficialret3.cssim.manager.contracts.ContractService.eligible(state.contracts(),club,id,week);
    }
    /** Shows any club with names only.
     * @param state official season
     * @param club viewed club
     * @return public roster without hidden skills
     */
    public static RosterView publicView(SeasonState state,ClubId club) {
        var c=state.world().club(club);var lines=new ArrayList<Line>();
        for(int i=0;i<5;i++) { var p=state.world().player(c.activeRoster().get(i));lines.add(new Line(i,p.id(),p.name(),null,null,null,false)); }
        return new RosterView(club,c.name(),lines);
    }
}
