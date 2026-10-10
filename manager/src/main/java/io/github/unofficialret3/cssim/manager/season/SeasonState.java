package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.match.*;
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
 */
public record SeasonState(WorldState world,long seed,PrototypeRules rules,Optional<ClubId> controlledClub,int week,SeasonPhase phase,long revision,List<TournamentState> tournaments,RankingTable ranking,Optional<PreparedMatch> activeMatch,List<CompletedSeries> results,List<SeasonCommand> commands) {
    /** Copies journals and validates the lifecycle boundary.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException for inconsistent phase, week or identities
     */
    public SeasonState {
        Objects.requireNonNull(world);Objects.requireNonNull(rules);Objects.requireNonNull(controlledClub);Objects.requireNonNull(phase);Objects.requireNonNull(ranking);Objects.requireNonNull(activeMatch);
        tournaments=List.copyOf(tournaments);results=List.copyOf(results);commands=List.copyOf(commands);controlledClub.ifPresent(world::club);
        if(week<1||week>4||revision<0||tournaments.size()!=week||activeMatch.isPresent()!=(phase==SeasonPhase.MATCH_RUNNING))throw new IllegalArgumentException("Invalid season phase");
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
    public static SeasonState initial(long seed,PrototypeRules rules,Optional<ClubId> controlledClub) {
        var world=WorldGenerator.generate(seed,rules);var ranking=RankingTable.initial(world.clubs().stream().map(Club::id).toList(),new RankingRules(rules.initialRating(),rules.rankingK(),rules.rankingScale()));
        return new SeasonState(world,seed,rules,controlledClub,1,SeasonPhase.MATCH_PENDING,0,List.of(TournamentPlanner.regular(1,world,seed)),ranking,Optional.empty(),List.of(),List.of());
    }
    /** Returns the frozen current tournament.
     * @return current week bracket
     */
    public TournamentState currentTournament() { return tournaments.getLast(); }
    /** Finds the next official series only at a pending boundary.
     * @return fixture if ready for start
     */
    public Optional<Fixture> nextFixture() { return phase==SeasonPhase.MATCH_PENDING?currentTournament().nextFixture():Optional.empty(); }
    /** Internal transitions preserve all unrelated world fields and increment once. */
    SeasonState replace(int newWeek,SeasonPhase newPhase,List<TournamentState> newTournaments,RankingTable newRanking,Optional<PreparedMatch> newActive,List<CompletedSeries> newResults,List<SeasonCommand> newCommands) {
        return new SeasonState(world,seed,rules,controlledClub,newWeek,newPhase,Math.incrementExact(revision),newTournaments,newRanking,newActive,newResults,newCommands);
    }
}
