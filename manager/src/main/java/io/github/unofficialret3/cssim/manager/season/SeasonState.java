package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.training.TrainingPlan;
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
 * @param trainingPlans at most one planning decision per week of the human club
 */
public record SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands,FinanceState finance,List<TrainingPlan> trainingPlans) {
    /** Copies journals and validates the lifecycle boundary.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for inconsistent phase, week or identities
     */
    public SeasonState {
        Objects.requireNonNull(world);Objects.requireNonNull(rules);Objects.requireNonNull(controlledClub);Objects.requireNonNull(phase);Objects.requireNonNull(ranking);Objects.requireNonNull(activeMatch);Objects.requireNonNull(finance);
        trainingPlans=List.copyOf(trainingPlans);tournaments=List.copyOf(tournaments);results=List.copyOf(results);commands=List.copyOf(commands);controlledClub.ifPresent(world::club);
        if(week<1||week>4||revision<0||tournaments.size()!=week||activeMatch.isPresent()!=(phase==SeasonPhase.MATCH_RUNNING))throw new IllegalArgumentException("Invalid season phase");
        if(finance.debt().isPresent()!=(phase==SeasonPhase.DEBT_DECISION)||finance.gameOver().isPresent()!=(phase==SeasonPhase.GAME_OVER)||finance.ledgers().size()!=world.clubs().size())throw new IllegalArgumentException("Finance state disagrees with phase");
        if(trainingPlans.stream().map(TrainingPlan::week).distinct().count()!=trainingPlans.size()||trainingPlans.stream().anyMatch(p->p.week()>week)||!trainingPlans.isEmpty()&&controlledClub.isEmpty())throw new IllegalArgumentException("Invalid training history");
        if(results.stream().map(CompletedSeries::fixtureId).distinct().count()!=results.size()||commands.stream().map(SeasonCommand::id).distinct().count()!=commands.size())throw new IllegalArgumentException("Duplicate season journal identity");
    }
    /** Creates the initial world and first weekly draw.
     * @param seed world seed
     * @param rules validated month rules
     * @param controlledClub human club if any
     * @return initial season
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if controlledClub is unknown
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
     */
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub,boolean devMode) {
        var world=WorldGenerator.generate(seed,rules);var ranking=RankingTable.initial(world.clubs().stream().map(Club::id).toList(),new RankingRules(rules.initialRating(),rules.rankingK(),rules.rankingScale()));
        var finance=FinanceService.openWeek(FinanceService.initial(world,rules.finance(),devMode),1,controlledClub,rules.finance());
        return new SeasonState(world,seed,rules,controlledClub,1,phaseAfterOpen(finance),0,List.of(TournamentPlanner.regular(1,world,seed)),ranking,Optional.empty(),List.of(),List.of(),finance,List.of());
    }
    /** Returns the frozen current tournament.
     * @return current week bracket
     */
    public TournamentState currentTournament() { return tournaments.getLast(); }
    /** Finds the next official series only at a pending boundary.
     * @return fixture if ready for start
     */
    public Optional<Fixture> nextFixture() { return phase==SeasonPhase.MATCH_PENDING?currentTournament().nextFixture():Optional.empty(); }
    /** Finds the frozen snapshot that was started for an official fixture.
     * @param fixture official fixture
     * @return snapshot from the accepted input journal
     */
    public Optional<PreparedMatch> preparedFor(FixtureId fixture) { return commands.stream().filter(c->c instanceof SeasonCommand.BeginMatch b&&b.match().fixtureId().equals(fixture)).map(c->((SeasonCommand.BeginMatch)c).match()).findFirst(); }
    /** Phase implied by the money state right after a week opens. */
    static SeasonPhase phaseAfterOpen(FinanceState finance) { return finance.debt().isPresent()?SeasonPhase.DEBT_DECISION:finance.gameOver().isPresent()?SeasonPhase.GAME_OVER:SeasonPhase.MATCH_PENDING; }
    /** Internal transitions preserve all unrelated world fields and increment once. */
    SeasonState replace(int newWeek,SeasonPhase newPhase,List<TournamentState> newTournaments,RankingTable newRanking,Optional<PreparedMatch> newActive,List<CompletedSeries> newResults,List<SeasonCommand> newCommands,FinanceState newFinance) {
        return new SeasonState(world,seed,rules,controlledClub,newWeek,newPhase,Math.incrementExact(revision),newTournaments,newRanking,newActive,newResults,newCommands,newFinance,trainingPlans);
    }
    /** Replaces world or training history in one revisioned step, keeping every other field. */
    SeasonState replaceHuman(WorldState newWorld,List<TrainingPlan> newPlans,List<SeasonCommand> newCommands) {
        return new SeasonState(newWorld,seed,rules,controlledClub,week,phase,Math.incrementExact(revision),tournaments,ranking,activeMatch,results,newCommands,finance,newPlans);
    }
    /** Reports the training plan of a week.
     * @param forWeek calendar week
     * @return decision if the human club made one
     */
    public Optional<TrainingPlan> trainingPlan(int forWeek) { return trainingPlans.stream().filter(p->p.week()==forWeek).findFirst(); }
}
