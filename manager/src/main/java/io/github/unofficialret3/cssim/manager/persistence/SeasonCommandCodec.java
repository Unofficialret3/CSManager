package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.finance.BudgetAllocation;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.season.SeasonCommand;
import io.github.unofficialret3.cssim.manager.tournament.FixtureId;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
import static io.github.unofficialret3.cssim.manager.persistence.JsonCodec.*;
/** Codec of the accepted season input journal. A finished series is referenced by its fixture; its result is stored apart. */
public final class SeasonCommandCodec {
    /** Statics only. */
    private SeasonCommandCodec() { }
    /** Encodes one command.
     * @param c command
     * @return JSON-ready object
     */
    public static Map<String,Object> encode(SeasonCommand c) {
        return switch(c) {
            case SeasonCommand.BeginMatch x -> obj("type","BeginMatch","id",x.id(),"revision",x.revision(),"match",PreparedMatchCodec.encode(x.match()));
            case SeasonCommand.FinishMatch x -> obj("type","FinishMatch","id",x.id(),"revision",x.revision(),"fixture",x.result().fixtureId().value());
            case SeasonCommand.NextWeek x -> obj("type","NextWeek","id",x.id(),"revision",x.revision());
            case SeasonCommand.Reallocate x -> obj("type","Reallocate","id",x.id(),"revision",x.revision(),"club",x.club().value(),"transfers",x.allocation().transfers(),"salaries",x.allocation().salaries(),"operations",x.allocation().operations());
            case SeasonCommand.AcceptLoan x -> obj("type","AcceptLoan","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case SeasonCommand.DeclineLoan x -> obj("type","DeclineLoan","id",x.id(),"revision",x.revision(),"offer",x.offerId());
            case SeasonCommand.DevGrant x -> obj("type","DevGrant","id",x.id(),"revision",x.revision(),"club",x.club().value(),"cents",x.cents());
            case SeasonCommand.SetTraining x -> obj("type","SetTraining","id",x.id(),"revision",x.revision(),"plan",TrainingCodec.encodePlan(x.plan()));
            case SeasonCommand.SetTrainingOrder x -> obj("type","SetTrainingOrder","id",x.id(),"revision",x.revision(),"order",TrainingCodec.encodeOrder(x.order()));
            case SeasonCommand.DeclineInvitation x -> obj("type","DeclineInvitation","id",x.id(),"revision",x.revision(),"club",x.club().value(),"tournament",x.tournament().value());
            case SeasonCommand.SetLineup x -> obj("type","SetLineup","id",x.id(),"revision",x.revision(),"club",x.club().value(),"order",x.order().stream().map(CareerPlayerId::value).toList(),"igl",x.igl().value());
        };
    }
    /** Decodes one command.
     * @param v parsed JSON
     * @param base loaded content used to rebuild snapshots
     * @param results official results of the season by fixture, needed for finish commands
     * @return command
     * @throws IllegalArgumentException if shape is wrong, a referenced result is missing or a snapshot fails its hash
     */
    public static SeasonCommand decode(Object v,MatchInputs base,Map<FixtureId,CompletedSeries> results) { return decode(v,base,results,Map.of()); }
    /** Decodes one command, reusing snapshots that were already rebuilt (and verified) so that a season journal restores each snapshot once.
     * @param v parsed JSON
     * @param base loaded content used to rebuild snapshots that are not in {@code known}
     * @param results official results of the season by fixture, needed for finish commands
     * @param known verified snapshots by fixture; a begin command for one of them uses it as is
     * @return command
     * @throws IllegalArgumentException if shape is wrong, a referenced result is missing or a snapshot fails its hash
     */
    public static SeasonCommand decode(Object v,MatchInputs base,Map<FixtureId,CompletedSeries> results,Map<FixtureId,PreparedMatch> known) {
        if(!(v instanceof Map<?,?> probe))throw new IllegalArgumentException("Expected command object");
        String type=String.valueOf(probe.get("type"));
        return switch(type) {
            case "BeginMatch" -> { var m=exact(v,"type","id","revision","match");var fixture=new FixtureId(str(map(m,"match"),"fixture"));var cached=known.get(fixture);
                yield new SeasonCommand.BeginMatch(str(m,"id"),lng(m,"revision"),cached!=null?cached:PreparedMatchCodec.decode(m.get("match"),base)); }
            case "FinishMatch" -> { var m=exact(v,"type","id","revision","fixture");var r=results.get(new FixtureId(str(m,"fixture")));if(r==null)throw new IllegalArgumentException("Missing stored result for "+str(m,"fixture"));yield new SeasonCommand.FinishMatch(str(m,"id"),lng(m,"revision"),r); }
            case "NextWeek" -> { var m=exact(v,"type","id","revision");yield new SeasonCommand.NextWeek(str(m,"id"),lng(m,"revision")); }
            case "Reallocate" -> { var m=exact(v,"type","id","revision","club","transfers","salaries","operations");yield new SeasonCommand.Reallocate(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),new BudgetAllocation(lng(m,"transfers"),lng(m,"salaries"),lng(m,"operations"))); }
            case "AcceptLoan" -> { var m=exact(v,"type","id","revision","offer");yield new SeasonCommand.AcceptLoan(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "DeclineLoan" -> { var m=exact(v,"type","id","revision","offer");yield new SeasonCommand.DeclineLoan(str(m,"id"),lng(m,"revision"),str(m,"offer")); }
            case "DevGrant" -> { var m=exact(v,"type","id","revision","club","cents");yield new SeasonCommand.DevGrant(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),lng(m,"cents")); }
            case "SetTraining" -> { var m=exact(v,"type","id","revision","plan");yield new SeasonCommand.SetTraining(str(m,"id"),lng(m,"revision"),TrainingCodec.decodePlan(m.get("plan"))); }
            case "SetTrainingOrder" -> { var m=exact(v,"type","id","revision","order");yield new SeasonCommand.SetTrainingOrder(str(m,"id"),lng(m,"revision"),TrainingCodec.decodeOrder(m.get("order"))); }
            case "DeclineInvitation" -> { var m=exact(v,"type","id","revision","club","tournament");yield new SeasonCommand.DeclineInvitation(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),new io.github.unofficialret3.cssim.manager.tournament.TournamentId(str(m,"tournament"))); }
            case "SetLineup" -> { var m=exact(v,"type","id","revision","club","order","igl");yield new SeasonCommand.SetLineup(str(m,"id"),lng(m,"revision"),new ClubId(str(m,"club")),strings(m,"order").stream().map(CareerPlayerId::new).toList(),new CareerPlayerId(str(m,"igl"))); }
            default -> throw new IllegalArgumentException("Unknown season command type: "+type);
        };
    }
}
