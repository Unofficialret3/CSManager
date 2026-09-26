package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.data.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchSessionTest {
    private static MatchInputs inputs() throws Exception {
        var i=MatchInputs.load(MatchInputs.DIAGNOSTIC_POOL,3);var s=i.setup();
        return i.withSetup(new FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new MatchFormat(3,1,1,20,50_000)));
    }
    private static void finish(MatchSession session,int budget) {
        int iterations=0;
        while(!session.engine().isFinished()) {
            session.advance(budget,true);
            assertFalse(session.atReplayPrefixEnd());assertTrue(++iterations<100_000);
        }
    }
    private static void buyBarrier(MatchSession s) {
        s.advance(0,false);
        while(!(s.pending().orElseThrow() instanceof BuyStart)) {s.acceptDefault();s.advance(0,false);}
    }
    @Test void allPacingModesAndResetHaveIdenticalEventsAndJournals() throws Exception {
        var inputs=inputs();String hash=null;List<MatchAcceptedInput> journal=null;
        for(int budget:new int[]{1,17,1000,100_000}) {
            var s=new MatchSession(inputs,101);finish(s,budget);
            if(hash!=null) { assertEquals(hash,s.engine().state().eventStream().contentHash());assertEquals(journal,s.engine().matchJournal()); }
            hash=s.engine().state().eventStream().contentHash();journal=s.engine().matchJournal();
            assertTrue(s.engine().seriesMapWinners().size()>=2);
            s.reset();finish(s,budget);assertEquals(hash,s.engine().state().eventStream().contentHash());
        }
    }
    @Test void humanBarriersStopEverySpeedAndInvalidBuyIsAtomic() throws Exception {
        var s=new MatchSession(inputs(),17);buyBarrier(s);
        var ledger=s.engine().economy();var events=List.copyOf(s.engine().state().eventStream().events());
        for(int budget:new int[]{0,1,10,1000,100_000})s.advance(budget,false);
        assertSame(ledger,s.engine().economy());assertEquals(events,s.engine().state().eventStream().events());
        assertEquals(5,s.ownAccounts().size());assertTrue(s.ownAccounts().stream().allMatch(a->a.team().equals(s.controlledTeam())));
        var id=s.inputs().setup().teamA().players().get(0);
        assertThrows(IllegalArgumentException.class,()->s.buy(new ExplicitPurchases(List.of(new Purchase(id,id,Purchase.Kind.WEAPON,"awp")))));
        assertSame(ledger,s.engine().economy());assertEquals(events,s.engine().state().eventStream().events());assertTrue(s.engine().purchaseJournal().isEmpty());
        s.buy(new ExplicitPurchases(List.of()));s.advance(0,false);assertInstanceOf(RoundStart.class,s.pending().orElseThrow());
        var before=List.copyOf(s.engine().state().eventStream().events());
        assertThrows(IllegalArgumentException.class,()->s.tactic(GameplanChoice.select("missing-plan")));
        assertEquals(before,s.engine().state().eventStream().events());assertTrue(s.engine().matchJournal().isEmpty());
        s.acceptDefault();s.advance(1,false);assertThrows(IllegalStateException.class,s::saveReplay);
    }
    @Test void overridesAndPrefixResumeReplayAtAnyPace() throws Exception {
        var content=inputs();var s=new MatchSession(content,55);s.advance(0,false);
        var veto=(MapVetoStart)s.pending().orElseThrow();s.chooseMap(veto.remainingPool().getLast());s.advance(0,false);
        String prefix=s.saveReplay();var restored=MatchSession.replay(content,prefix);restored.advance(1000,true);
        assertTrue(restored.atReplayPrefixEnd());assertEquals(s.engine().state().eventStream().contentHash(),restored.engine().state().eventStream().contentHash());
        assertEquals(s.engine().state().eventStream().contentHash(),immediateReplay(content,prefix).state().eventStream().contentHash());
        restored.resumePrefix();
        buyBarrier(restored);restored.buy(new ExplicitPurchases(List.of()));restored.advance(0,false);
        var side=restored.engine().roundContext().sides().sideOf(restored.controlledTeam());
        var plans=restored.inputs().setup().mapPool().get(restored.engine().roundContext().mapIndex()).tactics().plans().stream().filter(p->p.side()==side).toList();
        restored.tactic(GameplanChoice.select(plans.getLast().id()));finish(restored,31);
        String json=restored.saveReplay();
        for(int budget:new int[]{1,50,10000}) {
            var replay=MatchSession.replay(content,json);finish(replay,budget);
            assertEquals(restored.engine().state().eventStream().contentHash(),replay.engine().state().eventStream().contentHash());
            assertEquals(restored.engine().seriesMapWinners(),replay.engine().seriesMapWinners());
            assertEquals(restored.engine().purchaseJournal(),replay.engine().purchaseJournal());
            assertEquals(restored.engine().vetoJournal(),replay.engine().vetoJournal());
        }
    }
    @Test void truncatedCompleteReplayAndExtraJournalsAreRejected() throws Exception {
        var content=inputs();var s=new MatchSession(content,42);finish(s,10000);
        var root=new LinkedHashMap<>((Map<String,Object>)JsonParser.parse(s.saveReplay()));
        var entries=new ArrayList<Object>((List<?>)root.get("matchJournal"));entries.removeLast();root.put("matchJournal",entries);
        var truncated=MatchSession.replay(content,JsonWriter.write(root));
        assertThrows(IllegalArgumentException.class,()->finish(truncated,10000));
        String truncatedJson=JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class,()->immediateReplay(content,truncatedJson));
        root=new LinkedHashMap<>((Map<String,Object>)JsonParser.parse(s.saveReplay()));
        entries=new ArrayList<>((List<?>)root.get("purchaseJournal"));var extra=entries.getLast();entries.add(extra);root.put("purchaseJournal",entries);
        var suffix=MatchSession.replay(content,JsonWriter.write(root));
        assertThrows(IllegalArgumentException.class,()->finish(suffix,10000));
        String suffixJson=JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class,()->immediateReplay(content,suffixJson));
        root=new LinkedHashMap<>((Map<String,Object>)JsonParser.parse(s.saveReplay()));
        var sideEntries=new ArrayList<Object>((List<?>)root.get("sideChoiceJournal"));
        var sideEntry=new LinkedHashMap<>((Map<String,Object>)sideEntries.getFirst());
        sideEntry.put("map","diagnostic_not_selected");sideEntries.set(0,sideEntry);root.put("sideChoiceJournal",sideEntries);
        String wrongMapJson=JsonWriter.write(root);
        assertThrows(IllegalArgumentException.class,()->immediateReplay(content,wrongMapJson));
    }
    /** The public immediate replay API must reject the same invalid recordings as paced playback. */
    private static Engine immediateReplay(MatchInputs inputs,String json) {
        var loaded=io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.read(json,inputs.availableContent(),
                inputs.economy(),inputs.veto(),inputs.weapons(),inputs.roles(),inputs.weights());
        return io.github.unofficialret3.cssim.engine.replay.FullMatchReplay.replay(loaded,inputs.economy(),inputs.veto());
    }
    @Test void seriesExportIncludesActualEncountersAndReconciledBalance(@TempDir Path out) throws Exception {
        var s=new MatchSession(inputs(),101);finish(s,1000);Path target=out.resolve("run");MatchExport.write(target,s);
        assertTrue(Files.size(target.resolve("replay.json"))>0);
        assertTrue(Files.readString(target.resolve("encounters.csv")).lines().count()>2);
        assertTrue(Files.readString(target.resolve("players.csv")).contains("alpha"));
        for(var row:MatchStatistics.reduceEconomy(s.engine().state().eventStream().events()))
            assertEquals(s.engine().economy().accounts().stream().filter(a->a.player().equals(row.id())).findFirst().orElseThrow().money(),row.endBalance());
    }
}
