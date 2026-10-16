package io.github.unofficialret3.cssim.manager.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import io.github.unofficialret3.cssim.manager.finance.FinanceRules;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import java.util.*;
/** Real states for codec tests: the transfer windows of a scripted funded two-season career (real engine, shortened series) plus a debt and a game-over state. Cached per JVM. */
public final class CodecFixtures {
    private static List<CareerState> windows;
    private CodecFixtures() { }
    /** Captures the career at the end of each of two seasons, after the scripted first-window market actions.
     * @return states in order (season 1 window, season 2 window)
     * @throws Exception if the engine content cannot be loaded
     */
    public static synchronized List<CareerState> windows() throws Exception {
        if(windows==null) {
            var captured=new ArrayList<CareerState>();
            CareerRunner.run(42,ScriptedMarket.fundedCard(),ScriptedMarket.shortInputs(),2,r->{ },c-> { var after=ScriptedMarket.firstWindow(c);captured.add(after);return after; });
            windows=List.copyOf(captured);
        }
        return windows;
    }
    /** A fresh career with the given human club.
     * @param human controlled club or empty
     * @return week-one career
     * @throws Exception if rules are unreadable
     */
    public static CareerState fresh(Optional<ClubId> human) throws Exception {
        var maps=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
        return CareerState.initial(42,PrototypeRulesJson.bundled(),human,DevelopmentRulesJson.bundled(),maps);
    }
    /** A career that starts in an open debt decision (no start cash).
     * @return career at DEBT_DECISION
     * @throws Exception if rules are unreadable
     */
    public static CareerState inDebt() throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        var broke=new PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new FinanceRules(0,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,0,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
        var human=SeasonState.initial(42,broke,Optional.empty()).world().clubs().getFirst().id();
        return CareerState.initial(42,broke,Optional.of(human),DevelopmentRulesJson.bundled(),List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7"),io.github.unofficialret3.cssim.manager.contracts.EconomyRules.none());
    }
    /** The debt career after declining the loan.
     * @return career at GAME_OVER
     * @throws Exception if rules are unreadable
     */
    public static CareerState gameOver() throws Exception {
        var c=inDebt();var offer=c.season().finance().debt().orElseThrow().offer().orElseThrow().id();
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("decline",c.revision(),new SeasonCommand.DeclineLoan("d",c.season().revision(),offer)));
    }
}
