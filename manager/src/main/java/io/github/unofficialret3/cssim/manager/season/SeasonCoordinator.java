package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.Club;
import io.github.unofficialret3.cssim.manager.world.RosterService;
import io.github.unofficialret3.cssim.manager.world.Retirement;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.training.*;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.calendar.InvitationService;
import java.util.*;
/** Single authoritative transition boundary for official month state. */
public final class SeasonCoordinator {
    /** Stateless command boundary. */
    private SeasonCoordinator() { }
    /** Applies one input atomically, with duplicate command/result protection.
     * @param state current official state
     * @param command explicit manager input
     * @return new state or identical state for the same already accepted command
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if input is stale, conflicting or illegal in this phase
     */
    public static SeasonState apply(SeasonState state,SeasonCommand command) {
        Objects.requireNonNull(state);Objects.requireNonNull(command);
        if(command.id()==null||command.id().isBlank())throw new IllegalArgumentException("Invalid command identity");
        for(var previous:state.commands())if(previous.id().equals(command.id())) { if(previous.equals(command))return state;throw new IllegalArgumentException("Conflicting command identity"); }
        if(command instanceof SeasonCommand.FinishMatch finish)for(var old:state.results())if(old.fixtureId().equals(finish.result().fixtureId())) { if(old.equals(finish.result()))return state;throw new IllegalArgumentException("Conflicting repeated result"); }
        if(command.revision()!=state.revision())throw new IllegalArgumentException("Stale world revision");
        var journal=new ArrayList<>(state.commands());journal.add(command);
        return switch(command) {
            case SeasonCommand.BeginMatch begin -> {
                var p=Objects.requireNonNull(begin.match());var fixture=state.nextFixture().orElseThrow(()->new IllegalArgumentException("No pending fixture"));
                if(p.revision()!=state.revision()||!p.fixtureId().equals(fixture.id())||p.seed()!=fixture.seed())throw new IllegalArgumentException("Stale/unrelated snapshot");
                if(!List.of(fixture.clubA().orElseThrow(),fixture.clubB().orElseThrow()).containsAll(List.of(p.clubA(),p.clubB())))throw new IllegalArgumentException("Wrong fixture clubs");
                if(state.controlledClub().filter(c->c.equals(p.clubB())).isPresent())throw new IllegalArgumentException("Controlled club must be A");
                var maps=p.inputs().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
                var development=reconcilePool(state,maps);
                validateSnapshot(state,p,development,fixture.bestOf()==0?state.rules().bestOf():fixture.bestOf());
                if(state.trainingFrozen()) {
                    if(!maps.equals(state.mapIds()))throw new IllegalArgumentException("Loaded pool differs from frozen training pool");
                } else {
                    var orders=new ArrayList<>(state.trainingOrders());
                    for(var club:state.world().clubs().stream().sorted(Comparator.comparing(Club::id)).toList()) {
                        var explicit=orders.stream().filter(o->o.absoluteWeek()==state.absoluteWeek()&&o.club().equals(club.id())).findFirst();
                        if(explicit.isPresent())explicit.orElseThrow().validate(state.world(),maps);
                        else if(state.controlledClub().equals(Optional.of(club.id()))) {
                            var legacy=state.trainingPlan(state.week()).orElseGet(()->TrainingPlan.empty(state.week()));
                            // Legacy tactics has no effect: preserve its original journal, treating those slots as unused.
                            var effective=new TrainingPlan(legacy.week(),legacy.allocations().stream().filter(a->a.category()!=Category.TACTICS).toList());
                            orders.add(WeeklyTrainingOrder.fromLegacy(club.id(),state.absoluteWeek(),effective,state.world(),maps));
                        } else orders.add(AiTrainingPlanner.plan(state.world(),development,club.id(),state.week(),state.absoluteWeek(),maps));
                    }
                    yield state.beginTraining(p,journal,development,orders,StaffService.assignments(state.contracts(),state.absoluteWeek()));
                }
                yield state.replace(state.week(),SeasonPhase.MATCH_RUNNING,state.tournaments(),state.ranking(),Optional.of(p),state.results(),journal,state.finance());
            }
            case SeasonCommand.FinishMatch finish -> completeWithJournal(state,state.activeMatch().orElseThrow(()->new IllegalArgumentException("No active match")),finish.result(),journal);
            case SeasonCommand.NextWeek ignored when state.rules().largeWorld() -> {
                if(state.phase()!=SeasonPhase.TOURNAMENT_REPORT||state.dueFixture().isPresent()||state.week()>=state.rules().weeks())throw new IllegalArgumentException("Cannot start another week");
                int week=state.week()+1;var opened=openWeek(state,state.rules().weeks()*(state.seasonIndex()-1)+week);
                var tournaments=new ArrayList<>(state.tournaments());tournaments.addAll(LargeSeason.invitations(state.rules(),state.seed(),state.ranking(),state.tournaments(),state.seasonIndex(),week+1));
                yield state.advance(week,SeasonState.phaseFor(opened.finance(),true,tournaments,week),tournaments,opened.world(),opened.contracts(),opened.finance(),journal);
            }
            case SeasonCommand.DeclineInvitation decline -> {
                if(!state.rules().largeWorld()||state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.controlledClub().equals(Optional.of(decline.club())))throw new IllegalArgumentException("Invitations cannot be declined now");
                var tournament=state.tournaments().stream().filter(t->t.id().equals(decline.tournament())).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown tournament"));
                if(tournament.week()!=state.week()+1||!tournament.seeding().contains(decline.club()))throw new IllegalArgumentException("Only an invitation for next week can be declined");
                var replaced=InvitationService.decline(tournament,decline.club(),state.ranking(),state.rules().world().orElseThrow(),LargeSeason.bookedElsewhere(state,tournament));
                var tournaments=new ArrayList<>(state.tournaments());tournaments.set(tournaments.indexOf(tournament),replaced);
                yield state.replace(state.week(),state.phase(),tournaments,state.ranking(),Optional.empty(),state.results(),journal,state.finance());
            }
            case SeasonCommand.NextWeek ignored -> {
                if(state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.currentTournament().isFinished()||state.week()>=4)throw new IllegalArgumentException("Cannot start another week");
                int week=state.week()+1;var tournaments=new ArrayList<>(state.tournaments());tournaments.add(week==4?TournamentPlanner.major(state.seasonIndex(),state.ranking(),state.world(),state.seed()):TournamentPlanner.regular(state.seasonIndex(),week,state.world(),state.seed()));
                var opened=openWeek(state,4*(state.seasonIndex()-1)+week);
                yield state.advance(week,SeasonState.phaseAfterOpen(opened.finance()),tournaments,opened.world(),opened.contracts(),opened.finance(),journal);
            }
            case SeasonCommand.Reallocate move -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT&&state.phase()!=SeasonPhase.SEASON_FINISHED||!state.controlledClub().equals(Optional.of(move.club())))throw new IllegalArgumentException("Budget cannot be changed now");
                yield state.replace(state.week(),state.phase(),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,FinanceService.reallocate(state.finance(),move.club(),move.allocation()));
            }
            case SeasonCommand.AcceptLoan accept -> {
                if(state.phase()!=SeasonPhase.DEBT_DECISION)throw new IllegalArgumentException("No debt decision open");
                var finance=FinanceService.acceptLoan(state.finance(),state.finance().debt().orElseThrow().club(),accept.offerId(),state.absoluteWeek());
                yield state.replace(state.week(),state.resolved(finance),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,finance);
            }
            case SeasonCommand.DeclineLoan decline -> {
                if(state.phase()!=SeasonPhase.DEBT_DECISION)throw new IllegalArgumentException("No debt decision open");
                var finance=FinanceService.declineLoan(state.finance(),state.finance().debt().orElseThrow().club(),decline.offerId());
                yield state.replace(state.week(),state.resolved(finance),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,finance);
            }
            case SeasonCommand.SetTraining set -> {
                requireTrainingBoundary(state,set.plan().week());
                var plans=new ArrayList<>(state.trainingPlans());plans.removeIf(p->p.week()==set.plan().week());plans.add(set.plan());
                var orders=new ArrayList<>(state.trainingOrders());orders.removeIf(o->o.absoluteWeek()==state.absoluteWeek());
                yield state.replaceTraining(plans,orders,journal);
            }
            case SeasonCommand.SetTrainingOrder set -> {
                var order=Objects.requireNonNull(set.order());requireTrainingBoundary(state,order.allocation().week());
                if(order.absoluteWeek()!=state.absoluteWeek()||!state.controlledClub().equals(Optional.of(order.club())))throw new IllegalArgumentException("Training order must belong to the controlled club and current week");
                order.validate(state.world(),state.mapIds());
                var orders=new ArrayList<>(state.trainingOrders());orders.removeIf(o->o.absoluteWeek()==state.absoluteWeek());orders.add(order);
                var plans=new ArrayList<>(state.trainingPlans());plans.removeIf(p->p.week()==state.week());plans.add(order.allocation());
                yield state.replaceTraining(plans,orders,journal);
            }
            case SeasonCommand.SetLineup lineup -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.controlledClub().equals(Optional.of(lineup.club())))throw new IllegalArgumentException("Lineup cannot be changed now");
                var old=state.world().club(lineup.club());
                yield state.replaceHuman(state.world().withClub(new Club(old.id(),old.name(),lineup.order(),lineup.igl(),old.registeredRoster())),state.trainingPlans(),journal);
            }
            case SeasonCommand.DevGrant grant -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT)throw new IllegalArgumentException("Developer money cannot be granted now");
                yield state.replace(state.week(),state.phase(),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,FinanceService.devGrant(state.finance(),state.absoluteWeek(),grant.club(),grant.cents(),"dev-"+grant.id()));
            }
        };
    }
    /** Opens the next prototype season after a finished one, keeping world, money, ranking and careers.
     * The old season's journals are not carried: the caller archives them first. The revision keeps running.
     * @param state finished season
     * @return new season at local week one of the following four absolute weeks, possibly at a debt decision
     * @throws NullPointerException if state is null
     * @throws IllegalArgumentException if the season is not finished
     * @throws IllegalStateException if an AI club cannot be financed; no money is invented
     */
    public static SeasonState startNextSeason(SeasonState state) {
        Objects.requireNonNull(state);
        if(state.phase()!=SeasonPhase.SEASON_FINISHED)throw new IllegalArgumentException("Season is not finished");
        int index=state.seasonIndex()+1;int absolute=state.rules().weeks()*(index-1)+1;
        var opened=openWeek(state,absolute,true);
        if(state.rules().largeWorld()) {
            var invited=LargeSeason.invitations(state.rules(),state.seed(),state.ranking(),List.of(),index,2);
            return new SeasonState(opened.world(),state.seed(),state.rules(),state.controlledClub(),1,SeasonState.phaseFor(opened.finance(),true,invited,1),Math.incrementExact(state.revision()),
                invited,state.ranking(),Optional.empty(),List.of(),List.of(),opened.finance(),List.of(),state.development(),state.developmentRules(),state.mapIds(),
                state.trainingOrders(),Optional.empty(),List.of(),false,index,opened.contracts(),state.retirements(),state.economy());
        }
        return new SeasonState(opened.world(),state.seed(),state.rules(),state.controlledClub(),1,SeasonState.phaseAfterOpen(opened.finance()),Math.incrementExact(state.revision()),
                List.of(TournamentPlanner.regular(index,1,state.world(),state.seed())),state.ranking(),Optional.empty(),List.of(),List.of(),opened.finance(),List.of(),state.development(),state.developmentRules(),state.mapIds(),
                state.trainingOrders(),Optional.empty(),List.of(),false,index,opened.contracts(),state.retirements(),state.economy());
    }
    /** Money, contracts and registration after the opening of one week. */
    private record Opened(io.github.unofficialret3.cssim.manager.world.WorldState world,ContractState contracts,FinanceState finance) { }
    /** Expires contracts and their registrations, projects the wages of the opening week from the remaining contracts and books all obligations.
     * Contracts are checked before any weekly duty; registration removal, projection and booking are published together by the caller. */
    private static Opened openWeek(SeasonState state,int absoluteWeek) { return openWeek(state,absoluteWeek,false); }
    /** As above; at a season start the sponsors are refreshed from the ranking first. */
    private static Opened openWeek(SeasonState state,int absoluteWeek,boolean seasonStart) {
        var world=state.world();var contracts=ContractService.expire(state.contracts(),absoluteWeek);
        for(var ended:ContractService.expiredBy(state.contracts(),absoluteWeek))
            if(world.ownerOf(ended.player()).equals(Optional.of(ended.club()))&&contracts.active().stream().noneMatch(c->c.player().equals(ended.player())&&c.club().equals(ended.club())))
                world=RosterService.unregisterForRepair(world,ended.club(),ended.player());
        if(seasonStart)contracts=SponsorService.refresh(contracts,state.world().clubs().stream().map(c->c.id()).toList(),state.ranking(),absoluteWeek,state.economy());
        var finance=FinanceService.openWeek(FinanceService.withIncome(FinanceService.withSalaries(state.finance(),ContractService.wages(contracts,absoluteWeek)),ContractService.income(contracts,absoluteWeek)),absoluteWeek,state.controlledClub(),state.rules().finance());
        return new Opened(world,contracts,finance);
    }
    /** Internal common edit boundary uses first BeginMatch, independent of result acceptance. */
    private static void requireTrainingBoundary(SeasonState state,int week) {
        if(state.controlledClub().isEmpty()||state.phase()!=SeasonPhase.MATCH_PENDING||state.trainingFrozen()||week!=state.week())
            throw new IllegalArgumentException("Training can only be planned before this week's first series");
    }
    /** Binds initial legacy placeholder maps to loaded content before preparing a career snapshot.
     * Existing map identities retain their exact values; new legacy aliases receive neutral knowledge.
     * Explicit targets must already resolve in the loaded pool, and an established pool cannot change.
     * @param state current immutable season
     * @param maps seven loaded map identities in content order
     * @return identical state if already bound, otherwise a season with reconciled development columns
     * @throws NullPointerException if state, maps or any map identity is null
     * @throws IllegalArgumentException if the pool is incomplete, unknown or conflicts with frozen training
     */
    public static SeasonState reconcileMapPool(SeasonState state,List<String> maps) {
        Objects.requireNonNull(state);maps=List.copyOf(maps);
        var development=reconcilePool(state,maps);if(development==state.development())return state;
        return new SeasonState(state.world(),state.seed(),state.rules(),state.controlledClub(),state.week(),state.phase(),state.revision(),state.tournaments(),state.ranking(),state.activeMatch(),state.results(),state.commands(),state.finance(),state.trainingPlans(),development,state.developmentRules(),maps,state.trainingOrders(),state.trainingWorld(),state.trainingCoaches(),state.trainingFrozen(),state.seasonIndex(),state.contracts(),state.retirements(),state.economy());
    }
    /** Restricts alias migration to unestablished legacy initialization, never arbitrary unknown maps. */
    private static DevelopmentState reconcilePool(SeasonState state,List<String> maps) {
        Objects.requireNonNull(maps);var old=state.development();
        if(maps.size()!=7||maps.stream().anyMatch(m->m==null||m.isBlank())||maps.stream().distinct().count()!=7)
            throw new IllegalArgumentException("Expected seven distinct loaded map identities");
        if(maps.equals(old.mapIds()))return old;
        if(state.trainingFrozen()||!old.reports().isEmpty()||state.commands().stream().anyMatch(c->c instanceof SeasonCommand.BeginMatch))
            throw new IllegalArgumentException("Cannot change the established career training pool");
        boolean sameIdentities=maps.containsAll(old.mapIds())&&old.mapIds().containsAll(maps);
        if(!sameIdentities&&!old.mapIds().equals(List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7")))
            throw new IllegalArgumentException("Unknown career map identity in loaded pool");
        for(var order:state.trainingOrders())if(order.absoluteWeek()==state.absoluteWeek())order.validate(state.world(),maps);
        var players=new ArrayList<PlayerDevelopment>();
        for(var p:old.players()) {
            var knowledge=new ArrayList<Double>();
            for(String map:maps) {int index=old.mapIds().indexOf(map);knowledge.add(index<0?50.0:p.mapKnowledge().get(index));}
            players.add(new PlayerDevelopment(p.id(),p.startAge(),p.startWeek(),p.targets(),knowledge,p.load(),p.morale()));
        }
        return new DevelopmentState(old.schemaVersion(),old.rulesHash(),old.worldSeed(),maps,players,old.reports());
    }
    /** Validates the career content against the frozen snapshot before beginning. */
    private static void validateSnapshot(SeasonState state,PreparedMatch p,DevelopmentState development,int expectedBestOf) {
        String hash=ManagerMatchAdapter.snapshotHash(p.fixtureId(),p.seed(),p.clubA(),p.clubB(),p.playerIds(),p.inputs());
        if(!hash.equals(p.snapshotHash())||p.inputs().setup().format().bestOf()!=expectedBestOf)throw new IllegalArgumentException("Invalid snapshot identity/format");
        if(!RosterService.ineligibleActive(state.world(),p.clubA()).isEmpty()||!RosterService.ineligibleActive(state.world(),p.clubB()).isEmpty())throw new IllegalArgumentException("Active selection contains an unregistered player");
        for(var club:List.of(p.clubA(),p.clubB()))for(var player:state.world().club(club).activeRoster())if(!ContractService.eligible(state.contracts(),club,player,state.absoluteWeek()))throw new IllegalArgumentException("Active player without an effective contract");
        var order=new ArrayList<>(state.world().club(p.clubA()).activeRoster());order.addAll(state.world().club(p.clubB()).activeRoster());
        if(!order.equals(new ArrayList<>(p.playerIds().values())))throw new IllegalArgumentException("Snapshot roster differs from world");
        for(var map:p.inputs().setup().mapPool())for(int i=0;i<10;i++) {
            var actor=map.players().get(i);var careerId=p.playerIds().get(actor.id());
            if(careerId==null||!careerId.equals(order.get(i)))throw new IllegalArgumentException("Snapshot local-to-career mapping differs from roster");
            int mapIndex=development.mapIds().indexOf(map.map().mapId().value());
            if(mapIndex<0||Double.compare(map.mapKnowledge().value(actor.id()),development.player(careerId).mapKnowledge().get(mapIndex))!=0)
                throw new IllegalArgumentException("Snapshot map knowledge differs from current career");
            var player=state.world().player(careerId);var club=state.world().club(i<5?p.clubA():p.clubB());
            if(!actor.attributes().equals(player.attributes())||!actor.disposition().equals(player.disposition())||actor.isDesignatedIgl()!=player.id().equals(club.designatedIgl())||!playerProfile(state,p,i).equals(map.tactics().profiles().get(actor.side())))throw new IllegalArgumentException("Snapshot player differs from world");
        }
    }
    /** Resolves explicit career caller style, never demo defaults. */
    private static io.github.unofficialret3.cssim.engine.igl.IglProfile playerProfile(SeasonState state,PreparedMatch p,int slot) { var club=state.world().club(slot<5?p.clubA():p.clubB());return state.world().player(club.designatedIgl()).iglProfile(); }
    /** Accepts a matching terminal outcome; duplicate identical result is a no-op.
     * @param state current official world
     * @param prepared original active snapshot
     * @param result completed engine outcome
     * @return atomically updated season
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if snapshot/result is inconsistent or conflicting
     */
    public static SeasonState complete(SeasonState state,PreparedMatch prepared,CompletedSeries result) {
        for(var old:state.results())if(old.fixtureId().equals(result.fixtureId())) { if(old.equals(result)&&prepared.snapshotHash().equals(result.snapshotHash()))return state;throw new IllegalArgumentException("Conflicting result"); }
        return apply(state,new SeasonCommand.FinishMatch("finish-"+prepared.fixtureId().value(),state.revision(),requireActive(state,prepared,result)));
    }
    /** Requires the exact active snapshot before any result computation. */
    private static CompletedSeries requireActive(SeasonState state,PreparedMatch p,CompletedSeries result) {
        if(state.phase()!=SeasonPhase.MATCH_RUNNING||!state.activeMatch().orElseThrow().equals(p)||!p.fixtureId().equals(result.fixtureId())||!p.snapshotHash().equals(result.snapshotHash()))throw new IllegalArgumentException("Unrelated result or snapshot");return result;
    }
    /** Large-world completion: the series belongs to one of several tournaments; the week ends when no series is due any more, and only then is development closed. */
    private static SeasonState completeLarge(SeasonState state,CompletedSeries result,io.github.unofficialret3.cssim.manager.ranking.RankingTable ranking,List<SeasonCommand> journal) {
        var before=state.tournamentOf(result.fixtureId()).orElseThrow(()->new IllegalArgumentException("Result of an unknown series"));
        var after=before.recordWinner(result.fixtureId(),result.winner());
        var tournaments=new ArrayList<>(state.tournaments());tournaments.set(tournaments.indexOf(before),after);
        var results=new ArrayList<>(state.results());results.add(result);var finance=state.finance();
        if(after.isFinished()&&!before.isFinished()) {
            var w=state.rules().world().orElseThrow();
            finance=FinanceService.settlePayouts(finance,after.id().value(),Prizes.payouts(after,Prizes.poolCents(w,after)),state.absoluteWeek());
        }
        boolean due=tournaments.stream().anyMatch(t->t.nextFixture(state.week()).isPresent());
        if(due)return state.replace(state.week(),SeasonPhase.MATCH_PENDING,tournaments,ranking,Optional.empty(),results,journal,finance);
        var thisWeek=new LinkedHashSet<FixtureId>();
        for(var t:tournaments)if(t.week()<=state.week()&&state.week()<=t.endWeek())for(var f:t.fixtures())if(t.weekOf(f)==state.week())thisWeek.add(f.id());
        var weeklyResults=results.stream().filter(r->thisWeek.contains(r.fixtureId())).toList();
        var weeklyOrders=state.trainingOrders().stream().filter(o->o.absoluteWeek()==state.absoluteWeek()).toList();
        var development=DevelopmentService.closeWeek(state.world(),state.trainingWorld().orElseThrow(),state.development(),weeklyOrders,weeklyResults,
                state.absoluteWeek(),state.seed(),state.developmentRules(),state.trainingCoaches(),state.retirements().stream().map(Retirement::player).collect(java.util.stream.Collectors.toSet()));
        boolean seasonOver=state.week()==state.rules().weeks();
        if(seasonOver&&tournaments.stream().anyMatch(t->!t.isFinished()))throw new IllegalStateException("The season's last week ended with an unfinished tournament");
        return state.settle(seasonOver?SeasonPhase.SEASON_FINISHED:SeasonPhase.TOURNAMENT_REPORT,tournaments,ranking,results,journal,finance,development);
    }
    /** Calculates all official updates before publishing the new state. */
    private static SeasonState completeWithJournal(SeasonState state,PreparedMatch p,CompletedSeries result,List<SeasonCommand> journal) {
        requireActive(state,p,result);var clubs=List.of(p.clubA(),p.clubB());
        int target=p.inputs().setup().format().mapsToWin();
        if(!clubs.contains(result.winner())||StrictMath.max(result.scoreA(),result.scoreB())!=target||StrictMath.min(result.scoreA(),result.scoreB())>=target||(result.scoreA()>result.scoreB())!=result.winner().equals(p.clubA()))throw new IllegalArgumentException("Invalid winner/score");
        if(!result.players().stream().map(CompletedSeries.PlayerResult::careerId).toList().equals(new ArrayList<>(p.playerIds().values())))throw new IllegalArgumentException("Wrong result roster");
        for(var player:result.players())if(!p.playerIds().get(player.stats().id()).equals(player.careerId())||player.stats().roundsPlayed()<1)throw new IllegalArgumentException("Wrong player statistics");
        var loser=result.winner().equals(p.clubA())?p.clubB():p.clubA();var ranking=state.ranking().apply(result.fixtureId(),result.winner(),loser).table();
        if(state.rules().largeWorld())return completeLarge(state,result,ranking,journal);
        var tournament=state.currentTournament().recordWinner(result.fixtureId(),result.winner());var tournaments=new ArrayList<>(state.tournaments());tournaments.set(tournaments.size()-1,tournament);
        var results=new ArrayList<>(state.results());results.add(result);
        var phase=tournament.isFinished()?(state.week()==4?SeasonPhase.SEASON_FINISHED:SeasonPhase.TOURNAMENT_REPORT):SeasonPhase.MATCH_PENDING;
        if(!tournament.isFinished())return state.replace(state.week(),phase,tournaments,ranking,Optional.empty(),results,journal,state.finance());
        var finance=FinanceService.settleTournament(state.finance(),tournament,state.rules().finance(),state.absoluteWeek());
        var fixtures=tournament.fixtures().stream().map(Fixture::id).toList();
        var weeklyResults=results.stream().filter(r->fixtures.contains(r.fixtureId())).toList();
        var weeklyOrders=state.trainingOrders().stream().filter(o->o.absoluteWeek()==state.absoluteWeek()).toList();
        var development=DevelopmentService.closeWeek(state.world(),state.trainingWorld().orElseThrow(),state.development(),weeklyOrders,weeklyResults,
                state.absoluteWeek(),state.seed(),state.developmentRules(),state.trainingCoaches(),state.retirements().stream().map(Retirement::player).collect(java.util.stream.Collectors.toSet()));
        return state.settle(phase,tournaments,ranking,results,journal,finance,development);
    }
}
