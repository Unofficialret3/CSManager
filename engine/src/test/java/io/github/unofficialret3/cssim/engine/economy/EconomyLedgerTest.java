package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EconomyLedgerTest {
    private static final TeamId A=new TeamId("alpha"),B=new TeamId("bravo");
    private static final TeamRoster TA=new TeamRoster(A,ids(0,5)),TB=new TeamRoster(B,ids(5,10));
    private static PlayerId p(int id) { return new PlayerId(id); }
    private static List<PlayerId> ids(int from,int to) {
        var result=new ArrayList<PlayerId>();for(int i=from;i<to;i++) result.add(p(i));return result;
    }
    private static String json() throws Exception { return Files.readString(Path.of(System.getProperty("cssim.dataDir"),"match-rules/simulator-mr12-v2.json")); }
    private static WeaponCatalog weapons() { return WeaponCatalogLoader.load(Path.of(System.getProperty("cssim.dataDir"),"weapons.json")); }
    private static EconomyRules rules(int start) throws Exception {
        return EconomyRules.load(json().replace("\"startMoney\": 800","\"startMoney\": "+start),weapons());
    }
    private static EconomyLedger start(int cash) throws Exception {
        return EconomyLedger.start(rules(cash),TA,TB,new RoundContext(0,0,0,new SideAssignment(A,B)));
    }
    private static EconomyLedger live(EconomyLedger state) { return state.buy(state.context(),Map.of(A,List.of(),B,List.of())); }
    private static RoundEconomyFacts.Death world(int id) {
        return new RoundEconomyFacts.Death(p(id),Optional.empty(),RoundEconomyFacts.DeathKind.ENVIRONMENT,"");
    }
    private static RoundEconomyFacts elimination(Side winner) {
        var deaths=new ArrayList<RoundEconomyFacts.Death>();for(var id:ids(winner==Side.T?5:0,winner==Side.T?10:5)) deaths.add(world(id.value()));
        return new RoundEconomyFacts(new RoundOutcome(winner,RoundEndReason.ELIMINATION),deaths,Optional.empty(),Optional.empty(),ids(winner==Side.T?0:5,winner==Side.T?5:10));
    }
    private static EconomyLedger next(EconomyLedger state,List<PlayerId> survivors) {
        var carry=new LinkedHashMap<PlayerId,Loadout>();for(var id:survivors) carry.put(id,state.account(id).loadout());
        return state.nextRound(new RoundContext(0,state.context().roundIndex()+1,state.context().startTick()+100,state.context().sides()),EconomyLedger.Reset.NONE,carry);
    }
    private static Purchase item(int id,Purchase.Kind kind) { return new Purchase(p(id),p(id),kind,""); }
    private static Purchase gun(int payer,int recipient,String weapon) { return new Purchase(p(payer),p(recipient),Purchase.Kind.WEAPON,weapon); }
    private static void reconciles(EconomyLedger state) {
        Map<PlayerId,Integer> balances=new LinkedHashMap<>();
        for(var entry:state.entries()) {
            int before=balances.getOrDefault(entry.player(),0);
            assertEquals(entry.balance(),before+entry.appliedDelta());balances.put(entry.player(),entry.balance());
        }
        for(var account:state.accounts()) assertEquals(account.money(),balances.get(account.player()));
    }

    @Test void lossLadderAndWinRecoveryUsePreAwardTier() throws Exception {
        var state=start(800);int expected=800;int[] awards={1900,2400,2900,3400,3400};
        for(int award:awards) {
            state=live(state);state=state.settle(state.context(),elimination(Side.CT));expected+=award;
            assertEquals(expected,state.account(p(0)).money());state=next(state,ids(5,10));
        }
        assertEquals(4,state.lossIndex(A));
        state=live(state);state=state.settle(state.context(),elimination(Side.T));
        assertEquals(3,state.lossIndex(A));reconciles(state);
    }
    @Test void plantedLossAndDefusePersonalAwardsAreIndependent() throws Exception {
        var state=live(start(800));
        var facts=new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.BOMB_DEFUSED),List.of(),Optional.of(p(0)),Optional.of(p(5)),ids(0,10));
        state=state.settle(state.context(),facts);
        assertEquals(3600,state.account(p(0)).money());assertEquals(3300,state.account(p(1)).money());
        assertEquals(4600,state.account(p(5)).money());assertEquals(4300,state.account(p(6)).money());reconciles(state);
        var settled=state;assertThrows(IllegalStateException.class,()->settled.settle(settled.context(),facts));
    }
    @Test void timeoutExcludesOnlyLivingTAndStillAdvancesTeamLossTier() throws Exception {
        var state=live(start(800));
        state=state.settle(state.context(),new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.TIME_EXPIRED),
                List.of(world(0)),Optional.empty(),Optional.empty(),ids(1,10)));
        assertEquals(2700,state.account(p(0)).money());assertEquals(800,state.account(p(1)).money());
        assertEquals(4050,state.account(p(5)).money());assertEquals(2,state.lossIndex(A));
        assertEquals(4,state.entries().stream().filter(e->e.reason()==LedgerEntry.Reason.TIMEOUT_EXCLUDED).count());reconciles(state);
    }
    @Test void killOverridePrecedenceAndCapAreAuditable() throws Exception {
        var rules=rules(800);assertEquals(100,rules.killReward("awp"));assertEquals(300,rules.killReward("p90"));
        assertEquals(600,rules.killReward("mp9"));assertEquals(300,rules.killReward("ak_47"));
        var state=live(start(15900));var deaths=new ArrayList<>(elimination(Side.T).deaths());
        deaths.set(0,new RoundEconomyFacts.Death(p(5),Optional.of(p(0)),RoundEconomyFacts.DeathKind.FIREARM,"ak_47"));
        state=state.settle(state.context(),new RoundEconomyFacts(new RoundOutcome(Side.T,RoundEndReason.ELIMINATION),deaths,Optional.empty(),Optional.empty(),ids(0,5)));
        var kill=state.entries().stream().filter(e->e.reason()==LedgerEntry.Reason.KILL).findFirst().orElseThrow();
        assertEquals(300,kill.nominalDelta());assertEquals(100,kill.appliedDelta());assertEquals(16000,kill.balance());
        assertTrue(state.entries().stream().anyMatch(e->e.player().equals(p(0))&&e.reason()==LedgerEntry.Reason.WIN&&e.appliedDelta()==0));reconciles(state);
    }
    @Test void teamkillFloorAndPosthumousFireAreNotNormalFirearmKills() throws Exception {
        var state=live(start(100));var deaths=List.of(
                new RoundEconomyFacts.Death(p(1),Optional.of(p(0)),RoundEconomyFacts.DeathKind.FIREARM,"ak_47"),
                world(0),new RoundEconomyFacts.Death(p(5),Optional.of(p(0)),RoundEconomyFacts.DeathKind.FIRE,""));
        state=state.settle(state.context(),new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.TIME_EXPIRED),deaths,
                Optional.empty(),Optional.empty(),List.of(p(2),p(3),p(4),p(6),p(7),p(8),p(9))));
        var penalty=state.entries().stream().filter(e->e.reason()==LedgerEntry.Reason.TEAM_KILL).findFirst().orElseThrow();
        assertEquals(-300,penalty.nominalDelta());assertEquals(-100,penalty.appliedDelta());
        assertEquals(2200,state.account(p(0)).money());reconciles(state);
    }
    @Test void malformedFactsAndDuplicateDeathsDoNotSettle() throws Exception {
        var state=live(start(800));var original=state.entries();
        var invalid=List.of(
            new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.TIME_EXPIRED),List.of(world(0),world(0)),Optional.empty(),Optional.empty(),ids(1,10)),
            new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.BOMB_DEFUSED),List.of(),Optional.of(p(0)),Optional.empty(),ids(0,10)),
            new RoundEconomyFacts(new RoundOutcome(Side.T,RoundEndReason.ELIMINATION),List.of(),Optional.empty(),Optional.empty(),ids(0,10)),
            new RoundEconomyFacts(new RoundOutcome(Side.CT,RoundEndReason.TIME_EXPIRED),List.of(),Optional.empty(),Optional.empty(),ids(0,9)));
        for(var facts:invalid) assertThrows(IllegalArgumentException.class,()->state.settle(state.context(),facts));
        assertEquals(EconomyLedger.Phase.LIVE,state.phase());assertEquals(original,state.entries());
    }
    @Test void teamGiftUsesPayerFundsAndCanonicalTeamOrder() throws Exception {
        var before=start(16000);
        var a=List.of(gun(0,1,"ak_47"));var b=List.of(gun(5,6,"m4a4"));
        var forward=new LinkedHashMap<TeamId,List<Purchase>>();forward.put(A,a);forward.put(B,b);
        var reverse=new LinkedHashMap<TeamId,List<Purchase>>();reverse.put(B,b);reverse.put(A,a);
        var first=before.buy(before.context(),forward);var second=before.buy(before.context(),reverse);
        assertEquals(first.entries(),second.entries());assertEquals(first.accounts(),second.accounts());
        assertEquals(16000-weapons().require("ak_47").price(),first.account(p(0)).money());
        assertEquals(16000,first.account(p(1)).money());assertEquals("ak_47",first.account(p(1)).loadout().primary());
        assertEquals(16000,before.account(p(0)).money());reconciles(first);
    }
    @Test void aLateFailureRollsBackBothTeamsAndCannotReuseABuyPhase() throws Exception {
        var before=start(800);var accounts=before.accounts();var entries=before.entries();
        assertThrows(IllegalArgumentException.class,()->before.buy(before.context(),Map.of(
                A,List.of(item(0,Purchase.Kind.SMOKE)),B,List.of(gun(5,5,"awp")))));
        assertEquals(accounts,before.accounts());assertEquals(entries,before.entries());assertEquals(EconomyLedger.Phase.BUY,before.phase());
        var committed=live(before);
        assertThrows(IllegalStateException.class,()->committed.buy(committed.context(),Map.of(A,List.of(),B,List.of())));
    }
    @Test void sideGiftAndCarryLimitViolationsAreRejected() throws Exception {
        var state=start(16000);
        for(var requests:List.of(List.of(gun(0,0,"m4a4")),List.of(gun(0,5,"ak_47")),
                List.of(item(0,Purchase.Kind.KIT)),List.of(item(0,Purchase.Kind.SMOKE),item(0,Purchase.Kind.SMOKE)),
                List.of(item(0,Purchase.Kind.FLASH),item(0,Purchase.Kind.FLASH),item(0,Purchase.Kind.FLASH)),
                List.of(new Purchase(p(0),p(1),Purchase.Kind.KEVLAR,""))))
            assertThrows(IllegalArgumentException.class,()->state.buy(state.context(),Map.of(A,requests,B,List.of())));
    }
    @Test void armorUpgradeReadsEarlierDraftAndSurvivorDepletion() throws Exception {
        var state=start(16000);
        state=state.buy(state.context(),Map.of(A,List.of(item(0,Purchase.Kind.KEVLAR),item(0,Purchase.Kind.HELMET)),B,List.of()));
        assertEquals(15000,state.account(p(0)).money());assertEquals(100,state.account(p(0)).loadout().armor());assertTrue(state.account(p(0)).loadout().helmet());
        state=state.settle(state.context(),elimination(Side.T));
        Map<PlayerId,Loadout> carry=new LinkedHashMap<>();for(var id:ids(0,5)) carry.put(id,state.account(id).loadout());
        var old=carry.get(p(0));carry.put(p(0),new Loadout(old.primary(),old.secondary(),20,true,false,0,0));
        state=state.nextRound(new RoundContext(0,1,100,state.context().sides()),EconomyLedger.Reset.NONE,carry);
        int money=state.account(p(0)).money();state=state.buy(state.context(),Map.of(A,List.of(item(0,Purchase.Kind.KEVLAR)),B,List.of()));
        assertEquals(money-650,state.account(p(0)).money());assertEquals(100,state.account(p(0)).loadout().armor());assertTrue(state.account(p(0)).loadout().helmet());reconciles(state);
    }
    @Test void deadPlayersLoseGearAndResetsChangeDefaultsNotIdentity() throws Exception {
        var state=start(16000);state=state.buy(state.context(),Map.of(A,List.of(gun(0,0,"ak_47")),B,List.of(item(5,Purchase.Kind.KIT))));
        state=state.settle(state.context(),elimination(Side.CT));
        var carried=next(state,ids(5,10));assertEquals("",carried.account(p(0)).loadout().primary());assertTrue(carried.account(p(5)).loadout().kit());
        var half=state.nextRound(new RoundContext(0,1,100,state.context().sides().swapped()),EconomyLedger.Reset.HALFTIME,Map.of());
        assertEquals(16000,half.account(p(0)).money());assertEquals("usp_s",half.account(p(0)).loadout().secondary());
        assertEquals(A,half.account(p(0)).team());assertFalse(half.account(p(5)).loadout().kit());assertEquals(1,half.lossIndex(A));
        var ot=state.nextRound(new RoundContext(0,1,100,state.context().sides()),EconomyLedger.Reset.OVERTIME,Map.of());
        assertEquals(10000,ot.account(p(0)).money());reconciles(half);reconciles(ot);
    }
    @Test void cannotInventCarryOrReopenAContext() throws Exception {
        var state=live(start(800));state=state.settle(state.context(),elimination(Side.T));var settled=state;
        var carry=new LinkedHashMap<PlayerId,Loadout>();for(var id:ids(0,5)) carry.put(id,state.account(id).loadout());
        carry.put(p(0),new Loadout("awp","glock_18",0,false,false,0,0));
        assertThrows(IllegalArgumentException.class,()->settled.nextRound(new RoundContext(0,1,100,settled.context().sides()),EconomyLedger.Reset.NONE,carry));
        assertThrows(IllegalArgumentException.class,()->settled.nextRound(settled.context(),EconomyLedger.Reset.HALFTIME,Map.of()));
    }
    @Test void ruleLoaderRejectsAmbiguityAndHashesActualContent() throws Exception {
        String text=json();var catalog=weapons();var baseline=EconomyRules.load(text,catalog);
        assertNotEquals(baseline.contentHash(),EconomyRules.load(text.replace("\"startMoney\": 800","\"startMoney\": 900"),catalog).contentHash());
        for(String bad:List.of(text.replace("\"startMoney\": 800","\"startMoney\": 800.5"),
                text.replace("\"startMoney\": 800","\"startMoney\": -1"),text.replace("AWARD_CURRENT_THEN_INCREMENT_CAPPED","UNKNOWN"),
                text.replace("\"resetLossIndex\": 1","\"resetLossIndex\": 9"),text.replace("\"awp\": 100","\"unknown_gun\": 100"),
                text.replace("\"smoke\": {","\"smoke\": {\"extra\":1,"),text.replace("\"maxMoney\": 16000","\"maxMoney\": 2147483648")))
            assertThrows(IllegalArgumentException.class,()->EconomyRules.load(bad,catalog));
        @SuppressWarnings("unchecked") var parsed=(Map<String,Object>)JsonParser.parse(text);
        var reversed=new LinkedHashMap<String,Object>();var keys=new ArrayList<>(parsed.keySet());Collections.reverse(keys);for(var k:keys) reversed.put(k,parsed.get(k));
        assertEquals(baseline.contentHash(),EconomyRules.load(JsonWriter.write(reversed),catalog).contentHash());
    }
    @Test void normalHalftimeUsesFrozenStartGrantAndNewMapsCannotBeRevisited() throws Exception {
        var state=live(start(800));state=state.settle(state.context(),elimination(Side.T));
        var half=state.nextRound(new RoundContext(0,1,100,state.context().sides().swapped()),EconomyLedger.Reset.HALFTIME,Map.of());
        assertEquals(800,half.account(p(0)).money());reconciles(half);
        var map=state.nextRound(new RoundContext(2,0,100,state.context().sides()),EconomyLedger.Reset.MAP_START,Map.of());
        assertEquals(800,map.account(p(0)).money());map=live(map);map=map.settle(map.context(),elimination(Side.T));
        var settled=map;
        assertThrows(IllegalArgumentException.class,()->settled.nextRound(new RoundContext(0,0,200,settled.context().sides()),EconomyLedger.Reset.MAP_START,Map.of()));
    }
    @Test void rewardArithmeticCannotOverflowBeforeClamping() throws Exception {
        var rules=EconomyRules.load(json().replace("\"plantPersonalAward\": 300","\"plantPersonalAward\": 2147483647"),weapons());
        var state=live(EconomyLedger.start(rules,TA,TB,new RoundContext(0,0,0,new SideAssignment(A,B))));
        state=state.settle(state.context(),new RoundEconomyFacts(new RoundOutcome(Side.T,RoundEndReason.BOMB_EXPLODED),
                List.of(),Optional.of(p(0)),Optional.empty(),ids(0,10)));
        var plant=state.entries().stream().filter(e->e.reason()==LedgerEntry.Reason.PLANT).findFirst().orElseThrow();
        assertEquals(Integer.MAX_VALUE,plant.nominalDelta());assertEquals(15200,plant.appliedDelta());
        assertEquals(16000,state.account(p(0)).money());reconciles(state);
    }
    @Test void survivingWeaponsAndUnusedUtilityCarryWithoutAFreeRefill() throws Exception {
        var state=start(16000);state=state.buy(state.context(),Map.of(A,List.of(gun(0,0,"ak_47"),
                item(0,Purchase.Kind.SMOKE),item(0,Purchase.Kind.FLASH),item(0,Purchase.Kind.FLASH)),B,List.of()));
        state=state.settle(state.context(),elimination(Side.T));
        var carry=new LinkedHashMap<PlayerId,Loadout>();for(var id:ids(0,5)) carry.put(id,state.account(id).loadout());
        var old=carry.get(p(0));carry.put(p(0),new Loadout(old.primary(),old.secondary(),0,false,false,0,1));
        var next=state.nextRound(new RoundContext(0,1,100,state.context().sides()),EconomyLedger.Reset.NONE,carry);
        assertEquals("ak_47",next.account(p(0)).loadout().primary());assertEquals(0,next.account(p(0)).loadout().smokes());
        assertEquals(1,next.account(p(0)).loadout().flashes());
        assertThrows(IllegalArgumentException.class,()->next.buy(stateContextForStaleTest(),Map.of(A,List.of(),B,List.of())));
    }
    private static RoundContext stateContextForStaleTest() { return new RoundContext(0,0,0,new SideAssignment(A,B)); }

    @Test void correctedBonusIsVersionedWithoutRewritingHistoricalRules() throws Exception {
        var data=Path.of(System.getProperty("cssim.dataDir"),"match-rules");
        var old=EconomyRules.load(data.resolve("simulator-mr12-v1.json"),weapons());
        var current=EconomyRules.load(data.resolve("simulator-mr12-v2.json"),weapons());
        assertEquals(800,old.money().plantedLoss());assertEquals(600,current.money().plantedLoss());
        assertNotEquals(old.revision(),current.revision());assertNotEquals(old.contentHash(),current.contentHash());
    }

}
