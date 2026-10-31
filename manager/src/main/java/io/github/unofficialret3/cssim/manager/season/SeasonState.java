package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import java.util.*;
/** Immutable official world and its revisioned month lifecycle.
 * @param world career world
 * @param seed world seed
 * @param rules frozen rule card
 * @param controlledClub human club if any
 * @param week current calendar week
 * @param phase current decision boundary
 * @param revision accepted state revision
 * @param tournaments tournaments created at their start boundary
 * @param ranking current official ranking and history
 * @param activeMatch pending runtime snapshot if running
 * @param results accepted engine results in completion order
 * @param commands accepted input journal
 * @param finance club ledgers, wages, loans and any open debt decision
 * @param trainingPlans at most one planning decision per week of the human club, preserving legacy allocations
 * @param development canonical career development and completed-week journal
 * @param developmentRules immutable development coefficient card
 * @param mapIds seven map identities in loaded content order
 * @param trainingOrders explicit pending human orders and all frozen club orders, sorted by week and club
 * @param trainingWorld current week's immutable training roster and ownership, present after first BeginMatch
 * @param trainingCoaches frozen current-week coach assignments; initially empty
 * @param trainingFrozen whether the first match of the current week has begun, regardless of winner or abort
 * @param seasonIndex one-based prototype season; {@code week} stays the local week 1-4 and the absolute career week derives from both
 * @param contracts player employment, the only source of wages and match entitlement
 * @param economy frozen income rule card (sponsors)
 * @param retirements careers that have left the game, in departure order; their identities stay in the world register
 */
public record SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands,FinanceState finance,List<TrainingPlan> trainingPlans,DevelopmentState development,DevelopmentRules developmentRules,List<String> mapIds,List<WeeklyTrainingOrder> trainingOrders,Optional<WorldState> trainingWorld,List<DevelopmentService.CoachAssignment> trainingCoaches,boolean trainingFrozen,int seasonIndex,ContractState contracts,List<Retirement> retirements,EconomyRules economy) {
    /** Compatibility constructor for the first season.
     * @param world career world
     * @param seed world seed
     * @param rules frozen rule card
     * @param controlledClub human club if any
     * @param week current calendar week
     * @param phase current decision boundary
     * @param revision accepted state revision
     * @param tournaments tournaments of the season
     * @param ranking current ranking
     * @param activeMatch pending runtime snapshot if running
     * @param results accepted results
     * @param commands accepted input journal
     * @param finance money state
     * @param trainingPlans legacy plans
     * @param development career development
     * @param developmentRules development coefficients
     * @param mapIds seven map identities
     * @param trainingOrders concrete orders
     * @param trainingWorld frozen training world
     * @param trainingCoaches frozen coaches
     * @param trainingFrozen whether training is frozen
     */
    public SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands,FinanceState finance,List<TrainingPlan> trainingPlans,DevelopmentState development,DevelopmentRules developmentRules,List<String> mapIds,List<WeeklyTrainingOrder> trainingOrders,Optional<WorldState> trainingWorld,List<DevelopmentService.CoachAssignment> trainingCoaches,boolean trainingFrozen) {
        this(world,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,finance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,1,ContractState.fromLegacy(finance),List.of(),EconomyRules.none());
    }
    /** Compatibility constructor for states that have no retirements yet.
     * @param world career world
     * @param seed world seed
     * @param rules frozen rule card
     * @param controlledClub human club if any
     * @param week local week
     * @param phase decision boundary
     * @param revision state revision
     * @param tournaments tournaments of the season
     * @param ranking ranking
     * @param activeMatch running snapshot
     * @param results accepted results
     * @param commands accepted journal
     * @param finance money state
     * @param trainingPlans legacy plans
     * @param development development state
     * @param developmentRules coefficients
     * @param mapIds seven maps
     * @param trainingOrders concrete orders
     * @param trainingWorld frozen world
     * @param trainingCoaches frozen coaches
     * @param trainingFrozen freeze flag
     * @param seasonIndex one-based season
     * @param contracts employment
     */
    public SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands,FinanceState finance,List<TrainingPlan> trainingPlans,DevelopmentState development,DevelopmentRules developmentRules,List<String> mapIds,List<WeeklyTrainingOrder> trainingOrders,Optional<WorldState> trainingWorld,List<DevelopmentService.CoachAssignment> trainingCoaches,boolean trainingFrozen,int seasonIndex,ContractState contracts) {
        this(world,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,finance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,contracts,List.of(),EconomyRules.none());
    }
    /** Compatibility constructor for states that predate the income rules; they use the bundled card.
     * @param world career world
     * @param seed world seed
     * @param rules frozen rule card
     * @param controlledClub human club if any
     * @param week local week
     * @param phase decision boundary
     * @param revision state revision
     * @param tournaments tournaments of the season
     * @param ranking ranking
     * @param activeMatch running snapshot
     * @param results accepted results
     * @param commands accepted journal
     * @param finance money state
     * @param trainingPlans legacy plans
     * @param development development state
     * @param developmentRules coefficients
     * @param mapIds seven maps
     * @param trainingOrders concrete orders
     * @param trainingWorld frozen world
     * @param trainingCoaches frozen coaches
     * @param trainingFrozen freeze flag
     * @param seasonIndex one-based season
     * @param contracts employment and sponsors
     * @param retirements departed careers
     */
    public SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands,FinanceState finance,List<TrainingPlan> trainingPlans,DevelopmentState development,DevelopmentRules developmentRules,List<String> mapIds,List<WeeklyTrainingOrder> trainingOrders,Optional<WorldState> trainingWorld,List<DevelopmentService.CoachAssignment> trainingCoaches,boolean trainingFrozen,int seasonIndex,ContractState contracts,List<Retirement> retirements) {
        this(world,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,finance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,contracts,retirements,EconomyRules.none());
    }
    /** Copies journals and validates the lifecycle boundary.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for inconsistent phase, week or identities
     */
    public SeasonState {
        final int absolute=rules.weeks()*(seasonIndex-1)+week;
        Objects.requireNonNull(world);Objects.requireNonNull(rules);Objects.requireNonNull(controlledClub);Objects.requireNonNull(phase);Objects.requireNonNull(ranking);Objects.requireNonNull(activeMatch);Objects.requireNonNull(finance);
        Objects.requireNonNull(development);Objects.requireNonNull(developmentRules);Objects.requireNonNull(trainingWorld);Objects.requireNonNull(contracts);retirements=List.copyOf(retirements);
        mapIds=List.copyOf(mapIds);trainingOrders=trainingOrders.stream().sorted(Comparator.comparingInt(WeeklyTrainingOrder::absoluteWeek).thenComparing(WeeklyTrainingOrder::club)).toList();trainingCoaches=List.copyOf(trainingCoaches);
        if(!mapIds.equals(development.mapIds())||development.worldSeed()!=seed||!development.rulesHash().equals(developmentRules.contentHash())||development.schemaVersion()!=developmentRules.schemaVersion())throw new IllegalArgumentException("Development provenance disagrees with season");
        if(!development.players().stream().map(PlayerDevelopment::id).toList().equals(world.players().stream().map(CareerPlayer::id).sorted().toList()))throw new IllegalArgumentException("Development membership differs from world");
        if(trainingFrozen!=trainingWorld.isPresent()||!trainingFrozen&&!trainingCoaches.isEmpty())throw new IllegalArgumentException("Training freeze disagrees with captured context");
        final var knownClubs=new LinkedHashSet<ClubId>();for(var c:world.clubs())knownClubs.add(c.id());final var orderKeys=new LinkedHashSet<String>();
        for(var order:trainingOrders) {
            if(!knownClubs.contains(order.club()))throw new IllegalArgumentException("Unknown club in training orders");
            if(order.absoluteWeek()>absolute||!orderKeys.add(order.absoluteWeek()+"|"+order.club().value()))throw new IllegalArgumentException("Invalid training order history");
            if(order.absoluteWeek()==absolute) {
                if(trainingFrozen)order.validate(trainingWorld.orElseThrow(),mapIds);
                else if(!controlledClub.equals(Optional.of(order.club())))throw new IllegalArgumentException("Only human orders can precede freezing");
                else order.validate(world,mapIds);
            }
        }
        if(trainingFrozen&&trainingOrders.stream().filter(o->o.absoluteWeek()==absolute).count()!=world.clubs().size())throw new IllegalArgumentException("Frozen week needs all club orders");
        trainingPlans=List.copyOf(trainingPlans);tournaments=List.copyOf(tournaments);results=List.copyOf(results);commands=List.copyOf(commands);controlledClub.ifPresent(world::club);
        for(var r:retirements)if(world.players().stream().noneMatch(p->p.id().equals(r.player()))||world.ownerOf(r.player()).isPresent()||contracts.active().stream().anyMatch(c->c.player().equals(r.player())))throw new IllegalArgumentException("A retired career must be known, unregistered and without contract");
        if(retirements.stream().map(Retirement::player).distinct().count()!=retirements.size())throw new IllegalArgumentException("Duplicate retirement");
        for(var coach:contracts.coaches())world.club(coach.club());
        for(var contract:contracts.active())if(!world.ownerOf(contract.player()).equals(Optional.of(contract.club())))throw new IllegalArgumentException("Contract disagrees with registration");
        for(var club:world.clubs())for(var player:club.registeredRoster())if(contracts.active().stream().noneMatch(c->c.player().equals(player)&&c.club().equals(club.id())))throw new IllegalArgumentException("Registered player without contract");
        if(seasonIndex<1||week<1||week>rules.weeks()||revision<0||!rules.largeWorld()&&tournaments.size()!=week||activeMatch.isPresent()!=(phase==SeasonPhase.MATCH_RUNNING))throw new IllegalArgumentException("Invalid season phase");
        if(rules.largeWorld()&&tournaments.stream().map(TournamentState::id).distinct().count()!=tournaments.size())throw new IllegalArgumentException("Duplicate tournament identity");
        if(finance.debt().isPresent()!=(phase==SeasonPhase.DEBT_DECISION)||finance.gameOver().isPresent()!=(phase==SeasonPhase.GAME_OVER)||finance.ledgers().size()!=world.clubs().size())throw new IllegalArgumentException("Finance state disagrees with phase");
        if(trainingPlans.stream().map(TrainingPlan::week).distinct().count()!=trainingPlans.size()||trainingPlans.stream().anyMatch(p->p.week()>week)||!trainingPlans.isEmpty()&&controlledClub.isEmpty())throw new IllegalArgumentException("Invalid training history");
        if(results.stream().map(CompletedSeries::fixtureId).distinct().count()!=results.size()||commands.stream().map(SeasonCommand::id).distinct().count()!=commands.size())throw new IllegalArgumentException("Duplicate season journal identity");
    }
    /** Restricts default content loading to compatibility entry points. */
    private static DevelopmentRules defaultDevelopmentRules() {
        try {return DevelopmentRulesJson.bundled();}catch(java.io.IOException failure){throw new IllegalStateException("Cannot read bundled development rules",failure);}
    }
    /** Restricts placeholder pool identities to compatibility initialization; BeginMatch reconciles actual content. */
    private static List<String> defaultMapIds() { return List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7"); }
    /** Creates the initial world and first weekly draw.
     * @param seed world seed
     * @param rules validated month rules
     * @param controlledClub human club if any
     * @return initial season
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if controlledClub is unknown
     * @throws IllegalStateException if bundled development rules cannot be read
     */
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub) { return initial(seed,rules,controlledClub,false); }
    /** Creates the initial world, books week-one obligations and draws the first tournament.
     * @param seed world seed
     * @param rules validated month rules
     * @param controlledClub human club if any
     * @param devMode whether marked developer money is allowed
     * @return initial season, possibly already at a debt decision
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if controlledClub is unknown
     * @throws IllegalStateException if bundled development rules cannot be read
     */
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub,boolean devMode) {
        return initial(seed,rules,controlledClub,devMode,defaultDevelopmentRules(),defaultMapIds());
    }
    /** Creates a season with frozen development rules and actual loaded map identities.
     * @param seed career world seed
     * @param rules validated prototype rules
     * @param controlledClub human club if any
     * @param devMode whether marked developer money is enabled
     * @param developmentRules validated development coefficients
     * @param mapIds seven loaded maps in content order
     * @return initial immutable season
     * @throws NullPointerException if required input or pool entry is null
     * @throws IllegalArgumentException if identities or map dimensions are invalid
     */
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub,boolean devMode,DevelopmentRules developmentRules,List<String> mapIds) { return initial(seed,rules,controlledClub,devMode,developmentRules,mapIds,EconomyRules.none()); }
    /** Creates a season with frozen development rules, actual map identities and explicit income rules.
     * @param seed career world seed
     * @param rules validated prototype rules
     * @param controlledClub human club if any
     * @param devMode whether marked developer money is enabled
     * @param developmentRules validated development coefficients
     * @param mapIds seven loaded maps in content order
     * @param economy income rules; sponsors are signed for week one from the initial ranking
     * @return initial immutable season
     * @throws NullPointerException if required input or pool entry is null
     * @throws IllegalArgumentException if identities or map dimensions are invalid
     */
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub,boolean devMode,DevelopmentRules developmentRules,List<String> mapIds,EconomyRules economy) {
        if(rules.largeWorld())return initialLarge(seed,rules,controlledClub,devMode,developmentRules,mapIds,economy);
        var world=WorldGenerator.generate(seed,rules);var ranking=RankingTable.initial(world.clubs().stream().map(Club::id).toList(),RankingRules.of(rules));
        var legacyFinance=FinanceService.initial(world,rules.finance(),devMode);
        var contractsAtStart=SponsorService.refresh(ContractState.fromLegacy(legacyFinance),world.clubs().stream().map(Club::id).toList(),ranking,1,economy);
        var finance=FinanceService.openWeek(FinanceService.withIncome(legacyFinance,ContractService.income(contractsAtStart,1)),1,controlledClub,rules.finance());
        return new SeasonState(world,seed,rules,controlledClub,1,phaseAfterOpen(finance),0,List.of(TournamentPlanner.regular(1,world,seed)),ranking,Optional.empty(),List.of(),List.of(),finance,List.of(),
                DevelopmentState.initial(world,seed,mapIds,developmentRules,PotentialModel.of(rules,seed)),developmentRules,mapIds,List.of(),Optional.empty(),List.of(),false,1,contractsAtStart,List.of(),economy);
    }
    /** Creates the large world in its first break week: fifty clubs, spread starting ranking, minimum-wage contracts with staggered ends and no tournament yet (the first invitations go out in the week before the first tournament week).
     * @param economy income rules already scaled to the card's money */
    private static SeasonState initialLarge(long seed,PrototypeRules rules,Optional<ClubId> controlledClub,boolean devMode,DevelopmentRules developmentRules,List<String> mapIds,EconomyRules economy) {
        var w=rules.world().orElseThrow();var world=WorldGenerator.generate(seed,rules);
        var ranking=RankingTable.spread(StrengthOrder.bestToWorst(world),RankingRules.of(rules),w.rankingBottomStart());
        var transfers=scaledTransfers(w.moneyScale());
        var legacyFinance=FinanceService.initial(world,rules.finance(),devMode);var clubs=world.clubs().stream().map(Club::id).toList();
        var contracts=SponsorService.refresh(LargeSeason.startingContracts(world,seed,transfers,ranking),clubs,ranking,1,economy);
        var finance=FinanceService.openWeek(FinanceService.withIncome(FinanceService.withSalaries(legacyFinance,ContractService.wages(contracts,1)),ContractService.income(contracts,1)),1,controlledClub,rules.finance());
        var phase=finance.debt().isPresent()?SeasonPhase.DEBT_DECISION:finance.gameOver().isPresent()?SeasonPhase.GAME_OVER:SeasonPhase.TOURNAMENT_REPORT;
        return new SeasonState(world,seed,rules,controlledClub,1,phase,0,List.of(),ranking,Optional.empty(),List.of(),List.of(),finance,List.of(),
                DevelopmentState.initial(world,seed,mapIds,developmentRules,PotentialModel.of(rules,seed)),developmentRules,mapIds,List.of(),Optional.empty(),List.of(),false,1,contracts,List.of(),economy);
    }
    /** The bundled market rules scaled to the money of a large-world card. */
    private static io.github.unofficialret3.cssim.manager.transfer.TransferRules scaledTransfers(int factor) {
        try { return io.github.unofficialret3.cssim.manager.transfer.TransferRulesJson.bundledWorld(); } catch(java.io.IOException failure) { throw new IllegalStateException("Cannot read the large-world market rules",failure); }
    }
    /** Returns the absolute career week; seasons are four weeks and the transfer window consumes none.
     * @return one-based career week
     */
    public int absoluteWeek() { return rules.weeks()*(seasonIndex-1)+week; }
    /** Lists the titles of the finished tournaments of this season: each of the five players of the winning side of a final receives one.
     * @return trophies in tournament order, five per finished tournament; empty for tournaments whose final result is not in the journal
     */
    public List<Trophy> earnedTrophies() {
        var out=new ArrayList<Trophy>();
        for(var t:tournaments)out.addAll(trophiesOf(t));
        return List.copyOf(out);
    }
    /** Lists the titles of one tournament of this season: each of the five players of the winning side of the final receives one.
     * @param tournament a tournament of this season
     * @return five trophies once the tournament is finished and its final result is in the journal, otherwise none
     */
    public List<Trophy> trophiesOf(TournamentState tournament) {
        if(!tournament.isFinished())return List.of();
        var last=tournament.finalFixture();
        var result=results.stream().filter(r->r.fixtureId().equals(last.id())).findFirst();
        if(result.isEmpty())return List.of();
        var players=result.get().players();var winners=result.get().scoreA()>result.get().scoreB()?players.subList(0,5):players.subList(5,10);
        var out=new ArrayList<Trophy>();
        for(var p:winners)out.add(new Trophy(p.careerId(),tournament.id(),seasonIndex,tournament.major()?3:1));
        return List.copyOf(out);
    }
    /** Returns the frozen current tournament of the legacy month; in the large world several tournaments run per week, see {@link #weekTournaments()}.
     * @return the most recently created tournament
     */
    public TournamentState currentTournament() { return tournaments.getLast(); }
    /** Lists the tournaments that are in progress or due in the current week.
     * @return tournaments whose weeks include this week and that are not finished, in calendar order; the legacy month yields its current tournament
     */
    public List<TournamentState> weekTournaments() {
        if(!rules.largeWorld())return tournaments.isEmpty()?List.of():List.of(currentTournament());
        return tournaments.stream().filter(t->t.week()<=week&&week<=t.endWeek()&&!t.isFinished()).toList();
    }
    /** Finds the tournament a series belongs to.
     * @param fixture series identity
     * @return the tournament, empty if the identity is unknown
     */
    public Optional<TournamentState> tournamentOf(FixtureId fixture) { return tournaments.stream().filter(t->t.fixtures().stream().anyMatch(f->f.id().equals(fixture))).findFirst(); }
    /** Tells whether this week is part of the transfer break at the start of a large-world season.
     * @return true in weeks 1 to the break length of a large-world season
     */
    public boolean isBreakWeek() { return rules.largeWorld()&&week<=rules.world().orElseThrow().breakWeeks(); }
    /** Tells whether club transfers are allowed: after the season, or in a break week between series.
     * @return true if the transfer window is open
     */
    public boolean transferWindowOpen() { return phase==SeasonPhase.SEASON_FINISHED||isBreakWeek()&&phase==SeasonPhase.TOURNAMENT_REPORT; }
    /** Finds the first series that is ready and due this week, in calendar order.
     * @return the next series, empty if none is due
     */
    public Optional<Fixture> dueFixture() {
        if(!rules.largeWorld())return currentTournament().nextFixture();
        for(var t:tournaments) { var f=t.nextFixture(week);if(f.isPresent())return f; }
        return Optional.empty();
    }
    /** Lists every series that is ready and due this week, in the canonical order in which they will be played.
     * @return the due series; the first one is {@link #dueFixture()}
     */
    public List<Fixture> dueFixtures() {
        if(!rules.largeWorld())return currentTournament().fixtures().stream().filter(Fixture::ready).toList();
        var out=new ArrayList<Fixture>();
        for(var t:tournaments)for(var f:t.fixtures())if(f.ready()&&t.weekOf(f)<=week)out.add(f);
        return List.copyOf(out);
    }
    /** Phase implied by the money state and by the calendar after a week opens or a debt is settled.
     * @param money money state with any open debt or game over
     * @return debt decision, game over, a pending series, or in the large world a series-free week
     */
    SeasonPhase resolved(FinanceState money) { return phaseFor(money,rules.largeWorld(),tournaments,week); }
    /** Phase of a week that is about to open, for a given tournament list.
     * @param money money state
     * @param large whether the large world applies; the legacy month always has a pending series
     * @param ts the tournaments including any just invited
     * @param forWeek the week that opens
     * @return debt decision, game over, a pending series, or a series-free week */
    static SeasonPhase phaseFor(FinanceState money,boolean large,List<TournamentState> ts,int forWeek) {
        if(money.debt().isPresent())return SeasonPhase.DEBT_DECISION;
        if(money.gameOver().isPresent())return SeasonPhase.GAME_OVER;
        if(!large)return SeasonPhase.MATCH_PENDING;
        return ts.stream().anyMatch(t->t.nextFixture(forWeek).isPresent())?SeasonPhase.MATCH_PENDING:SeasonPhase.TOURNAMENT_REPORT;
    }
    /** Finds the next official series only at a pending boundary.
     * @return fixture if ready for start
     */
    public Optional<Fixture> nextFixture() { return phase==SeasonPhase.MATCH_PENDING?dueFixture():Optional.empty(); }
    /** Finds the frozen snapshot that was started for an official fixture.
     * @param fixture official fixture
     * @return snapshot from the accepted input journal
     */
    public Optional<PreparedMatch> preparedFor(FixtureId fixture) { return commands.stream().filter(c->c instanceof SeasonCommand.BeginMatch b&&b.match().fixtureId().equals(fixture)).map(c->((SeasonCommand.BeginMatch)c).match()).findFirst(); }
    /** Phase implied by the money state right after a week opens. */
    static SeasonPhase phaseAfterOpen(FinanceState finance) { return finance.debt().isPresent()?SeasonPhase.DEBT_DECISION:finance.gameOver().isPresent()?SeasonPhase.GAME_OVER:SeasonPhase.MATCH_PENDING; }
    /** Internal transitions increment once; opening a new week clears only its current freeze context. */
    SeasonState replace(int newWeek,SeasonPhase newPhase,List<TournamentState> newTournaments,RankingTable newRanking,Optional<PreparedMatch> newActive,List<CompletedSeries> newResults,List<SeasonCommand> newCommands,FinanceState newFinance) {
        return new SeasonState(world,seed,rules,controlledClub,newWeek,newPhase,Math.incrementExact(revision),newTournaments,newRanking,newActive,newResults,newCommands,newFinance,trainingPlans,development,developmentRules,mapIds,trainingOrders,newWeek==week?trainingWorld:Optional.empty(),newWeek==week?trainingCoaches:List.of(),newWeek==week&&trainingFrozen,seasonIndex,contracts,retirements,economy);
    }
    /** Internal final-result boundary publishes validated sport, finances and development in one revision. */
    SeasonState settle(SeasonPhase newPhase,List<TournamentState> newTournaments,RankingTable newRanking,List<CompletedSeries> newResults,List<SeasonCommand> newCommands,FinanceState newFinance,DevelopmentUpdate update) {
        return new SeasonState(update.world(),seed,rules,controlledClub,week,newPhase,Math.incrementExact(revision),newTournaments,newRanking,Optional.empty(),newResults,newCommands,newFinance,trainingPlans,
                update.development(),developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,contracts,retirements,economy);
    }
    /** Opens a week: world, contracts and money change together in one revision.
     * @param newWeek local week
     * @param newPhase resulting phase
     * @param newTournaments tournaments including the new one
     * @param newWorld world after expiry
     * @param newContracts contracts after expiry
     * @param newFinance money after booking
     * @param newCommands accepted journal
     * @return new state with cleared training freeze
     */
    SeasonState advance(int newWeek,SeasonPhase newPhase,List<TournamentState> newTournaments,WorldState newWorld,ContractState newContracts,FinanceState newFinance,List<SeasonCommand> newCommands) {
        return new SeasonState(newWorld,seed,rules,controlledClub,newWeek,newPhase,Math.incrementExact(revision),newTournaments,ranking,Optional.empty(),results,newCommands,newFinance,trainingPlans,development,developmentRules,mapIds,trainingOrders,Optional.empty(),List.of(),false,seasonIndex,newContracts,retirements,economy);
    }
    /** Publishes a market or roster change of world, contracts and money as one new revision, without changing the calendar.
     * Restricted in meaning to the career coordinator, which validates the market rules; the state still validates every invariant.
     * @param newWorld new world
     * @param newContracts new contracts
     * @param newFinance new money state
     * @return state with revision plus one and unchanged journals
     * @throws IllegalArgumentException if the parts disagree
     */
    public SeasonState withMarket(WorldState newWorld,ContractState newContracts,FinanceState newFinance) {
        return new SeasonState(newWorld,seed,rules,controlledClub,week,phase,Math.incrementExact(revision),tournaments,ranking,activeMatch,results,commands,newFinance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,newContracts,retirements,economy);
    }
    /** Publishes a market change without a new revision, for a coordinator that publishes one revision for several steps.
     * @param newWorld new world
     * @param newContracts new contracts
     * @param newFinance new money state
     * @return state with the same revision
     * @throws IllegalArgumentException if the parts disagree
     */
    public SeasonState withMarketInPlace(WorldState newWorld,ContractState newContracts,FinanceState newFinance) {
        return new SeasonState(newWorld,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,newFinance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,newContracts,retirements,economy);
    }
    /** Replaces the coach assignments frozen for the running training week without a new revision.
     * Used by the career coordinator at the freeze to add the headquarters bonus of the human club.
     * @param newCoaches assignments, one per club at most
     * @return state with the same revision and the new frozen assignments
     * @throws IllegalStateException if training is not frozen
     */
    public SeasonState withTrainingCoachesInPlace(List<DevelopmentService.CoachAssignment> newCoaches) {
        if(!trainingFrozen)throw new IllegalStateException("Training is not frozen");
        return new SeasonState(world,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,finance,trainingPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,newCoaches,trainingFrozen,seasonIndex,contracts,retirements,economy);
    }
    /** Publishes the market-window changes of world, contracts, development and retirements without a new revision.
     * Used by the career coordinator inside the transition that finishes a season.
     * @param newWorld world with new prospects and unregistered retirees
     * @param newContracts contracts without the retirees' employment
     * @param newDevelopment development state with one entry per career
     * @param newRetirements all retirements so far
     * @return state with the same revision
     * @throws IllegalArgumentException if the parts disagree
     */
    public SeasonState withWindow(WorldState newWorld,ContractState newContracts,DevelopmentState newDevelopment,List<Retirement> newRetirements) {
        return new SeasonState(newWorld,seed,rules,controlledClub,week,phase,revision,tournaments,ranking,activeMatch,results,commands,finance,trainingPlans,newDevelopment,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,newContracts,newRetirements,economy);
    }
    /** Replaces world or training history in one revisioned step, keeping every other field. */
    SeasonState replaceHuman(WorldState newWorld,List<TrainingPlan> newPlans,List<SeasonCommand> newCommands) {
        return new SeasonState(newWorld,seed,rules,controlledClub,week,phase,Math.incrementExact(revision),tournaments,ranking,activeMatch,results,newCommands,finance,newPlans,development,developmentRules,mapIds,trainingOrders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,contracts,retirements,economy);
    }
    /** Internal planning transition updates original plans and concrete orders in one revision. */
    SeasonState replaceTraining(List<TrainingPlan> plans,List<WeeklyTrainingOrder> orders,List<SeasonCommand> journal) {
        return new SeasonState(world,seed,rules,controlledClub,week,phase,Math.incrementExact(revision),tournaments,ranking,activeMatch,results,journal,finance,plans,
                development,developmentRules,mapIds,orders,trainingWorld,trainingCoaches,trainingFrozen,seasonIndex,contracts,retirements,economy);
    }
    /** Internal first-match publication atomically captures every club's training ownership and orders. */
    SeasonState beginTraining(PreparedMatch match,List<SeasonCommand> journal,DevelopmentState reconciled,List<WeeklyTrainingOrder> orders,List<DevelopmentService.CoachAssignment> coaches) {
        return new SeasonState(world,seed,rules,controlledClub,week,SeasonPhase.MATCH_RUNNING,Math.incrementExact(revision),tournaments,ranking,Optional.of(match),results,journal,finance,trainingPlans,
                reconciled,developmentRules,reconciled.mapIds(),orders,Optional.of(world),coaches,true,seasonIndex,contracts,retirements,economy);
    }
    /** Reports the training plan of a week.
     * @param forWeek calendar week
     * @return decision if the human club made one
     */
    public Optional<TrainingPlan> trainingPlan(int forWeek) { return trainingPlans.stream().filter(p->p.week()==forWeek).findFirst(); }
}
