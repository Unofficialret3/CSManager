package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.training.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ManagerControllerTest {
    /** Shortened real engine series; no outcome is ever fabricated. */
    static MatchInputs content() throws Exception {
        var base=MatchInputs.load("diagnostic",3);var setup=base.setup();
        return base.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,500_000)));
    }
    static ManagerController controller(long seed) throws Exception {
        var rules=PrototypeRulesJson.bundled();var human=SeasonState.initial(seed,rules,Optional.empty()).world().clubs().get(0).id();
        return new ManagerController(SeasonState.initial(seed,rules,Optional.of(human)),content());
    }
    /** Drains a live series with the default recommendations, as WATCH/INSTANT do. */
    static void drain(MatchSession s) { while(!s.engine().isFinished())s.advance(5000,true); }

    @Test void doubleClickStartsOnlyOneSessionAndEditsAreRejectedWhileItRuns() throws Exception {
        var c=controller(11);var human=c.state().controlledClub().orElseThrow();
        var fixture=c.state().nextFixture().orElseThrow();
        assertEquals(c.humanPlaysNext(),fixture.clubA().equals(Optional.of(human))||fixture.clubB().equals(Optional.of(human)));
        c.playBackground();
        var next=c.state().nextFixture().orElseThrow();
        var first=c.startFixture(next.id(),MatchMode.WATCH);var second=c.startFixture(next.id(),MatchMode.WATCH);
        assertSame(first,second);assertEquals(SeasonPhase.MATCH_RUNNING,c.state().phase());
        assertEquals(1,c.state().commands().stream().filter(x->x instanceof SeasonCommand.BeginMatch).count()-c.state().results().size());
        var before=c.state();
        assertThrows(IllegalArgumentException.class,()->c.reallocate(new BudgetAllocation(0,0,c.office().cash())));
        assertThrows(IllegalArgumentException.class,()->c.setLineup(c.state().world().club(human).activeRoster(),c.state().world().club(human).designatedIgl()));
        assertThrows(IllegalArgumentException.class,()->c.setTraining(TrainingPlan.empty(1)));
        assertThrows(IllegalStateException.class,()->c.startFixture(new io.github.unofficialret3.cssim.manager.tournament.FixtureId("other"),MatchMode.WATCH));
        assertSame(before,c.state(),"rejected commands change nothing");
    }
    @Test void completionIsOfficialExactlyOnceAndUnfinishedSeriesCannotComplete() throws Exception {
        var c=controller(12);c.playBackground();var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);
        assertThrows(IllegalStateException.class,c::complete);
        drain(live.session());var done=c.complete();var again=c.complete();
        assertSame(done,again);assertTrue(c.active().isEmpty());
        assertEquals(done.results().size(),done.ranking().history().size());
        assertEquals(1,done.results().stream().filter(r->r.fixtureId().equals(live.prepared().fixtureId())).count());
    }
    @Test void watchInstantAndControlWithAcceptedDefaultsProduceTheSameOfficialResult() throws Exception {
        var hashes=new ArrayList<String>();
        for(var mode:MatchMode.values()) {
            var c=controller(13);c.playBackground();var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),mode);var session=live.session();
            if(mode==MatchMode.CONTROL) {
                while(!session.engine().isFinished()) { session.advance(5000,false);if(session.pending().isPresent())session.acceptDefault(); }
            } else drain(session);
            var state=c.complete();hashes.add(state.results().getLast().eventHash()+state.results().getLast().winner().value()+state.results().getLast().scoreA());
        }
        assertEquals(1,new HashSet<>(hashes).size(),"all three modes reach the identical official result: "+hashes);
    }
    @Test void haltedSeriesIsKeptAndRestartReusesSnapshotAndSeedWithoutOfficialEffect() throws Exception {
        var c=controller(14);c.playBackground();var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.WATCH);
        live.session().advance(300,true);var revision=c.state().revision();
        assertSame(live,c.active().orElseThrow(),"closing the window keeps the live session");
        var restarted=c.restartActive();assertNotSame(live.session(),restarted.session());assertSame(live.prepared(),restarted.prepared());
        assertEquals(0,restarted.session().engine().state().tickIndex());assertEquals(revision,c.state().revision());assertEquals(c.state().results().size(),c.state().ranking().history().size());
        drain(restarted.session());var again=new MatchSession(live.prepared().inputs(),live.prepared().seed());drain(again);
        assertEquals(again.engine().state().eventStream().contentHash(),restarted.session().engine().state().eventStream().contentHash());
    }
    @Test void replayViewingIsObservationOnlyAndCannotBecomeAnOfficialResult() throws Exception {
        var c=controller(15);c.playBackground();var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);drain(live.session());
        var hash=live.session().engine().state().eventStream().contentHash();var replay=MatchSession.replay(live.session().inputs(),live.session().saveReplay());
        while(!replay.engine().isFinished())replay.advance(5000,true);
        assertTrue(replay.replaying());assertEquals(hash,replay.engine().state().eventStream().contentHash());
        c.complete();assertEquals(1,c.state().results().stream().filter(r->r.fixtureId().equals(live.prepared().fixtureId())).count());
    }
    @Test void earlyExitStillLetsTheWorldFinishTheTournamentAndOpenTheReport() throws Exception {
        var c=controller(16);
        while(c.state().phase()==SeasonPhase.MATCH_PENDING) {
            if(c.humanPlaysNext()) { var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);drain(live.session());c.complete(); }
            else c.playBackground();
        }
        assertEquals(SeasonPhase.TOURNAMENT_REPORT,c.state().phase());assertEquals(7,c.state().results().size());
        var report=c.report(c.state().tournaments().get(0).id());assertEquals(c.office().cash(),report.cash());
        c.nextWeek();assertEquals(2,c.state().week());
        assertThrows(IllegalArgumentException.class,c::nextWeek,"a report is acknowledged once");
    }
    @Test void terminalSeasonsAcceptNoFurtherProgress() throws Exception {
        var rules=PrototypeRulesJson.bundled();var f=rules.finance();
        var money=new FinanceRules(100_000,100_000,f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),0,0,100_000,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks());
        var poor=new io.github.unofficialret3.cssim.manager.data.PrototypeRules(rules.schemaVersion(),rules.generatorVersion(),rules.teams(),rules.weeks(),rules.bestOf(),rules.initialRating(),rules.rankingK(),rules.rankingScale(),money);
        var human=SeasonState.initial(1,poor,Optional.empty()).world().clubs().get(0).id();
        var c=new ManagerController(SeasonState.initial(1,poor,Optional.of(human)),content());
        assertEquals(SeasonPhase.DEBT_DECISION,c.state().phase());assertEquals(0,c.playBackground(),"no series start while a debt decision is open");
        assertThrows(IllegalArgumentException.class,c::nextWeek);assertThrows(IllegalArgumentException.class,()->c.startFixture(new io.github.unofficialret3.cssim.manager.tournament.FixtureId("season-1-week-1-qf-1"),MatchMode.WATCH));
        c.declineLoan();assertEquals(SeasonPhase.GAME_OVER,c.state().phase());
        assertThrows(IllegalArgumentException.class,c::nextWeek);assertThrows(IllegalArgumentException.class,c::acceptLoan);assertEquals(0,c.playBackground());
    }
    @Test void devMoneyIsMarkedAndNormalModeRejectsIt() throws Exception {
        var rules=PrototypeRulesJson.bundled();var human=SeasonState.initial(2,rules,Optional.empty()).world().clubs().get(0).id();
        var normal=new ManagerController(SeasonState.initial(2,rules,Optional.of(human)),content());
        assertThrows(IllegalArgumentException.class,()->normal.devGrant(100_000));
        var dev=new ManagerController(SeasonState.initial(2,rules,Optional.of(human),true),content());var cash=dev.office().cash();
        dev.devGrant(100_000);assertEquals(cash+100_000,dev.office().cash());
        assertEquals(LedgerEntry.Kind.DEV_GRANT,dev.state().finance().ledger(human).entries().getLast().kind());
    }
}
