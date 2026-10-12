package io.github.unofficialret3.cssim.manager.view;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** Read-only own-club development projection; internal soft targets and foreign evidence are excluded.
 * @param club authorized controlled club
 * @param mapIds knowledge identities in content order
 * @param players current own players with season-start values
 * @param weeks completed weekly explanations in ascending order
 * @param mapMatchEffectActive whether knowledge affects inference and utility target selection
 */
public record DevelopmentView(ClubId club,List<String> mapIds,List<Player> players,List<Week> weeks,boolean mapMatchEffectActive) {
    /** Copies the immutable projection.
     * @throws NullPointerException if any required component or element is null
     */
    public DevelopmentView { Objects.requireNonNull(club);mapIds=List.copyOf(mapIds);players=List.copyOf(players);weeks=List.copyOf(weeks); }

    /** Visible exact player values without private development targets.
     * @param attributes match attributes
     * @param disposition player preferences
     * @param mapKnowledge knowledge in the view's map order
     * @param load manager training load
     * @param morale manager training morale
     */
    public record Values(Attributes attributes,Disposition disposition,List<Double> mapKnowledge,double load,double morale) {
        /** Copies visible values.
         * @throws NullPointerException if required values or elements are null
         * @throws IllegalArgumentException if knowledge, load or morale is non-finite or outside [0,100]
         */
        public Values { Objects.requireNonNull(attributes);Objects.requireNonNull(disposition);mapKnowledge=List.copyOf(mapKnowledge);
            for(double x:mapKnowledge)bounded(x);bounded(load);bounded(morale); }
    }
    /** Current and season-start values for an own player.
     * @param player stable career identity
     * @param name display name
     * @param seasonBefore first reported before-values, or current values before settlement
     * @param current latest official values
     */
    public record Player(CareerPlayerId player,String name,Values seasonBefore,Values current) { }
    /** Completed week and its own-player evidence.
     * @param absoluteWeek career week
     * @param seasonIndex one-based four-week prototype season
     * @param weekInSeason local week
     * @param players own rows in stable career-ID order
     */
    public record Week(int absoluteWeek,int seasonIndex,int weekInSeason,List<PlayerWeek> players) {
        /** Copies rows.
         * @throws NullPointerException if rows or an element is null
         */
        public Week { players=List.copyOf(players); }
    }
    /** Exact before/after with training, practice and decline separated.
     * @param player career identity
     * @param name display name
     * @param before visible week-start values
     * @param after visible settled values
     * @param allocation frozen club-wide slots
     * @param targets only this player's chosen concrete targets
     * @param attributes all ten raw attribute changes
     * @param seriesPlayed official practice count
     * @param wins official wins
     * @param losses official losses
     * @param attributeZeroProgress whether all raw attribute gains are zero
     * @param dispositionZeroProgress whether booked disposition coaching made no progress
     */
    public record PlayerWeek(CareerPlayerId player,String name,Values before,Values after,TrainingPlan allocation,
                             List<TrainingTarget> targets,List<AttributeChange> attributes,int seriesPlayed,int wins,int losses,
                             boolean attributeZeroProgress,boolean dispositionZeroProgress) {
        /** Copies evidence lists.
         * @throws NullPointerException if a list or list element is null
         */
        public PlayerWeek { targets=List.copyOf(targets);attributes=List.copyOf(attributes); }
    }
    /** Projects exact development only for the controlled club; headless seasons have no authorized club.
     * @param state official immutable season
     * @param club requested controlled club
     * @return own-club development with no private soft targets
     * @throws NullPointerException if state or club is null
     * @throws IllegalArgumentException if club is foreign or the season is headless
     */
    public static DevelopmentView of(SeasonState state,ClubId club) {
        Objects.requireNonNull(state);Objects.requireNonNull(club);
        if(!state.controlledClub().equals(Optional.of(club)))throw new IllegalArgumentException("Exact development is only shown for the own club");
        var ids=state.world().club(club).activeRoster().stream().sorted().toList();var weeks=new ArrayList<Week>();
        for(var report:state.development().reports()) {
            var rows=new ArrayList<PlayerWeek>();
            for(var p:report.players())if(ids.contains(p.player()))rows.add(new PlayerWeek(p.player(),p.after().name(),
                values(p.before(),p.developmentBefore()),values(p.after(),p.developmentAfter()),p.order().allocation(),
                p.order().targets().stream().filter(t->t.player().equals(p.player())).toList(),p.attributes(),p.seriesPlayed(),p.wins(),p.losses(),p.attributeZeroProgress(),p.dispositionZeroProgress()));
            weeks.add(new Week(report.absoluteWeek(),(report.absoluteWeek()-1)/4+1,(report.absoluteWeek()-1)%4+1,rows));
        }
        var players=new ArrayList<Player>();
        for(var id:ids) {var p=state.world().player(id);var current=values(p,state.development().player(id));
            var first=weeks.stream().flatMap(w->w.players().stream()).filter(row->row.player().equals(id)).findFirst().map(PlayerWeek::before).orElse(current);
            players.add(new Player(id,p.name(),first,current));}
        return new DevelopmentView(club,state.mapIds(),players,weeks,true);
    }
    /** Internal conversion deliberately drops soft targets and career-internal references. */
    private static Values values(CareerPlayer player,PlayerDevelopment development) { return new Values(player.attributes(),player.disposition(),development.mapKnowledge(),development.load(),development.morale()); }
    /** Internal bounds protect display projections from invalid numerical values. */
    private static void bounded(double x) {if(!Double.isFinite(x)||x<0||x>100)throw new IllegalArgumentException("Development value outside [0,100]");}
}
