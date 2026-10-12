package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.training.TrainingPlan;
import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** JavaFX-free owner of the official {@link SeasonState} and of the one live series.
 * Panes hold no money, ranking or calendar rules: they call these methods and render the projections.
 * Every state change goes through {@link SeasonCoordinator}; a rejected command leaves everything untouched.
 * Not thread-safe: callers serialize access (the UI runs at most one operation at a time). */
public final class ManagerController {
    /** The live series: runtime objects that never become part of the serializable season.
     * @param prepared frozen snapshot of the official series
     * @param session engine session owned by exactly this series
     * @param mode how the series is consumed
     */
    public record ActiveSeries(PreparedMatch prepared,MatchSession session,MatchMode mode) { }
    private SeasonState state;
    private final MatchInputs content;
    private ActiveSeries active;

    /** Creates a controller around a freshly generated or restored season.
     * @param initial official season
     * @param content engine content whose format matches the season rules
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the content format or map identities conflict with the season or explicit training targets
     */
    public ManagerController(SeasonState initial,MatchInputs content) {
        Objects.requireNonNull(initial);this.content=Objects.requireNonNull(content);
        state=SeasonCoordinator.reconcileMapPool(initial,content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        if(content.setup().format().bestOf()!=initial.rules().bestOf())throw new IllegalArgumentException("Content format differs from rules");
    }
    /** Returns the official season.
     * @return current immutable state
     */
    public SeasonState state() { return state; }
    /** Returns the live series, if one was started and not yet officially completed.
     * @return active series
     */
    public Optional<ActiveSeries> active() { return Optional.ofNullable(active); }
    /** Applies one command; a rejection throws and changes nothing. */
    private void dispatch(java.util.function.LongFunction<SeasonCommand> command) { state=SeasonCoordinator.apply(state,command.apply(state.revision())); }
    /** Unique journal-wide command identity derived from the accepted command count. */
    private String id(String kind) { return "ui-"+kind+"-"+(state.commands().size()+1); }

    /** Moves planning money between pots.
     * @param requested non-negative split summing to cash
     * @throws IllegalArgumentException if the phase or split is invalid
     */
    public void reallocate(BudgetAllocation requested) { var club=human();dispatch(r->new SeasonCommand.Reallocate(id("budget"),r,club,requested)); }
    /** Accepts the open loan offer.
     * @throws IllegalArgumentException if no decision is open
     */
    public void acceptLoan() { var offer=offer();dispatch(r->new SeasonCommand.AcceptLoan(id("accept"),r,offer)); }
    /** Declines the open loan offer, which ends the career.
     * @throws IllegalArgumentException if no decision is open
     */
    public void declineLoan() { var offer=offer();dispatch(r->new SeasonCommand.DeclineLoan(id("decline"),r,offer)); }
    /** Acknowledges the tournament report and opens the next week.
     * @throws IllegalArgumentException if no report awaits acknowledgement
     */
    public void nextWeek() { dispatch(r->new SeasonCommand.NextWeek(id("week"),r)); }
    /** Fixes this week's training plan.
     * @param plan weekly plan
     * @throws IllegalArgumentException if the week or timing is invalid
     */
    public void setTraining(TrainingPlan plan) { dispatch(r->new SeasonCommand.SetTraining(id("training"),r,plan)); }
    /** Saves explicit own-player training targets before the first weekly series.
     * @param order validated weekly allocation and concrete player targets
     * @throws NullPointerException if order is null
     * @throws IllegalArgumentException if club, targets, week or timing is invalid
     */
    public void setTrainingOrder(WeeklyTrainingOrder order) { dispatch(r->new SeasonCommand.SetTrainingOrder(id("training-order"),r,order)); }
    /** Reports whether the human club can edit this week's training.
     * @return true only before freezing at a pending-match boundary
     */
    public boolean trainingEditable() {return state.controlledClub().isPresent()&&!state.trainingFrozen()&&state.phase()==SeasonPhase.MATCH_PENDING;}
    /** Projects own exact development without exposing private soft targets.
     * @return own development history
     * @throws IllegalArgumentException if the season has no controlled club
     */
    public DevelopmentView development() {return DevelopmentView.of(state,human());}
    /** Sets the slot order and caller.
     * @param order the five players in slot order
     * @param igl designated caller
     * @throws IllegalArgumentException if the lineup is invalid or a series is running
     */
    public void setLineup(List<CareerPlayerId> order,CareerPlayerId igl) { var club=human();dispatch(r->new SeasonCommand.SetLineup(id("lineup"),r,club,order,igl)); }
    /** Books developer money; rejected unless the season was created in developer mode.
     * @param cents positive amount
     * @throws IllegalArgumentException if developer mode is off
     */
    public void devGrant(long cents) { var club=human();dispatch(r->new SeasonCommand.DevGrant(id("dev"),r,club,cents)); }
    /** Returns the human club or fails. */
    private ClubId human() { return state.controlledClub().orElseThrow(()->new IllegalArgumentException("No controlled club")); }
    /** Returns the open offer id or fails. */
    private String offer() { return state.finance().debt().flatMap(DebtDecision::offer).orElseThrow(()->new IllegalArgumentException("No open loan offer")).id(); }

    /** Starts the next fixture, creating exactly one session; asking again for the same fixture returns it.
     * @param fixture fixture to start; must be the next pending fixture
     * @param mode consumption mode
     * @return the live series
     * @throws IllegalStateException if another series is already live
     * @throws IllegalArgumentException if the fixture is not the next pending one
     */
    public ActiveSeries startFixture(FixtureId fixture,MatchMode mode) {
        if(active!=null) { if(active.prepared().fixtureId().equals(fixture))return active;throw new IllegalStateException("Another series is live"); }
        var next=state.nextFixture().orElseThrow(()->new IllegalArgumentException("No pending fixture"));
        if(!next.id().equals(fixture))throw new IllegalArgumentException("Not the next fixture");
        var prepared=ManagerMatchAdapter.prepare(state.world(),state.development(),next,state.controlledClub(),content,state.revision());
        dispatch(r->new SeasonCommand.BeginMatch("begin-"+next.id().value(),r,prepared));
        active=new ActiveSeries(prepared,new MatchSession(prepared.inputs(),next.seed()),mode);return active;
    }
    /** Discards the unfinished live series and recreates it from the same snapshot and seed.
     * @return fresh live series
     * @throws IllegalStateException if no series is live
     */
    public ActiveSeries restartActive() {
        if(active==null)throw new IllegalStateException("No live series");
        active=new ActiveSeries(active.prepared(),new MatchSession(active.prepared().inputs(),active.prepared().seed()),active.mode());return active;
    }
    /** Officially completes the live series exactly once; calling again is a no-op.
     * @return state after the single official result
     * @throws IllegalStateException if the live series is not finished or was aborted
     */
    public SeasonState complete() {
        if(active==null)return state;
        var engine=active.session().engine();
        if(!engine.isFinished()||engine.isAborted()||active.session().replaying())throw new IllegalStateException("The live series has no official result");
        state=MatchCompletion.apply(state,active.prepared(),ManagerMatchAdapter.complete(active.prepared(),active.session()));active=null;return state;
    }
    /** Reports whether the next fixture involves the human club.
     * @return true if the player takes part in the next series
     */
    public boolean humanPlaysNext() {
        return state.nextFixture().map(f->state.controlledClub().filter(c->f.clubA().equals(Optional.of(c))||f.clubB().equals(Optional.of(c))).isPresent()).orElse(false);
    }
    /** Plays every pending series without the human club, instantly and headless, until the human club is due or the tournament ends.
     * @return number of official series completed
     * @throws IllegalStateException if a series is live or aborts
     */
    public int playBackground() {
        if(active!=null)throw new IllegalStateException("A series is live");
        int played=0;
        while(state.phase()==SeasonPhase.MATCH_PENDING&&!humanPlaysNext()) {
            var series=startFixture(state.nextFixture().orElseThrow().id(),MatchMode.INSTANT);
            for(int calls=0;!series.session().engine().isFinished();calls++) { series.session().advance(1000,true);if(calls>series.prepared().inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalStateException("Series execution guard"); }
            complete();played++;
        }
        return played;
    }
    /** Projects the Office of the human club.
     * @return office view
     */
    public OfficeView office() { return OfficeView.of(state,human()); }
    /** Projects the human roster with exact attributes.
     * @return own roster
     */
    public RosterView roster() { return RosterView.own(state,human()); }
    /** Builds the report of a finished tournament for the human club.
     * @param tournament finished tournament
     * @return report
     */
    public TournamentReport report(TournamentId tournament) { return TournamentReport.from(state,tournament,human()); }
    /** Summarizes the season to date.
     * @return season summary
     */
    public SeasonSummary summary() { return SeasonSummary.of(state); }
}
