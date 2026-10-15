package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.data.PrototypeRules;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRules;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Immutable multi-season career: the running season, archived finished seasons and lifecycle journal.
 * @param season current season, including world, money, ranking and development
 * @param archive finished seasons in order; immutable evidence
 * @param commands accepted career-level commands (season changes of season commands live in the season journal)
 */
public record CareerState(SeasonState season,List<SeasonReport> archive,List<CareerCommand> commands) {
    /** Copies journals and validates that the archive covers exactly the completed seasons.
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the archive disagrees with the season index or career command ids repeat
     */
    public CareerState {
        Objects.requireNonNull(season);archive=List.copyOf(archive);commands=List.copyOf(commands);
        if(archive.size()!=season.seasonIndex()-1||commands.stream().map(CareerCommand::id).distinct().count()!=commands.size())throw new IllegalArgumentException("Inconsistent career state");
    }
    /** Starts the first season of a career.
     * @param seed world seed
     * @param rules validated prototype rules
     * @param human human club if any
     * @param developmentRules frozen development coefficients
     * @param mapIds seven loaded map identities in content order
     * @return career at season one, week one
     * @throws NullPointerException if input is null
     * @throws IllegalArgumentException if the club or map pool is invalid
     */
    public static CareerState initial(long seed,PrototypeRules rules,Optional<ClubId> human,DevelopmentRules developmentRules,List<String> mapIds) {
        return new CareerState(SeasonState.initial(seed,rules,human,false,developmentRules,mapIds),List.of(),List.of());
    }
    /** Returns the accepted revision, shared with the current season so it keeps running across seasons.
     * @return revision
     */
    public long revision() { return season.revision(); }
    /** Returns the current career time.
     * @return clock of the current season week; unchanged during the transfer window
     */
    public CareerClock clock() { return CareerClock.of(season.seasonIndex(),season.week()); }
    /** Derives the career decision boundary.
     * @return phase implied by the season
     */
    public CareerPhase phase() {
        return season.phase()==SeasonPhase.GAME_OVER?CareerPhase.GAME_OVER:season.phase()==SeasonPhase.SEASON_FINISHED?CareerPhase.TRANSFER_WINDOW:CareerPhase.IN_SEASON;
    }
    /** Internal transition helper restricted to the coordinator and tests of this package.
     * @param replacement new season
     * @return career with the same archive and journal
     */
    CareerState withSeason(SeasonState replacement) { return new CareerState(replacement,archive,commands); }
}
