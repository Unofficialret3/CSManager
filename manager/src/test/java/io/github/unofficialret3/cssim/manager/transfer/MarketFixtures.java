package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Market fixtures: twelve explicit free agents (mean skill 60, ambition 50); engine-free week-one careers and a cached real-engine transfer window. */
final class MarketFixtures {
    static final List<String> MAPS=List.of("Map1","Map2","Map3","Map4","Map5","Map6","Map7");
    private static CareerState window;private static MatchInputs content;
    private MarketFixtures() { }
    static CareerPlayerId fa(int n) { return new CareerPlayerId(String.format("free-agent-%02d",n)); }
    static ClubId club(int n) { return new ClubId(String.format("club-%02d",n)); }
    static CareerPlayer freeAgent(int n,double skill,double ambition) {
        return new CareerPlayer(fa(n),"Free Agent "+n,20,new Attributes(skill,skill,skill,skill,skill,skill,skill,skill,skill,skill),new Disposition(0,0,0),new Personality(50,50,ambition),IglProfile.NEUTRAL);
    }
    /** Week one, nothing played, human club optional, twelve free agents on the market. */
    static CareerState career(Optional<ClubId> human) throws Exception { return career(human,PrototypeRulesJson.bundled()); }
    /** FUNDED test card: 100,000.00 cash per club so that roster-limit tests are not decided by liquidity. */
    static CareerState careerFunded(Optional<ClubId> human) throws Exception {
        var b=PrototypeRulesJson.bundled();var f=b.finance();
        return career(human,new io.github.unofficialret3.cssim.manager.data.PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new io.github.unofficialret3.cssim.manager.finance.FinanceRules(10_000_000,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),4_000_000,4_000_000,2_000_000,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks())));
    }
    static CareerState career(Optional<ClubId> human,io.github.unofficialret3.cssim.manager.data.PrototypeRules rules) throws Exception {
        var market=new ArrayList<CareerPlayer>();for(int n=1;n<=12;n++)market.add(freeAgent(n,60,50));
        return career(human,rules,market);
    }
    /** Week-one career with an explicit free-agent market; {@code funded} selects the funded card. */
    static CareerState careerWith(Optional<ClubId> human,boolean funded,List<CareerPlayer> market) throws Exception {
        return career(human,funded?careerFunded(human).season().rules():PrototypeRulesJson.bundled(),market);
    }
    static CareerState career(Optional<ClubId> human,io.github.unofficialret3.cssim.manager.data.PrototypeRules rules,List<CareerPlayer> market) throws Exception {
        var dev=DevelopmentRulesJson.bundled();var s=SeasonState.initial(42,rules,human,false,dev,MAPS);
        var players=new ArrayList<>(s.world().players().subList(0,40));players.addAll(market);
        var world=new WorldState(s.world().clubs(),players);
        return new CareerState(rebuilt(s,world,s.contracts(),s.finance()),List.of(),List.of());
    }
    /** Rebuilds a season around a replaced world, contracts and finance, regenerating development membership. */
    static SeasonState rebuilt(SeasonState s,WorldState world,io.github.unofficialret3.cssim.manager.contracts.ContractState contracts,io.github.unofficialret3.cssim.manager.finance.FinanceState finance) throws Exception {
        var dev=s.world().players().equals(world.players())?s.development():DevelopmentState.initial(world,s.seed(),s.mapIds(),s.developmentRules());
        return new SeasonState(world,s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),finance,s.trainingPlans(),dev,s.developmentRules(),s.mapIds(),s.trainingOrders(),s.trainingWorld(),s.trainingCoaches(),s.trainingFrozen(),s.seasonIndex(),contracts);
    }
    static synchronized MatchInputs content() throws Exception {
        if(content==null) { var base=MatchInputs.load("diagnostic",3);var st=base.setup();content=base.withSetup(new FullMatchSetup(st.teamA(),st.teamB(),st.mapPool(),new MatchFormat(3,1,1,120,500_000))); }
        return content;
    }
    /** Real-engine transfer window after season one with the same twelve free agents; cached because it plays 28 series. */
    static synchronized CareerState window() throws Exception {
        if(window!=null)return window;
        var maps=content().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var dev=DevelopmentRulesJson.bundled();var s0=SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),false,dev,maps);
        var players=new ArrayList<>(s0.world().players().subList(0,40));for(int n=1;n<=12;n++)players.add(freeAgent(n,60,50));
        var c=new CareerState(rebuilt(s0,new WorldState(s0.world().clubs(),players),s0.contracts(),s0.finance()),List.of(),List.of());
        for(int w=1;w<=4;w++) {
            for(int i=0;i<7;i++)c=playNext(c);
            if(w<4)c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-week-"+c.clock().absoluteWeek(),c.revision(),new SeasonCommand.NextWeek("week-"+c.clock().absoluteWeek(),c.season().revision())));
        }
        return window=c;
    }
    static CareerState playNext(CareerState c) throws Exception {
        var s=c.season();var fixture=s.nextFixture().orElseThrow();
        var prepared=ManagerMatchAdapter.prepare(s.world(),s.development(),fixture,s.controlledClub(),content(),s.revision());
        c=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-begin-"+fixture.id().value(),c.revision(),new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),s.revision(),prepared)));
        var session=new MatchSession(prepared.inputs(),fixture.seed());while(!session.engine().isFinished())session.advance(10_000,true);
        var result=ManagerMatchAdapter.complete(prepared,session);
        return CareerCoordinator.apply(c,new CareerCommand.ApplySeason("c-finish-"+fixture.id().value(),c.revision(),new SeasonCommand.FinishMatch("finish-"+fixture.id().value(),c.season().revision(),result)));
    }
    static ContractOffer offer(String id,ClubId buyer,CareerPlayerId player,long wage,int weeks,CareerState c) {
        int w=c.clock().absoluteWeek();return new ContractOffer(id,buyer,player,wage,weeks,Optional.empty(),0,w,w+1,c.revision());
    }
    /** Builds an offer against the current state and submits it, so chained submissions keep matching provenance. */
    static CareerState send(CareerState c,String id,ClubId buyer,CareerPlayerId player,long wage,int weeks) { return submit(c,offer(id,buyer,player,wage,weeks,c)); }
    static CareerState submit(CareerState c,ContractOffer o) { return CareerCoordinator.apply(c,new CareerCommand.SubmitOffer("submit-"+o.id(),c.revision(),o)); }
    static CareerState resolve(CareerState c,String id) { return CareerCoordinator.apply(c,new CareerCommand.ResolveOffers(id,c.revision())); }
}
