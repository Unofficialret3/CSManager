package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.management.ManagementState;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.training.TrainingPlan;
import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import io.github.unofficialret3.cssim.manager.view.*;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.persistence.SqliteCareerStore;
import java.util.*;

/** JavaFX-free owner of the official {@link CareerState} (current season, contracts, market) and of the one live series.
 * Panes hold no money, ranking or calendar rules: they call these methods and render the projections.
 * Every state change goes through {@link CareerCoordinator}; a rejected command leaves everything untouched.
 * Market actions are exactly the career commands; the UI books nothing on its own.
 * Not thread-safe: callers serialize access (the UI runs at most one operation at a time). */
public final class ManagerController {
    /** The live series: runtime objects that never become part of the serializable season.
     * @param prepared frozen snapshot of the official series
     * @param session engine session owned by exactly this series
     * @param mode how the series is consumed
     */
    public record ActiveSeries(PreparedMatch prepared,MatchSession session,MatchMode mode) { }
    private CareerState career;
    private final MatchInputs content;
    private ActiveSeries active;
    private SqliteCareerStore store;
    private SqliteCareerStore.CareerId careerId;
    private String saveError;
    private ParallelSeries background;

    /** Creates a controller around a freshly generated or restored season.
     * @param initial official season
     * @param content engine content whose format matches the season rules
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the content format or map identities conflict with the season or explicit training targets
     */
    public ManagerController(SeasonState initial,MatchInputs content) { this(new CareerState(Objects.requireNonNull(initial),List.of(),List.of()),content); }
    /** Creates a controller around a career, e.g. one that already finished seasons.
     * @param initial official career
     * @param content engine content whose format matches the season rules
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the content format or map identities conflict with the season or explicit training targets
     */
    public ManagerController(CareerState initial,MatchInputs content) {
        Objects.requireNonNull(initial);this.content=Objects.requireNonNull(content);
        var season=SeasonCoordinator.reconcileMapPool(initial.season(),content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        career=season==initial.season()?initial:initial.withSeasonInPlace(season);
        if(content.setup().format().bestOf()!=initial.season().rules().bestOf())throw new IllegalArgumentException("Content format differs from rules");
    }
    /** Publishes an accepted state and saves it if a savegame is attached and no series is running. A failed save is reported, never hidden, and never undoes the state. */
    private void commit(CareerState next) { career=next;autosave(); }
    private void autosave() {
        if(store==null||career.season().activeMatch().isPresent())return;
        try { store.save(careerId,career);saveError=null; } catch(RuntimeException failure) { saveError=String.valueOf(failure.getMessage()); }
    }
    /** Attaches a savegame; the current state is saved at once and every later accepted revision at a stable boundary.
     * @param store open savegame store
     * @param id career registered in that store
     * @throws NullPointerException if an argument is null
     */
    public void attachSavegame(SqliteCareerStore store,SqliteCareerStore.CareerId id) { this.store=Objects.requireNonNull(store);this.careerId=Objects.requireNonNull(id);autosave(); }
    /** Opens a stored career with its savegame attached.
     * @param store open savegame store
     * @param id stored career
     * @param content engine content; it must match the content the career was created with
     * @return controller at the stored state; nothing is written by loading
     * @throws IllegalStateException if the career is unknown, damaged or was played with other content
     */
    public static ManagerController fromSavegame(SqliteCareerStore store,SqliteCareerStore.CareerId id,MatchInputs content) {
        var controller=new ManagerController(store.load(id,content),content);controller.store=store;controller.careerId=id;return controller;
    }
    /** Reports whether a savegame is attached.
     * @return true if accepted revisions are saved
     */
    public boolean savegameAttached() { return store!=null; }
    /** Reports the last failed save, if the most recent attempt failed.
     * @return error text, empty when saving works or no savegame is attached
     */
    public Optional<String> saveError() { return Optional.ofNullable(saveError); }
    /** Saves the current state now.
     * @return true if it is stored, false if no savegame is attached, a series is running or the save failed (see {@link #saveError()})
     */
    public boolean saveNow() { if(store==null||career.season().activeMatch().isPresent())return false;autosave();return saveError==null; }
    /** Returns the official season.
     * @return current immutable state
     */
    public SeasonState state() { return career.season(); }
    /** Returns the whole career, including contracts, market and archive.
     * @return current immutable career
     */
    public CareerState career() { return career; }
    /** Returns the live series, if one was started and not yet officially completed.
     * @return active series
     */
    public Optional<ActiveSeries> active() { return Optional.ofNullable(active); }
    /** Applies one command; a rejection throws and changes nothing. */
    private void dispatch(java.util.function.LongFunction<SeasonCommand> command) { var c=command.apply(career.revision());commit(CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-"+c.id(),c.revision(),c))); }
    /** Applies one career command; a rejection throws and changes nothing. */
    private void apply(java.util.function.LongFunction<CareerCommand> command) { commit(CareerCoordinator.apply(career,command.apply(career.revision()))); }
    /** Unique career-wide identity for market commands, from the number of journaled career commands. */
    private final Map<String,Object> memo=new HashMap<>();
    private CareerState memoFor;
    /** Computes a view once per career state: every page asks for the same projections, and a state never changes after it was built. */
    @SuppressWarnings("unchecked") private <T> T memo(String key,java.util.function.Supplier<T> build) {
        if(memoFor!=career) { memo.clear();memoFor=career; }
        return (T)memo.computeIfAbsent(key,k->build.get());
    }
    private String cid(String kind) { return "ui-"+kind+"-"+(career.commands().size()+1)+"-r"+career.revision(); }
    /** Unique journal-wide command identity derived from the accepted command count. */
    private String id(String kind) { return "ui-"+kind+"-"+(state().commands().size()+1); }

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
    public void nextWeek() {
        if(state().phase()==SeasonPhase.TOURNAMENT_REPORT) { var next=AiRosterPlanner.round(career);commit(state().rules().largeWorld()?AiRosterPlanner.settle(next):next); }
        dispatch(r->new SeasonCommand.NextWeek(id("week"),r));
    }
    /** Declines an invitation of the human club to a tournament that starts next week; the next club of the same tier takes the place.
     * @param tournament tournament of an open invitation
     * @throws IllegalArgumentException if there is no such invitation or it can no longer be declined
     */
    public void declineInvitation(TournamentId tournament) { var club=human();dispatch(r->new SeasonCommand.DeclineInvitation(id("decline-invite"),r,club,tournament)); }
    /** Pays for the next scouting level.
     * @throws IllegalArgumentException if scouting is unavailable, at its highest level or unaffordable
     */
    public void upgradeScouting() { apply(r->new CareerCommand.UpgradeScouting(cid("scout-up"),r)); }
    /** Orders scouting of a player.
     * @param player player to scout
     * @throws IllegalArgumentException if the order is not allowed
     */
    public void orderScouting(CareerPlayerId player) { apply(r->new CareerCommand.OrderScouting(cid("scout"),r,player)); }
    /** Cancels a running scouting order.
     * @param player scouted player
     * @throws IllegalArgumentException if no such order runs
     */
    public void cancelScouting(CareerPlayerId player) { apply(r->new CareerCommand.CancelScouting(cid("scout-cancel"),r,player)); }
    /** Pays for the next headquarters level.
     * @throws IllegalArgumentException if headquarters are unavailable, at their highest level or unaffordable
     */
    public void upgradeHq() { apply(r->new CareerCommand.UpgradeHq(cid("hq-up"),r)); }
    /** Projects the headquarters.
     * @return headquarters view
     */
    public HqView hq() { return memo("hq",()->HqView.of(career)); }
    /** Projects the scouting department.
     * @return scouting view
     */
    public ScoutingView scouting() { return memo("scouting",()->ScoutingView.of(career)); }
    /** Reports on the club the human club plays next.
     * @return report, empty if no series with a known opponent is due
     */
    public java.util.Optional<OpponentReportView> opponentReport() { var club=human();return memo("opponent",()->OpponentReportView.next(career).map(o->OpponentReportView.of(career,club,o))); }
    /** Projects the board's goals for the running season.
     * @return goals view
     * @throws IllegalArgumentException if the season has no controlled club
     */
    public BoardGoalsView boardGoals() { return memo("board",()->BoardGoalsView.of(career,human())); }
    /** Projects what the human club knows about a player.
     * @param player any career of the world
     * @return profile with matches, statistics, potential and titles
     */
    /** Potential overall range of a player as the own club knows him; narrows with scouting.
     * @param player any career of the world
     * @return {low, high} in skill points
     */
    public double[] potential(CareerPlayerId player) { return memo("potential-"+player.value(),()->PlayerProfileView.potential(career,player)); }
    public PlayerProfileView profile(CareerPlayerId player) { return memo("profile-"+player.value(),()->PlayerProfileView.of(career,player)); }
    /** Builds the match report of a finished series.
     * @param fixture finished series
     * @return report with scoreboard and, if kept, the veto
     */
    public SeriesReportView seriesReport(io.github.unofficialret3.cssim.manager.tournament.FixtureId fixture) { return memo("series-"+fixture.value(),()->SeriesReportView.of(career,fixture)); }
    /** Projects the inbox of the human club.
     * @return inbox view
     * @throws IllegalArgumentException if the season has no controlled club
     */
    public InboxView inbox() { return memo("inbox",()->InboxView.of(career,human())); }
    /** Projects the season calendar and open invitations of the human club.
     * @return calendar view
     * @throws IllegalArgumentException if the season has no controlled club
     */
    public CalendarView calendar() { return memo("calendar",()->CalendarView.of(state(),human())); }
    /** Projects one tournament for display.
     * @param tournament tournament identity
     * @return view with field, tables and series
     * @throws IllegalArgumentException if the tournament is unknown
     */
    public TournamentView tournament(TournamentId tournament) { return TournamentView.of(state(),tournament); }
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
    public boolean trainingEditable() {return state().controlledClub().isPresent()&&!state().trainingFrozen()&&state().phase()==SeasonPhase.MATCH_PENDING;}
    /** Projects own exact development without exposing private soft targets.
     * @return own development history
     * @throws IllegalArgumentException if the season has no controlled club
     */
    public DevelopmentView development() { return memo("development",()->DevelopmentView.of(state(),human())); }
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
    private ClubId human() { return state().controlledClub().orElseThrow(()->new IllegalArgumentException("No controlled club")); }
    /** Returns the open offer id or fails. */
    private String offer() { return state().finance().debt().flatMap(DebtDecision::offer).orElseThrow(()->new IllegalArgumentException("No open loan offer")).id(); }

    /** Starts the next fixture, creating exactly one session; asking again for the same fixture returns it.
     * @param fixture fixture to start; must be the next pending fixture
     * @param mode consumption mode
     * @return the live series
     * @throws IllegalStateException if another series is already live
     * @throws IllegalArgumentException if the fixture is not the next pending one
     */
    public ActiveSeries startFixture(FixtureId fixture,MatchMode mode) {
        if(active!=null) { if(active.prepared().fixtureId().equals(fixture))return active;throw new IllegalStateException("Another series is live"); }
        var next=state().nextFixture().orElseThrow(()->new IllegalArgumentException("No pending fixture"));
        if(!next.id().equals(fixture))throw new IllegalArgumentException("Not the next fixture");
        var prepared=ManagerMatchAdapter.prepare(state().world(),state().development(),next,state().controlledClub(),content,state().revision());
        dispatch(r->new SeasonCommand.BeginMatch("begin-"+next.id().value(),r,prepared));
        active=new ActiveSeries(prepared,withPolicy(new MatchSession(prepared.inputs(),next.seed())),mode);return active;
    }
    /** Gives a new live session the human club's own veto rule. */
    private MatchSession withPolicy(MatchSession session) {
        var prefs=career.management().veto();
        if(prefs!=null)session.setVetoPolicy(step-> {
            var list=step.action().name().contains("BAN")?prefs.bans():step.action().name().contains("PICK")?prefs.picks():List.<String>of();
            return list.stream().filter(m->step.remainingPool().stream().anyMatch(x->x.value().equals(m))).findFirst().flatMap(m->step.remainingPool().stream().filter(x->x.value().equals(m)).findFirst());
        });
        return session;
    }
    /** The human club's automatic veto preferences.
     * @return preferences, empty lists if none are set
     */
    public ManagementState.VetoPreferences vetoPreferences() { var v=career.management().veto();return v==null?new ManagementState.VetoPreferences(List.of(),List.of()):v; }
    /** Saves how the human club's automatic veto behaves: maps to ban and maps to pick, each in priority order.
     * @param bans maps to ban whenever possible
     * @param picks maps to pick whenever possible
     * @throws IllegalArgumentException if a map is unknown, repeated or in both lists
     */
    public void setVetoPreferences(List<String> bans,List<String> picks) { apply(r->new CareerCommand.SetVetoPreferences(cid("veto"),r,bans,picks)); }
    /** The maps of the current pool in content order.
     * @return map ids
     */
    public List<String> mapPool() { return state().mapIds(); }
    /** Discards the unfinished live series and recreates it from the same snapshot and seed.
     * @return fresh live series
     * @throws IllegalStateException if no series is live
     */
    public ActiveSeries restartActive() {
        if(active==null)throw new IllegalStateException("No live series");
        active=new ActiveSeries(active.prepared(),withPolicy(new MatchSession(active.prepared().inputs(),active.prepared().seed())),active.mode());return active;
    }
    /** Officially completes the live series exactly once; calling again is a no-op.
     * @return state after the single official result
     * @throws IllegalStateException if the live series is not finished or was aborted
     */
    public SeasonState complete() {
        if(active==null)return state();
        var engine=active.session().engine();
        if(!engine.isFinished()||engine.isAborted()||active.session().replaying())throw new IllegalStateException("The live series has no official result");
        var finished=ManagerMatchAdapter.complete(active.prepared(),active.session());var fixture=finished.fixtureId().value();
        // Series nobody steered keep only a marker in the large world: snapshot and seed reproduce them, and a season holds about 1,800.
        var prepared=active.prepared();
        var result=state().rules().largeWorld()&&state().controlledClub().filter(c->c.equals(prepared.clubA())||c.equals(prepared.clubB())).isEmpty()?finished.compact():finished;
        commit(CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-finish-"+fixture,career.revision(),new SeasonCommand.FinishMatch("finish-"+fixture,career.season().revision(),result))));active=null;return state();
    }
    /** Reports whether the next fixture involves the human club.
     * @return true if the player takes part in the next series
     */
    public boolean humanPlaysNext() {
        return state().nextFixture().map(f->state().controlledClub().filter(c->f.clubA().equals(Optional.of(c))||f.clubB().equals(Optional.of(c))).isPresent()).orElse(false);
    }
    /** Plays every pending series without the human club, instantly and headless, until the human club is due or the tournament ends.
     * @return number of official series completed
     * @throws IllegalStateException if a series is live or aborts
     */
    public int playBackground() { return playBackground(n->{ },()->false); }
    /** Plays the series without the human club on several threads and reports progress; the career is exactly the one a sequential run would produce.
     * Ready series are simulated ahead on a pool, the career still takes them one by one in the canonical order ({@link ParallelSeries}).
     * Cancelling stops after the series that is being recorded; everything recorded so far stays official and the rest can be played later.
     * @param progress receives the number of series completed so far, after each one
     * @param cancelled polled before each series; true stops the run
     * @return number of official series completed
     * @throws IllegalStateException if a series is live or a simulation fails
     */
    public int playBackground(java.util.function.IntConsumer progress,java.util.function.BooleanSupplier cancelled) {
        if(active!=null)throw new IllegalStateException("A series is live");
        int played=0;var pool=background();
        try {
            while(state().phase()==SeasonPhase.MATCH_PENDING&&!humanPlaysNext()&&!cancelled.getAsBoolean()) {
                pool.prefetch(state(),content);
                var next=state().nextFixture().orElseThrow();
                var prepared=ManagerMatchAdapter.prepare(state().world(),state().development(),next,state().controlledClub(),content,state().revision());
                dispatch(r->new SeasonCommand.BeginMatch("begin-"+next.id().value(),r,prepared));
                var finished=pool.play(prepared);
                var result=state().rules().largeWorld()?finished.compact():finished;
                var fixture=result.fixtureId().value();
                commit(CareerCoordinator.apply(career,new CareerCommand.ApplySeason("c-finish-"+fixture,career.revision(),new SeasonCommand.FinishMatch("finish-"+fixture,career.season().revision(),result))));
                progress.accept(++played);
            }
        } finally { pool.cancelPending(); }
        return played;
    }
    /** The simulation pool of background series, created on first use with one thread fewer than the machine has cores (at least one, at most eight). */
    private ParallelSeries background() {
        if(background==null)background=new ParallelSeries(CareerRunner.engine(),Math.max(1,Math.min(8,Integer.getInteger("cssim.threads",Math.max(2,Math.min(4,Runtime.getRuntime().availableProcessors()/2))))));
        return background;
    }
    /** Stops the simulation threads; call when the window closes. */
    public void close() { if(background!=null) { background.close();background=null; } }
    /** Projects the own contracts, warnings and the roster repair guide.
     * @return contract view of the human club
     */
    public ContractView contracts() { return memo("contracts",()->ContractView.of(career,human())); }
    /** The weekly wage a player asks from the human club: his skill, raised by his titles and lowered or raised by the rank of the human club.
     * @param player any career of the world
     * @return cents per week
     * @throws IllegalArgumentException if the player is unknown or there is no controlled club
     */
    public long askingWage(CareerPlayerId player) { return OfferService.minimumWeeklyCents(career,state().world().player(player),human()); }
    /** Projects the market as the human club sees it.
     * @return market view with estimates only for strangers
     */
    public TransferView market() { return memo("market",()->TransferView.of(career,human())); }
    /** Builds an offer for the current boundary, with the revision it is submitted at. */
    private ContractOffer offerFor(CareerPlayerId player,long weekly,int weeks,Optional<ClubId> seller,long fee) {
        int now=state().absoluteWeek();
        return new ContractOffer(cid("offer"),human(),player,weekly,weeks,seller,fee,now,now+career.transfers().rules().offerValidityWeeks(),career.revision());
    }
    /** The fee below which an AI club does not even answer an offer for one of its players.
     * @param seller selling club
     * @param player its registered player
     * @return fee in cents
     */
    public long askingFee(ClubId seller,CareerPlayerId player) { return AiRosterPlanner.askingFee(career,seller,player); }
    /** Why an AI club would ignore an offer, if it would.
     * @param seller selling club
     * @param player its registered player
     * @param feeCents offered fee
     * @return reason, empty if the club would agree
     */
    public Optional<String> sellerRefusal(ClubId seller,CareerPlayerId player,long feeCents) { return AiRosterPlanner.refusalReason(career,seller,player,feeCents); }
    /** Offers a free agent a contract, or the own player a renewal; it becomes a contract only when resolved.
     * @param player free agent or own player
     * @param weeklyCents wage per week in cents
     * @param weeks contract length
     * @return the stored offer
     * @throws IllegalArgumentException if a market rule, the reserve or the boundary rejects it; nothing changes
     */
    public ContractOffer offer(CareerPlayerId player,long weeklyCents,int weeks) {
        var offer=offerFor(player,weeklyCents,weeks,Optional.empty(),0);apply(r->new CareerCommand.SubmitOffer(cid("submit"),r,offer));return offer;
    }
    /** Proposes buying a player from another club; fee, ownership and contracts change only after both consents and the final commit.
     * @param player player of another club
     * @param seller current employer
     * @param feeCents transfer fee in cents
     * @param weeklyCents wage per week
     * @param weeks contract length
     * @return the stored offer
     * @throws IllegalArgumentException if it is not the transfer window or a rule rejects it
     */
    public ContractOffer offerTransfer(CareerPlayerId player,ClubId seller,long feeCents,long weeklyCents,int weeks) {
        var offer=offerFor(player,weeklyCents,weeks,Optional.of(seller),feeCents);apply(r->new CareerCommand.SubmitOffer(cid("submit"),r,offer));return offer;
    }
    /** Withdraws an open offer.
     * @param offerId open offer
     * @throws IllegalArgumentException if it is not open
     */
    public void withdrawOffer(String offerId) { apply(r->new CareerCommand.WithdrawOffer(cid("withdraw"),r,offerId)); }
    /** Decides all open free-agent offers now, once; pressing again changes nothing.
     * @throws IllegalArgumentException if the market is closed
     */
    public void resolveOffers() { apply(r->new CareerCommand.ResolveOffers(cid("resolve"),r)); }
    /** Chooses the active five and the caller from registered players, e.g. after a signing or an expiry.
     * @param order five registered players in slot order
     * @param igl caller
     * @throws IllegalArgumentException if a rule or the boundary rejects it
     */
    public void setActiveRoster(List<CareerPlayerId> order,CareerPlayerId igl) { var club=human();apply(r->new CareerCommand.SetActiveRoster(cid("roster"),r,club,order,igl)); }
    /** The human selling club agrees to a sale of its own player.
     * @param offerId open club transfer whose seller is the human club
     * @throws IllegalArgumentException if the human club is not the seller
     */
    public void acceptSale(String offerId) {
        if(career.transfers().find(offerId).flatMap(ContractOffer::seller).filter(human()::equals).isEmpty())throw new IllegalArgumentException("Only the selling club can accept the sale");
        apply(r->new CareerCommand.AcceptSale(cid("sale"),r,offerId));
    }
    /** The player agrees to the terms of an offer in which the human club is buyer or seller.
     * @param offerId open club transfer
     * @throws IllegalArgumentException if the human club is not involved
     */
    public void acceptPlayerTerms(String offerId) {
        var o=career.transfers().find(offerId).orElseThrow(()->new IllegalArgumentException("No such open offer"));
        if(!o.buyer().equals(human())&&!o.seller().filter(human()::equals).isPresent())throw new IllegalArgumentException("The human club is not involved");
        apply(r->new CareerCommand.AcceptPlayerTerms(cid("terms"),r,offerId));
    }
    /** Lets AI selling clubs answer open transfers, then reports nothing: the consent state is in the market view.
     * @throws IllegalArgumentException if the market is closed
     */
    public void askClubs() { commit(AiRosterPlanner.answerTransfers(career)); }
    /** Commits a transfer with both consents, atomically; completing it twice changes nothing more.
     * @param offerId club transfer
     * @throws IllegalArgumentException if a consent is missing or any rule fails; nothing changes
     */
    public void completeTransfer(String offerId) { apply(r->new CareerCommand.CompleteTransfer(cid("complete"),r,offerId)); }
    /** What releasing a player of the human club would cost now.
     * @param player registered player
     * @return severance in cents, 0 if free
     */
    public long severanceFor(CareerPlayerId player) { return io.github.unofficialret3.cssim.manager.transfer.ClubLifecycle.severance(career.season().contracts(),human(),player,state().absoluteWeek()); }
    /** The clubs that would buy one of the human club's players now.
     * @param player registered player
     * @return bids, best-ranked club first; empty outside the transfer window
     */
    public List<io.github.unofficialret3.cssim.manager.transfer.SaleService.Bid> saleBids(CareerPlayerId player) { return io.github.unofficialret3.cssim.manager.transfer.SaleService.bids(career,player); }
    /** Sells a player to one of the clubs that bid: the offer, both consents and the transfer happen together, or nothing changes.
     * @param player registered player of the human club; he must not be in the lineup
     * @param bid the chosen bid
     * @throws IllegalArgumentException if the window is closed, the player is in the lineup or a rule refuses; an offer left over is withdrawn
     */
    public void sellPlayer(CareerPlayerId player,io.github.unofficialret3.cssim.manager.transfer.SaleService.Bid bid) {
        var club=human();var world=state().world();
        if(world.club(club).activeRoster().contains(player))throw new IllegalArgumentException("Put him on the bench first: a player in the lineup cannot be sold until the slot is filled (Squad page, Swap…)");
        int now=state().absoluteWeek();var offer=new ContractOffer(cid("sale-offer"),bid.buyer(),player,bid.weeklyCents(),bid.weeks(),Optional.of(club),bid.feeCents(),now,now+career.transfers().rules().offerValidityWeeks(),career.revision());
        apply(r->new CareerCommand.SubmitOffer(cid("sale-submit"),r,offer));
        try {
            apply(r->new CareerCommand.AcceptSale(cid("sale-accept"),r,offer.id()));
            apply(r->new CareerCommand.AcceptPlayerTerms(cid("sale-terms"),r,offer.id()));
            apply(r->new CareerCommand.CompleteTransfer(cid("sale-done"),r,offer.id()));
        } catch(RuntimeException failure) {
            try { apply(r->new CareerCommand.WithdrawOffer(cid("sale-withdraw"),r,offer.id())); } catch(RuntimeException ignored) { }
            throw failure;
        }
    }
    /** Releases a player of the human club; the severance is paid at once and his slot stays a repair place if he was in the lineup.
     * @param player registered player
     * @throws IllegalArgumentException if he is not registered or the severance cannot be paid
     */
    public void releasePlayer(CareerPlayerId player) { var club=human();apply(r->new CareerCommand.ReleasePlayer(cid("release-player"),r,club,player)); }
    /** Hires a catalog coach for the human club.
     * @param coachId candidate
     * @param weeklyCents wage per week
     * @param weeks contract length
     * @throws IllegalArgumentException if a rule or the reserve rejects it
     */
    public void signCoach(String coachId,long weeklyCents,int weeks) { var club=human();apply(r->new CareerCommand.SignCoach(cid("coach"),r,club,coachId,weeklyCents,weeks)); }
    /** Releases the human club's coach without refund.
     * @throws IllegalArgumentException if there is no coach
     */
    public void releaseCoach() { var club=human();apply(r->new CareerCommand.ReleaseCoach(cid("release"),r,club)); }
    /** Leaves the transfer window: AI clubs renew and fill their rosters first, then the next season opens and AI repairs follow.
     * @throws IllegalArgumentException if the season is not finished
     * @throws IllegalStateException if an AI club cannot finance its roster; the world is then unfinanceable and nothing is invented
     */
    public void startNextSeason() {
        if(career.phase()!=CareerPhase.TRANSFER_WINDOW)throw new IllegalArgumentException("Next season can only start from the transfer window");
        var next=AiRosterPlanner.round(career);
        next=CareerCoordinator.apply(next,new CareerCommand.StartNextSeason(cid("season"),next.revision()));
        next=AiRosterPlanner.settle(next);
        commit(next);
    }
    /** Writes the played history of a player: his series with every statistic, his titles, his contracts and his fee-bearing moves.
     * Needs an attached savegame, because the history lives in the database; the latest state is saved first.
     * @param player any career of the world
     * @return readable report, or a note that no savegame is attached
     * @throws IllegalArgumentException if the player is unknown
     */
    public String playerHistory(CareerPlayerId player) {
        var p=state().world().player(player);
        var sb=new StringBuilder(p.name()).append(", age ").append(p.age()).append(state().world().ownerOf(player).map(c->" — "+state().world().club(c).name()).orElse(" — free agent")).append('\n');
        if(store==null) return sb.append("The played history is stored in the savegame; no savegame is attached.\n").toString();
        saveNow();var h=store.history();var q=store.queries();var t=h.totals(careerId,player);
        sb.append("Series ").append(t.series()).append(" (won ").append(t.seriesWon()).append(")  rounds ").append(t.rounds()).append("  K ").append(t.kills()).append("  D ").append(t.deaths()).append("  A ").append(t.assists()).append("  damage ").append(Math.round(t.damage()))
          .append(t.averageRating().map(r->String.format(Locale.ROOT,"  rating %.2f",r)).orElse("")).append("\nTitles: ");
        var titles=h.titlesOfPlayer(careerId,player);if(titles.isEmpty())sb.append("none");else for(var title:titles)sb.append(title.tournamentId()).append(title.points()==3?" (Major) ":" ");
        sb.append("\nContracts:\n");
        for(var k:q.contractsOf(careerId,player.value()))sb.append("  ").append(k.club().value()).append(" weeks ").append(k.startWeek()).append('-').append(k.endWeek()).append("  ").append(ManagerHost.money(k.weeklyCents())).append("/week").append(k.ended()?" (ended)":"").append('\n');
        for(var m:q.movesOfPlayer(careerId,player))sb.append("  moved ").append(m.from().value()).append(" → ").append(m.to().value()).append(" in week ").append(m.week()).append(" for ").append(ManagerHost.money(m.feeCents())).append('\n');
        sb.append("Last series:\n");var lines=h.statLines(careerId,player);
        for(var l:lines.subList(Math.max(0,lines.size()-15),lines.size()))sb.append("  w").append(l.week()).append(' ').append(l.tournamentId()).append(' ').append(l.stage()).append(" vs ").append(l.opponent().value()).append(l.won()?" won":" lost").append("  K ").append(l.kills()).append(" D ").append(l.deaths()).append(" A ").append(l.assists()).append(l.rating().map(r->String.format(Locale.ROOT,"  %.2f",r)).orElse("")).append('\n');
        return sb.toString();
    }
    /** Projects the Office of the human club.
     * @return office view
     */
    public OfficeView office() { return memo("office",()->OfficeView.of(career,human())); }
    /** Projects the human roster with exact attributes.
     * @return own roster
     */
    public RosterView roster() { return memo("roster",()->RosterView.own(state(),human())); }
    /** Builds the report of a finished tournament for the human club.
     * @param tournament finished tournament
     * @return report
     */
    public TournamentReport report(TournamentId tournament) { return TournamentReport.from(state(),tournament,human()); }
    /** Summarizes the season to date.
     * @return season summary
     */
    public SeasonSummary summary() { return SeasonSummary.of(state()); }
}
