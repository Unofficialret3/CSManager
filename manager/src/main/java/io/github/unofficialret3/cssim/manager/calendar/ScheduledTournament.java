package io.github.unofficialret3.cssim.manager.calendar;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Kind;
import java.util.Locale;
/** One entry of the season calendar before its field is invited.
 * @param week first calendar week
 * @param kind format; never a legacy bracket
 * @param tier host tier, or -1 for the Major
 * @param block calendar block, 0 = block A (weekend)
 */
public record ScheduledTournament(int week,Kind kind,int tier,int block) {
    /** Validates the entry.
     * @throws NullPointerException if kind is null
     * @throws IllegalArgumentException if the format is legacy, the week or block is invalid or the tier does not match the format
     */
    public ScheduledTournament { if(kind.legacy()||week<1||block<0||block>1||(kind==Kind.MAJOR)!=(tier==-1)||tier<-1)throw new IllegalArgumentException("Invalid scheduled tournament"); }
    /** Builds the stable identity of the tournament in a season.
     * @param seasonIndex one-based season
     * @return identity such as {@code s2/w05-std-t1} or {@code s2/major}
     */
    public TournamentId id(int seasonIndex) {
        String k=switch(kind) { case STANDARD->"std";case BIG16->"big16";case BIG24->"big24";default->"major"; };
        return new TournamentId(kind==Kind.MAJOR?"s"+seasonIndex+"/major":String.format(Locale.ROOT,"s%d/w%02d-%s-t%d",seasonIndex,week,k,tier));
    }
}
