package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.world.Club;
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
                validateSnapshot(state,p);
                yield state.replace(state.week(),SeasonPhase.MATCH_RUNNING,state.tournaments(),state.ranking(),Optional.of(p),state.results(),journal,state.finance());
            }
            case SeasonCommand.FinishMatch finish -> completeWithJournal(state,state.activeMatch().orElseThrow(()->new IllegalArgumentException("No active match")),finish.result(),journal);
            case SeasonCommand.NextWeek ignored -> {
                if(state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.currentTournament().isFinished()||state.week()>=4)throw new IllegalArgumentException("Cannot start another week");
                int week=state.week()+1;var tournaments=new ArrayList<>(state.tournaments());tournaments.add(week==4?TournamentPlanner.major(state.ranking(),state.world(),state.seed()):TournamentPlanner.regular(week,state.world(),state.seed()));
                var finance=FinanceService.openWeek(state.finance(),week,state.controlledClub(),state.rules().finance());
                yield state.replace(week,SeasonState.phaseAfterOpen(finance),tournaments,state.ranking(),Optional.empty(),state.results(),journal,finance);
            }
            case SeasonCommand.Reallocate move -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.controlledClub().equals(Optional.of(move.club())))throw new IllegalArgumentException("Budget cannot be changed now");
                yield state.replace(state.week(),state.phase(),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,FinanceService.reallocate(state.finance(),move.club(),move.allocation()));
            }
            case SeasonCommand.AcceptLoan accept -> {
                if(state.phase()!=SeasonPhase.DEBT_DECISION)throw new IllegalArgumentException("No debt decision open");
                var finance=FinanceService.acceptLoan(state.finance(),state.finance().debt().orElseThrow().club(),accept.offerId(),state.week());
                yield state.replace(state.week(),SeasonState.phaseAfterOpen(finance),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,finance);
            }
            case SeasonCommand.DeclineLoan decline -> {
                if(state.phase()!=SeasonPhase.DEBT_DECISION)throw new IllegalArgumentException("No debt decision open");
                var finance=FinanceService.declineLoan(state.finance(),state.finance().debt().orElseThrow().club(),decline.offerId());
                yield state.replace(state.week(),SeasonState.phaseAfterOpen(finance),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,finance);
            }
            case SeasonCommand.SetTraining set -> {
                if(state.controlledClub().isEmpty()||state.phase()!=SeasonPhase.MATCH_PENDING||state.currentTournament().fixtures().stream().anyMatch(f->f.winner().isPresent())||set.plan().week()!=state.week())throw new IllegalArgumentException("Training can only be planned for this week before its first series");
                var plans=new ArrayList<>(state.trainingPlans());plans.removeIf(p->p.week()==set.plan().week());plans.add(set.plan());
                yield state.replaceHuman(state.world(),plans,journal);
            }
            case SeasonCommand.SetLineup lineup -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT||!state.controlledClub().equals(Optional.of(lineup.club())))throw new IllegalArgumentException("Lineup cannot be changed now");
                var old=state.world().club(lineup.club());
                yield state.replaceHuman(state.world().withClub(new Club(old.id(),old.name(),lineup.order(),lineup.igl())),state.trainingPlans(),journal);
            }
            case SeasonCommand.DevGrant grant -> {
                if(state.phase()!=SeasonPhase.MATCH_PENDING&&state.phase()!=SeasonPhase.TOURNAMENT_REPORT)throw new IllegalArgumentException("Developer money cannot be granted now");
                yield state.replace(state.week(),state.phase(),state.tournaments(),state.ranking(),Optional.empty(),state.results(),journal,FinanceService.devGrant(state.finance(),state.week(),grant.club(),grant.cents(),"dev-"+grant.id()));
            }
        };
    }
    /** Validates the career content against the frozen snapshot before beginning. */
    private static void validateSnapshot(SeasonState state,PreparedMatch p) {
        String hash=ManagerMatchAdapter.snapshotHash(p.fixtureId(),p.seed(),p.clubA(),p.clubB(),p.playerIds(),p.inputs());
        if(!hash.equals(p.snapshotHash())||p.inputs().setup().format().bestOf()!=state.rules().bestOf())throw new IllegalArgumentException("Invalid snapshot identity/format");
        var order=new ArrayList<>(state.world().club(p.clubA()).activeRoster());order.addAll(state.world().club(p.clubB()).activeRoster());
        if(!order.equals(new ArrayList<>(p.playerIds().values())))throw new IllegalArgumentException("Snapshot roster differs from world");
        for(var map:p.inputs().setup().mapPool())for(int i=0;i<10;i++) {
            var actor=map.players().get(i);var player=state.world().player(order.get(i));var club=state.world().club(i<5?p.clubA():p.clubB());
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
    /** Calculates all official updates before publishing the new state. */
    private static SeasonState completeWithJournal(SeasonState state,PreparedMatch p,CompletedSeries result,List<SeasonCommand> journal) {
        requireActive(state,p,result);var clubs=List.of(p.clubA(),p.clubB());
        int target=p.inputs().setup().format().mapsToWin();
        if(!clubs.contains(result.winner())||StrictMath.max(result.scoreA(),result.scoreB())!=target||StrictMath.min(result.scoreA(),result.scoreB())>=target||(result.scoreA()>result.scoreB())!=result.winner().equals(p.clubA()))throw new IllegalArgumentException("Invalid winner/score");
        if(!result.players().stream().map(CompletedSeries.PlayerResult::careerId).toList().equals(new ArrayList<>(p.playerIds().values())))throw new IllegalArgumentException("Wrong result roster");
        for(var player:result.players())if(!p.playerIds().get(player.stats().id()).equals(player.careerId())||player.stats().roundsPlayed()<1)throw new IllegalArgumentException("Wrong player statistics");
        var loser=result.winner().equals(p.clubA())?p.clubB():p.clubA();var ranking=state.ranking().apply(result.fixtureId(),result.winner(),loser).table();
        var tournament=state.currentTournament().recordWinner(result.fixtureId(),result.winner());var tournaments=new ArrayList<>(state.tournaments());tournaments.set(tournaments.size()-1,tournament);
        var results=new ArrayList<>(state.results());results.add(result);
        var phase=tournament.isFinished()?(state.week()==4?SeasonPhase.SEASON_FINISHED:SeasonPhase.TOURNAMENT_REPORT):SeasonPhase.MATCH_PENDING;
        var finance=tournament.isFinished()?FinanceService.settleTournament(state.finance(),tournament,state.rules().finance()):state.finance();
        return state.replace(state.week(),phase,tournaments,ranking,Optional.empty(),results,journal,finance);
    }
}
