package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EconomicRoundEngineTest {
    private static FullMatchSetup setup(int limit) {
        var map = GridMapLoader.load("""
                {"mapId":"repeated","cellSize":32,"width":14,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["............#."],
                "zoneLegend":{"T":"T_SPAWN","M":"MID","A":"A_SITE","B":"B_SITE","#":null,"O":"CT_SPAWN"},
                "zones":["TTTMMMAAABBB#O"]}
                """);
        var players = new ArrayList<RoundSetup.PlayerSetup>();
        for (int i=0;i<10;i++) players.add(new RoundSetup.PlayerSetup(new PlayerId(i), i<5?Side.T:Side.CT,
                map.cellCenter(new GridPosition(i<5?1:13,0)), Attributes.AVERAGE,Disposition.NEUTRAL,i==5));
        var slots = new ArrayList<GameplanSlot>();
        for(int i=0;i<5;i++) slots.add(new GameplanSlot("",new ZoneId("CT_SPAWN"),Optional.empty()));
        var definition = new GameplanDefinition("wait","1",map.mapId(),Side.CT,"wait",Set.of(TacticArchetype.DEFAULT),slots);
        var plan = new GameplanPlan("wait","1",map.mapId(),Side.CT,"wait",List.of(
                new GameplanPhase("start",definition,List.of(new PhaseTransition("done",new ElapsedRoundTicksAtLeast(100),TransitionKind.PRE_AGREED))),
                new GameplanPhase("done",definition,List.of())),"start");
        var tactics = new RoundTactics(List.of(plan),Map.of(Side.CT,new IglProfile(List.of(),0,0.8)),Optional.empty(),new RoleCatalog("none",Map.of()));
        var weapon = new WeaponDefinition("test","Test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,.01,1,1,1,600);
        var weights = AiWeightsLoader.load(java.nio.file.Path.of(System.getProperty("cssim.dataDir"),"ai_weights.json"));
        var round = new RoundSetup(map,weapon,players,Map.of(),weights,Map.of(),tactics);
        return new FullMatchSetup(new TeamRoster(new TeamId("alpha"),players.subList(0,5).stream().map(RoundSetup.PlayerSetup::id).toList()),
                new TeamRoster(new TeamId("bravo"),players.subList(5,10).stream().map(RoundSetup.PlayerSetup::id).toList()),
                List.of(round),new MatchFormat(1,12,3,300,limit));
    }

    private static final TeamId A=new TeamId("alpha"),B=new TeamId("bravo");
    private static PlayerId p(int id) { return new PlayerId(id); }
    private static EconomyRules rules() throws Exception {
        Path data=Path.of(System.getProperty("cssim.dataDir"));
        return EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),WeaponCatalogLoader.load(data.resolve("weapons.json")));
    }
    private static Engine engine(int rounds) throws Exception {
        return Engine.economyRounds(setup(10000),0,rounds,rules(),42);
    }
    private static void openBuy(Engine e,boolean first) {
        if(first) { assertInstanceOf(MatchStart.class,e.advanceToNextDecisionPoint());e.submit(new Acknowledge()); }
        assertInstanceOf(BuyStart.class,e.advanceToNextDecisionPoint());
    }
    private static void startTactics(Engine e) {
        assertInstanceOf(RoundStart.class,e.advanceToNextDecisionPoint());
        e.submit(e.roundContext(),A,new Acknowledge());e.submit(e.roundContext(),B,new Acknowledge());
    }
    private static void finish(Engine e) {
        for(int i=0;i<2000&&!e.round().isOver()&&!e.isFinished();i++) e.advanceOneTick();
        assertTrue(e.round().isOver());assertFalse(e.isAborted());
    }
    @Test void buyBarrierRejectsInvalidInputsWithoutTouchingEngineStateOrRng() throws Exception {
        var a=engine(1);var b=engine(1);
        assertThrows(IllegalStateException.class,()->a.submitPurchases(a.roundContext(),Map.of(A,List.of(),B,List.of())));
        openBuy(a,true);openBuy(b,true);var ledger=a.economy();String hash=a.state().eventStream().contentHash();
        assertThrows(IllegalStateException.class,()->a.submit(a.roundContext(),A,new Acknowledge()));
        assertThrows(IllegalStateException.class,a::advanceOneTick);
        assertThrows(IllegalArgumentException.class,()->a.submitPurchases(a.roundContext(),Map.of(
                A,List.of(new Purchase(p(0),p(0),Purchase.Kind.SMOKE,"")),
                B,List.of(new Purchase(p(5),p(5),Purchase.Kind.WEAPON,"awp")))));
        assertSame(ledger,a.economy());assertTrue(a.purchaseJournal().isEmpty());assertEquals(hash,a.state().eventStream().contentHash());
        assertEquals(a.state().rng().nextDouble(),b.state().rng().nextDouble());
        a.submitPurchases(a.roundContext(),Map.of(A,List.of(),B,List.of()));
        assertThrows(IllegalStateException.class,()->a.submitPurchases(a.roundContext(),Map.of(A,List.of(),B,List.of())));
    }
    @Test void boughtGrenadeIsConsumedOnceAndCarryComesFromActualSurvivors() throws Exception {
        var e=engine(2);openBuy(e,true);
        e.submitPurchases(e.roundContext(),Map.of(A,List.of(new Purchase(p(0),p(0),Purchase.Kind.WEAPON,"p250"),
                new Purchase(p(0),p(0),Purchase.Kind.SMOKE,"")),B,List.of()));startTactics(e);
        var player=e.round().players().getFirst();assertEquals("p250",player.loadout().orElseThrow().secondary());
        assertEquals(1,player.loadout().orElseThrow().smokes());
        assertThrows(IndexOutOfBoundsException.class,()->e.simulator().throwSmoke(p(0),new GridPosition(999,0)));
        assertEquals(1,player.loadout().orElseThrow().smokes());
        e.simulator().throwSmoke(p(0),new GridPosition(6,0));assertEquals(0,player.loadout().orElseThrow().smokes());
        int count=e.state().eventStream().events().size();
        assertThrows(IllegalStateException.class,()->e.simulator().throwSmoke(p(0),new GridPosition(6,0)));
        assertEquals(count,e.state().eventStream().events().size());
        assertThrows(IllegalStateException.class,()->e.simulator().throwMolotov(p(0),new GridPosition(6,0)));
        finish(e);assertEquals(EconomyLedger.Phase.SETTLED,e.economy().phase());
        assertTrue(e.state().eventStream().events().stream().anyMatch(BombPlanted.class::isInstance));
        assertEquals(4000,e.economy().account(p(0)).money()); // 800 - 300 - 300 + 300 plant + 3500 win
        openBuy(e,false);assertEquals(0,e.economy().account(p(0)).loadout().smokes());
        assertEquals("p250",e.economy().account(p(0)).loadout().secondary());
        e.submitPurchases(e.roundContext(),Map.of(A,List.of(new Purchase(p(0),p(0),Purchase.Kind.WEAPON,"ak_47")),B,List.of()));
        startTactics(e);assertEquals("ak_47",e.round().players().getFirst().loadout().orElseThrow().primary());
        finish(e);assertTrue(e.isFinished());
    }
    @Test void emptyBuysGiveNoFreeGrenadesAndAcceptedInputsReexecuteExactly() throws Exception {
        var original=engine(2);var replay=engine(2);
        for(int i=0;i<2;i++) {
            openBuy(original,i==0);original.submitPurchases(original.roundContext(),Map.of(A,List.of(),B,List.of()));
            startTactics(original);
            assertTrue(original.round().players().stream().allMatch(p->p.loadout().orElseThrow().smokes()==0&&p.loadout().orElseThrow().flashes()==0));
            finish(original);
            openBuy(replay,i==0);
            var batch=new LinkedHashMap<TeamId,List<Purchase>>();
            for(var input:original.purchaseJournal().subList(i*2,i*2+2)) batch.put(input.team(),input.purchases());
            replay.submitPurchases(replay.roundContext(),batch);replay.advanceToNextDecisionPoint();
            for(var input:original.matchJournal().subList(i*2,i*2+2)) replay.submit(input.context(),input.team(),input.decision());
            finish(replay);
        }
        assertFalse(original.state().eventStream().events().stream().anyMatch(UtilityThrown.class::isInstance));
        assertEquals(original.economy().entries(),replay.economy().entries());
        assertEquals(original.state().eventStream().contentHash(),replay.state().eventStream().contentHash());
        assertEquals(original.state().rng().nextDouble(),replay.state().rng().nextDouble());
    }
    @Test void actualDefuseActorReceivesThePersonalRewardAndTsReceive600Each() throws Exception {
        var original=setup(10000);var template=original.mapPool().getFirst();
        var players=template.players().stream().map(p->new RoundSetup.PlayerSetup(p.id(),p.side(),
                template.map().cellCenter(new GridPosition(6,0)),p.attributes(),p.disposition(),p.isDesignatedIgl())).toList();
        var round=new RoundSetup(template.map(),template.weapon(),players,Map.of(),template.aiWeights());
        var full=new FullMatchSetup(original.teamA(),original.teamB(),List.of(round),original.format());
        var data=Path.of(System.getProperty("cssim.dataDir"));
        // Isolate objective completion from deaths while using the real AI and purchase path.
        var catalog=WeaponCatalogLoader.load(data.resolve("weapons.json"));
        var harmless=catalog.weapons().stream().map(w->new WeaponDefinition(w.id(),w.name(),w.category(),w.purchaseSides(),
                w.price(),.001,w.armorPenetration(),w.rangeModifier(),w.headshotMultiplier(),w.roundsPerMinute())).toList();
        var rules=EconomyRules.load(data.resolve("match-rules/simulator-mr12-v2.json"),new WeaponCatalog("objective-test",harmless));
        var e=Engine.economyRounds(full,0,1,rules,42);openBuy(e,true);
        var kits=new ArrayList<Purchase>();for(int id=5;id<10;id++) kits.add(new Purchase(p(id),p(id),Purchase.Kind.KIT,""));
        e.submitPurchases(e.roundContext(),Map.of(A,List.of(),B,kits));startTactics(e);
        // This is an attribution/settlement fixture, not an autonomous defuse-policy test.
        // Use the real legal round interaction; the simulator owns completion/timing.
        e.round().startPlant(p(0));
        while (!(e.round().bomb().state() instanceof Planted)) e.advanceOneTick();
        var bomb=(Planted)e.round().bomb().state();
        // Roadmap §2.1-C: CTs no longer freeze on the first in-zone cell (their shared
        // spawn cell here), so wait until a CT actually stands on the planted cell (the
        // retake deadline rule guarantees one walks there) and start the legal defuse
        // for it, unless the real AI already started that same legal interaction itself.
        Player actor=null;
        while(actor==null && e.round().bomb().state() instanceof Planted && !e.round().isOver()) {
            actor=e.round().players().stream().filter(p->p.side()==Side.CT && p.alive()
                    &&template.map().gridPositionOf(p.mover().position()).equals(bomb.position())).findFirst().orElse(null);
            if(actor==null) e.advanceOneTick();
        }
        if(e.round().bomb().state() instanceof Planted) e.round().startDefuse(actor.id());
        finish(e);
        assertEquals(RoundEndReason.BOMB_DEFUSED,e.round().outcome().reason());
        var defuser=e.simulator().completedDefuser().orElseThrow();
        assertEquals(4200,e.economy().account(defuser).money()); // 800 - 400 kit + 3500 win + 300 defuse
        var plant=e.state().eventStream().events().stream().filter(BombPlanted.class::isInstance).map(BombPlanted.class::cast).findFirst().orElseThrow();
        for(int id=0;id<5;id++) assertEquals(p(id).equals(plant.player())?3600:3300,e.economy().account(p(id)).money());
        assertEquals(5,e.economy().entries().stream().filter(x->x.reason()==LedgerEntry.Reason.PLANTED_LOSS&&x.nominalDelta()==600).count());
    }

}
