package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.Recommendation;
import io.github.unofficialret3.cssim.engine.map.MapId;
import io.github.unofficialret3.cssim.engine.replay.FullMatchReplay;
import java.util.*;

/** Shared paced consumer of one Engine.series. No simulation or recommendation logic lives here. */
public final class MatchSession {
    private final MatchInputs inputs;
    private final long seed;
    private final Map<TeamId,List<MapId>> preferences;
    private Engine engine;
    private DecisionPoint pending;
    private boolean running;
    private FullMatchReplay.LoadedFullMatchReplay replay;
    private int vi,si,pi,mi;
    private boolean replayPrefixEnd;

    /** Opens a fresh series with no declared map preference (empty veto preferences for
     * both teams); no tick or decision is consumed until advance.
     * @param inputs frozen content
     * @param seed the one series seed
     * @throws NullPointerException if inputs is null
     */
    public MatchSession(MatchInputs inputs,long seed) {
        this(inputs,seed,Map.of());
    }
    /** Opens a fresh series with an explicit per-team veto map preference; no tick or
     * decision is consumed until advance.
     * @param inputs frozen content
     * @param seed the one series seed
     * @param preferences each team's declared static veto map ranking (see {@link
     *                     io.github.unofficialret3.cssim.engine.core.VetoPlanner}), most
     *                     preferred first; a team absent from this map or with an empty
     *                     list has no declared preference
     * @throws NullPointerException if inputs or preferences is null
     */
    public MatchSession(MatchInputs inputs,long seed,Map<TeamId,List<MapId>> preferences) {
        this.inputs=Objects.requireNonNull(inputs); this.seed=seed;
        this.preferences=Objects.requireNonNull(preferences); reset();
    }
    /** Reconstructs the original setup/seed; a loaded replay restarts its recorded choices. */
    public void reset() {
        engine=Engine.series(inputs.setup(),inputs.economy(),inputs.veto(),preferences,seed);
        pending=null; running=false; vi=si=pi=mi=0; replayPrefixEnd=false;
    }
    /** Creates paced replay after strict content loading.
     * @param inputs supplied content catalogs
     * @param json recorded replay JSON
     * @return session ready to replay at any pacing budget
     * @throws IllegalArgumentException if replay/content is invalid
     * @throws NullPointerException if an argument is null
     */
    public static MatchSession replay(MatchInputs inputs,String json) {
        var loaded=FullMatchReplay.read(json,inputs.availableContent(),inputs.economy(),inputs.veto(),inputs.weapons(),inputs.roles(),inputs.weights());
        var session=new MatchSession(inputs.withSetup(loaded.setup()),loaded.seed()); session.replay=loaded; return session;
    }
    /** Drains at most a tick budget, stopping at controlled-team decisions in human mode.
     * Zero ticks can open/resolve barriers but cannot advance a running round.
     * @param tickBudget nonnegative tick limit
     * @param automatic whether to accept all live recommendations
     * @throws IllegalArgumentException for negative budget or invalid recorded input/hash
     */
    public void advance(int tickBudget,boolean automatic) {
        if(tickBudget<0) throw new IllegalArgumentException("Negative tick budget");
        int ticks=0;
        while(!engine.isFinished() && !replayPrefixEnd) {
            if(running) {
                if(engine.round().isOver()) { running=false; continue; }
                if(ticks>=tickBudget)return;
                engine.advanceOneTick(); ticks++;
                continue;
            }
            if(pending==null) pending=engine.advanceToNextDecisionPoint();
            if(pending instanceof MatchStart) { engine.submit(new Acknowledge()); pending=null; continue; }
            if(replay!=null) { if(!recorded()) { prefixEnd(); return; } continue; }
            boolean other=pending instanceof MapVetoStart p && !p.actingTeam().equals(controlledTeam())
                    || pending instanceof SideChoiceStart sidePoint && !sidePoint.choosingTeam().equals(controlledTeam());
            if(!automatic && !other)return;
            acceptDefault();
        }
        if(engine.isFinished() && replay!=null) {
            if(vi!=replay.vetoJournal().size() || si!=replay.sideChoiceJournal().size()
                    || pi!=replay.purchaseJournal().size() || mi!=replay.matchJournal().size())
                throw new IllegalArgumentException("Replay contains unused input suffix");
            if(!replay.finalEventHash().isBlank() && !replay.finalEventHash().equals(engine.state().eventStream().contentHash()))
                throw new IllegalArgumentException("Replay final event hash mismatch");
        }
    }
    private java.util.function.Function<MapVetoStart,Optional<MapId>> vetoPolicy=p->Optional.empty();
    /** Sets the controlled team's own rule for its automatic veto steps: where the policy names a map that is still in the pool, that map is chosen instead of the recommendation.
     * The choice is recorded like any explicit choice, so a replay reproduces it.
     * @param policy map for a pending step, empty to accept the recommendation
     * @throws NullPointerException if the policy is null
     */
    public void setVetoPolicy(java.util.function.Function<MapVetoStart,Optional<MapId>> policy) { this.vetoPolicy=Objects.requireNonNull(policy); }
    /** The map the controlled team's policy would choose in the pending veto step.
     * @return the map, empty if no veto step of the controlled team is pending or the policy has no preference
     */
    public Optional<MapId> suggestedVeto() {
        return pending instanceof MapVetoStart p&&p.actingTeam().equals(controlledTeam())?vetoPolicy.apply(p).filter(p.remainingPool()::contains):Optional.empty();
    }
    /** Accepts the current live recommendation; no timer advances.
     * @throws IllegalStateException unless a live decision is pending
     */
    public void acceptDefault() {
        requireLive();
        switch(requirePending()) {
            case MapVetoStart p -> {
                var wanted=p.actingTeam().equals(controlledTeam())?vetoPolicy.apply(p).filter(p.remainingPool()::contains):Optional.<MapId>empty();
                if(wanted.isPresent())engine.submitVetoChoice(new ExplicitMapChoice(wanted.get()));else engine.submitVetoChoice(new AcceptVetoRecommendation());
                pending=null;
            }
            case SideChoiceStart p -> chooseSide(Side.CT);
            case BuyStart ignored -> buy(new AcceptBuyRecommendation());
            case RoundStart ignored -> tactic(new Acknowledge());
            case MatchStart ignored -> throw new IllegalStateException("MatchStart resolves internally");
        }
    }
    /** Commits an explicit eligible veto choice.
     * @param map eligible map identity
     * @throws IllegalArgumentException if map is not eligible
     * @throws IllegalStateException unless veto is pending
     */
    public void chooseMap(MapId map) { requireLive(); require(MapVetoStart.class); engine.submitVetoChoice(new ExplicitMapChoice(map)); pending=null; }
    /** Commits the pending team's starting side.
     * @param side chosen side
     * @throws IllegalStateException unless side selection is pending
     * @throws NullPointerException if side is null
     */
    public void chooseSide(Side side) {
        requireLive();
        var p=(SideChoiceStart)require(SideChoiceStart.class); engine.submitSideChoice(p.choosingTeam(),side); pending=null;
    }
    /** Commits the human buy alongside the other team's cached recommendation, atomically.
     * @param decision controlled-team purchase allocation or accept recommendation
     * @throws IllegalArgumentException for invalid purchase allocation
     * @throws IllegalStateException unless buying is pending
     * @throws NullPointerException if decision is null
     */
    public void buy(BuyDecision decision) {
        requireLive();
        require(BuyStart.class);
        engine.submitBuyDecisions(engine.roundContext(),inputs.buys(),Map.of(controlledTeam(),decision,inputs.setup().teamB().id(),new AcceptBuyRecommendation()));
        pending=null;
    }
    /** Validates the human tactic first, then commits the cached opponent recommendation.
     * @param decision explicit own plan or accept recommendation
     * @throws IllegalArgumentException for invalid plan
     * @throws IllegalStateException unless tactics are pending
     * @throws NullPointerException if decision is null
     */
    public void tactic(Decision decision) {
        requireLive();
        require(RoundStart.class);
        engine.submit(engine.roundContext(),controlledTeam(),decision);
        engine.submit(engine.roundContext(),inputs.setup().teamB().id(),new Acknowledge());
        pending=null; running=true;
    }
    /** Returns only controlled-team buy reasoning.
     * @return own cached recommendation
     * @throws IllegalStateException unless buying is pending
     */
    public BuyPlanner.Recommendation ownBuyRecommendation() {
        require(BuyStart.class); return engine.buyRecommendations(inputs.buys()).get(controlledTeam());
    }
    /** Returns only the controlled side's tactic recommendation.
     * @return own recommendation, absent for an empty library
     * @throws IllegalStateException unless tactics are pending
     */
    public Optional<Recommendation> ownTacticRecommendation() {
        require(RoundStart.class); return Optional.ofNullable(engine.recommendations().get(engine.roundContext().sides().sideOf(controlledTeam())));
    }
    /** Projects own money/equipment; never exposes the enemy ledger through this view.
     * @return own accounts in roster order, including physical depletion during a round
     */
    public List<EconomyLedger.Account> ownAccounts() {
        if(!engine.isVetoResolved()) return List.of();
        var result=new ArrayList<EconomyLedger.Account>();
        for(var account:engine.economy().accounts()) if(account.team().equals(controlledTeam())) {
            Loadout loadout=account.loadout();
            if(pending==null && hasRound()) for(var p:engine.round().players()) if(p.id().equals(account.player())) loadout=p.loadout().orElse(loadout);
            result.add(new EconomyLedger.Account(account.player(),account.team(),account.money(),loadout));
        }
        return List.copyOf(result);
    }
    /** Writes a complete replay or a committed barrier prefix.
     * @return canonical replay JSON
     * @throws IllegalStateException if a round is still running or replay playback is active
     */
    public String saveReplay() {
        if(replay!=null || (!engine.isFinished() && (pending==null || running)))
            throw new IllegalStateException("Pause at a decision before saving; finish or resume recorded playback first");
        return FullMatchReplay.write(engine,inputs.setup(),seed,inputs.economy(),inputs.veto(),inputs.weapons(),inputs.roles(),inputs.weights());
    }
    /** Hands an exhausted, valid prefix back to live control at the pending barrier.
     * @throws IllegalStateException unless a replay prefix is exhausted
     */
    public void resumePrefix() {
        if(!replayPrefixEnd) throw new IllegalStateException("No pending replay prefix");
        replay=null; replayPrefixEnd=false;
    }
    /** Returns frozen content for rendering/export, not hidden runtime decisions.
     * @return session inputs
     */
    public MatchInputs inputs() { return inputs; }
    /** Returns the engine for diagnostics and final statistics; do not expose it to decision panels.
     * @return the single owning engine
     */
    public Engine engine() { return engine; }
    /** Returns the controlled persistent team, independent of side changes.
     * @return team A identity
     */
    public TeamId controlledTeam() { return inputs.setup().teamA().id(); }
    /** Returns the cached barrier without mutating engine state.
     * @return pending decision, or empty while running/finished
     */
    public Optional<DecisionPoint> pending() { return Optional.ofNullable(pending); }
    /** Indicates a valid prefix waiting for a live continuation.
     * @return whether recorded inputs ended at a complete barrier
     */
    public boolean atReplayPrefixEnd() { return replayPrefixEnd; }
    /** Indicates recorded playback, distinct from live automatic decisions.
     * @return whether a recorded journal is active
     */
    public boolean replaying() { return replay!=null; }
    /** Indicates whether physical actors have been assembled.
     * @return true once a round exists
     */
    public boolean hasRound() { try { engine.round(); return true; } catch(IllegalStateException absent) { return false; } }

    /** Recorded playback must consume its journals, never external replacement choices. */
    private void requireLive() { if(replay!=null)throw new IllegalStateException("Resume the saved prefix before making live decisions"); }
    /** Cached barriers avoid Engine's intentionally rejecting duplicate advancement API. */
    private DecisionPoint requirePending() { if(pending==null)throw new IllegalStateException("No pending decision");return pending; }
    /** Validates phase before an external action can mutate state. */
    private DecisionPoint require(Class<?> type) {
        if(!type.isInstance(requirePending()))throw new IllegalStateException("Wrong decision phase");return pending;
    }
    /** Complete replays may not silently truncate; prefixes must consume all supplied journals. */
    private void prefixEnd() {
        if(!replay.finalEventHash().isBlank() || vi!=replay.vetoJournal().size() || si!=replay.sideChoiceJournal().size()
                || pi!=replay.purchaseJournal().size() || mi!=replay.matchJournal().size())
            throw new IllegalArgumentException("Missing, partial or out-of-order replay input");
        replayPrefixEnd=true;
    }
    /** Applies resolved recorded inputs through the same live validators, never recommendations. */
    private boolean recorded() {
        switch(pending) {
            case MapVetoStart p -> {
                if(vi>=replay.vetoJournal().size())return false;
                var e=replay.vetoJournal().get(vi);
                if(e.stepIndex()!=p.stepIndex() || !e.team().equals(p.actingTeam()) || e.action()!=p.action())throw new IllegalArgumentException("Stale veto input");
                engine.submitRecordedVeto(e);vi++;
            }
            case SideChoiceStart p -> {
                if(si>=replay.sideChoiceJournal().size())return false;
                var e=replay.sideChoiceJournal().get(si);
                if(!e.map().equals(p.map()) || !e.team().equals(p.choosingTeam()))throw new IllegalArgumentException("Stale side choice");
                engine.submitSideChoice(e.team(),e.side());si++;
            }
            case BuyStart ignored -> {
                if(pi+1>=replay.purchaseJournal().size())return false;
                var batches=new LinkedHashMap<TeamId,List<Purchase>>();
                var origins=new LinkedHashMap<TeamId,AcceptedPurchases.Origin>();
                for(int k=0;k<2;k++) {
                    var e=replay.purchaseJournal().get(pi+k); checkContext(e.context());
                    if(batches.put(e.team(),e.purchases())!=null)throw new IllegalArgumentException("Duplicate replay buy team");
                    origins.put(e.team(),e.origin());
                }
                engine.submitRecordedPurchases(engine.roundContext(),batches,origins);pi+=2;
            }
            case RoundStart ignored -> {
                if(mi+1>=replay.matchJournal().size())return false;
                var first=replay.matchJournal().get(mi);var second=replay.matchJournal().get(mi+1);
                checkContext(first.context());checkContext(second.context());
                if(first.team().equals(second.team()))throw new IllegalArgumentException("Duplicate replay tactic team");
                engine.submit(engine.roundContext(),first.team(),first.decision());
                engine.submit(engine.roundContext(),second.team(),second.decision());mi+=2;running=true;
            }
            default -> throw new IllegalStateException("Unexpected replay phase");
        }
        pending=null; return true;
    }
    /** Schema 2 records map/round indices; live lifecycle reconstructs sides and start tick.
     * Decoded context's placeholder sides/time must never override the owning engine. */
    private void checkContext(RoundContext recorded) {
        var actual=engine.roundContext();
        if(recorded.mapIndex()!=actual.mapIndex() || recorded.roundIndex()!=actual.roundIndex())
            throw new IllegalArgumentException("Stale replay round context");
    }
}
