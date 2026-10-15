package io.github.unofficialret3.cssim.manager.contracts;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Shared real-engine fixtures: human club-01 whose first starter's contract ends after week one and who has a contracted bench player. */
final class ContractFixtures {
    static final ClubId HUMAN=new ClubId("club-01");
    static final CareerPlayerId EXPIRING=new CareerPlayerId("player-001");
    static final CareerPlayerId BENCH=new CareerPlayerId("bench-1");
    private static MatchInputs content;private static CareerState weekOne;
    private ContractFixtures() { }
    static synchronized MatchInputs content() throws Exception {
        if(content==null) { var base=MatchInputs.load("diagnostic",3);var s=base.setup();content=base.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,120,500_000))); }
        return content;
    }
    static List<String> maps() throws Exception { return content().setup().mapPool().stream().map(m->m.map().mapId().value()).toList(); }
    /** Fresh career at week one with the fixture world; nothing has been played. */
    static CareerState fresh() throws Exception {
        var rules=PrototypeRulesJson.bundled();var dev=DevelopmentRulesJson.bundled();
        var s=SeasonState.initial(42,rules,Optional.of(HUMAN),false,dev,maps());
        var players=new ArrayList<>(s.world().players());var src=players.getFirst();
        players.add(new CareerPlayer(BENCH,"Bench",src.age(),src.attributes(),src.disposition(),src.personality(),src.iglProfile()));
        var world=RosterService.register(new WorldState(s.world().clubs(),players),HUMAN,BENCH);
        var contracts=new ArrayList<PlayerContract>();
        for(var c:s.contracts().active())contracts.add(c.player().equals(EXPIRING)?new PlayerContract(c.id(),c.player(),c.club(),1,2,c.weeklyCents()):c);
        contracts.add(new PlayerContract("bench-contract",BENCH,HUMAN,1,9,100_000));
        var state=new SeasonState(world,s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),
            DevelopmentState.initial(world,s.seed(),maps(),dev),dev,maps(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen(),1,new ContractState(contracts,List.of()));
        return new CareerState(state,List.of(),List.of());
    }
    static CareerState playNext(CareerState c) throws Exception {
        var s=c.season();var fixture=s.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),content(),s.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-begin-"+fixture.id().value(),c.revision(),new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),s.revision(),prepared)));
        var session=new MatchSession(prepared.inputs(),fixture.seed());while(!session.engine().isFinished())session.advance(10_000,true);
        var result=ManagerMatchAdapter.complete(prepared,session);
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-finish-"+fixture.id().value(),c.revision(),new SeasonCommand.FinishMatch("finish-"+fixture.id().value(),c.season().revision(),result)));
    }
    /** Career after the whole first tournament, waiting for the week-two acknowledgement. */
    static synchronized CareerState weekOneDone() throws Exception {
        if(weekOne==null) { var c=fresh();for(int i=0;i<7;i++)c=playNext(c);weekOne=c; }
        return weekOne;
    }
    static CareerState nextWeek(CareerState c) {
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-week-"+c.clock().absoluteWeek(),c.revision(),new SeasonCommand.NextWeek("week-"+c.clock().absoluteWeek(),c.season().revision())));
    }
}
