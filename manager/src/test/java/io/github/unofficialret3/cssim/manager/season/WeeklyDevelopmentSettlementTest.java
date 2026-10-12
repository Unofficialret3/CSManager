package io.github.unofficialret3.cssim.manager.season;

import io.github.unofficialret3.cssim.batch.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson;
import io.github.unofficialret3.cssim.manager.development.*;
import io.github.unofficialret3.cssim.manager.match.*;
import io.github.unofficialret3.cssim.manager.tournament.TournamentState.Placement;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Settlement integration uses genuine shortened engine outcomes, never fabricated official results. */
class WeeklyDevelopmentSettlementTest {
    private static SeasonState initial() throws Exception {
        var maps=TournamentSettlementTest.shortContent().setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return SeasonState.initial(42,PrototypeRulesJson.bundled(),Optional.empty(),false,DevelopmentRulesJson.bundled(),maps);
    }
    private static SeasonState begin(SeasonState state,MatchInputs content) {
        var fixture=state.nextFixture().orElseThrow();
        state=SeasonCoordinator.reconcileMapPool(state,content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList());
        var match=ManagerMatchAdapter.prepare(state.world(),state.development(),fixture,state.controlledClub(),content,state.revision());
        return SeasonCoordinator.apply(state,new SeasonCommand.BeginMatch("begin-"+fixture.id().value(),state.revision(),match));
    }
    private static CompletedSeries result(SeasonState running) {
        var match=running.activeMatch().orElseThrow();var session=new MatchSession(match.inputs(),match.seed());
        while(!session.engine().isFinished())session.advance(10_000,true);
        return ManagerMatchAdapter.complete(match,session);
    }
    private static SeasonState withCoaches(SeasonState s,List<DevelopmentService.CoachAssignment> coaches) {
        return new SeasonState(s.world(),s.seed(),s.rules(),s.controlledClub(),s.week(),s.phase(),s.revision(),s.tournaments(),s.ranking(),s.activeMatch(),s.results(),s.commands(),s.finance(),s.trainingPlans(),s.development(),s.developmentRules(),s.mapIds(),s.trainingOrders(),s.trainingWorld(),coaches,s.trainingFrozen());
    }

    @Test void allFourWeeksSettleAtTheFinalCallbackBeforeTheReportIncludingTheMajor() throws Exception {
        var content=TournamentSettlementTest.shortContent();var state=initial();
        for(int week=1;week<=4;week++) {
            var weekStartWorld=state.world();var priorDevelopment=state.development();
            for(int match=0;match<6;match++) {
                state=TournamentSettlementTest.playNext(state,content);
                assertSame(priorDevelopment,state.development(),"partial tournaments never develop players");
                assertSame(weekStartWorld,state.world());
            }
            var running=begin(state,content);var prepared=running.activeMatch().orElseThrow();var result=result(running);
            var command=new SeasonCommand.FinishMatch("final-"+week,running.revision(),result);
            state=SeasonCoordinator.apply(running,command);
            assertEquals(week==4?SeasonPhase.SEASON_FINISHED:SeasonPhase.TOURNAMENT_REPORT,state.phase());
            assertEquals(week,state.development().reports().size());assertEquals(running.revision()+1,state.revision());
            var report=state.development().reports().getLast();
            assertEquals(week,report.absoluteWeek());assertEquals(40,report.players().size());assertEquals(8,report.orders().size());
            assertTrue(report.orders().stream().allMatch(o->o.absoluteWeek()==report.absoluteWeek()));
            assertEquals(70,report.players().stream().mapToInt(DevelopmentReport.PlayerReport::seriesPlayed).sum(),"seven genuine series give ten career participations each, bounded to this tournament");
            assertEquals(35,report.players().stream().mapToInt(DevelopmentReport.PlayerReport::wins).sum());
            assertEquals(35,report.players().stream().mapToInt(DevelopmentReport.PlayerReport::losses).sum());
            assertEquals(report.players().stream().map(DevelopmentReport.PlayerReport::after).toList(),state.world().players().stream().sorted(Comparator.comparing(CareerPlayer::id)).toList());
            assertEquals(report.players().stream().map(DevelopmentReport.PlayerReport::developmentAfter).toList(),state.development().players());
            assertNotSame(weekStartWorld,state.world());assertSame(running.trainingWorld().orElseThrow(),state.trainingWorld().orElseThrow());
            assertSame(state,SeasonCoordinator.apply(state,command));
            assertSame(state,SeasonCoordinator.apply(state,new SeasonCommand.FinishMatch("another-final-"+week,state.revision(),result)));
            assertSame(state,SeasonCoordinator.complete(state,prepared,result));
            if(week<4) {
                var world=state.world();var development=state.development();
                state=SeasonCoordinator.apply(state,new SeasonCommand.NextWeek("next-"+week,state.revision()));
                assertSame(world,state.world());assertSame(development,state.development(),"NextWeek must never settle again");
                assertFalse(state.trainingFrozen());assertTrue(state.trainingWorld().isEmpty());
            }
        }
        assertEquals(List.of(1,2,3,4),state.development().completedWeeks());
        for(var player:state.world().players())assertEquals(4,state.development().reports().stream().flatMap(r->r.players().stream()).filter(r->r.player().equals(player.id())).count());
    }

    @Test void aQuarterfinalExitStillGetsItsFrozenTrainingAndExactlyOneSeriesOfPractice() throws Exception {
        var done=TournamentSettlementTest.playTournament(initial(),TournamentSettlementTest.shortContent());
        assertEquals(1,done.development().reports().size());var report=done.development().reports().getFirst();
        var club=done.currentTournament().seeding().stream().filter(c->done.currentTournament().placements().get(c)==Placement.QUARTERFINALIST).findFirst().orElseThrow();
        for(var id:done.world().club(club).activeRoster()) {
            var player=report.players().stream().filter(p->p.player().equals(id)).findFirst().orElseThrow();
            assertEquals(1,player.seriesPlayed());assertEquals(0,player.wins());assertEquals(1,player.losses());
            assertEquals(10,player.developmentAfter().load(),"8 practice + 12 training - 10 recovery");
            assertEquals(49,player.developmentAfter().morale(),"50 - 2 loss + 1 recovery");
            assertTrue(player.attributes().stream().anyMatch(a->a.practice()>0));
            assertTrue(player.developmentAfter().mapKnowledge().getFirst()>50,"elimination does not discard training");
        }
    }

    @Test void invalidFinalCallbacksAndDevelopmentFailurePublishNoPartialRankingMoneyOrWorld() throws Exception {
        var content=TournamentSettlementTest.shortContent();var state=initial();
        for(int i=0;i<6;i++)state=TournamentSettlementTest.playNext(state,content);
        var running=begin(state,content);var prepared=running.activeMatch().orElseThrow();var result=result(running);
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.complete(running,prepared,running.results().getFirst()));
        // A test-only inconsistent freeze proves development rejection cannot commit prior finance/ranking calculations.
        var coach=new DevelopmentService.CoachAssignment(running.world().clubs().getFirst().id(),0,Optional.empty(),0);
        var invalid=withCoaches(running,List.of(coach,coach));
        assertThrows(IllegalArgumentException.class,()->SeasonCoordinator.complete(invalid,prepared,result));
        assertSame(running.world(),invalid.world());assertSame(running.development(),invalid.development());
        assertSame(running.ranking(),invalid.ranking());assertSame(running.finance(),invalid.finance());
        assertEquals(6,invalid.results().size());assertEquals(6,invalid.ranking().history().size());assertTrue(invalid.development().reports().isEmpty());
        assertTrue(invalid.finance().ledgers().stream().flatMap(l->l.entries().stream()).noneMatch(e->e.id().startsWith("prize-")));
        var done=SeasonCoordinator.complete(running,prepared,result);assertEquals(1,done.development().reports().size());
    }

    @Test void anAbortedFinalSeriesCannotCloseTheWeekOrCreateOfficialPractice() throws Exception {
        var content=TournamentSettlementTest.shortContent();var state=initial();
        for(int i=0;i<6;i++)state=TournamentSettlementTest.playNext(state,content);
        var setup=content.setup();var abort=content.withSetup(new FullMatchSetup(setup.teamA(),setup.teamB(),setup.mapPool(),new MatchFormat(3,1,1,120,1)));
        var running=begin(state,abort);var prepared=running.activeMatch().orElseThrow();var session=new MatchSession(prepared.inputs(),prepared.seed());
        while(!session.engine().isFinished())session.advance(10_000,true);
        assertTrue(session.engine().isAborted());assertThrows(IllegalArgumentException.class,()->ManagerMatchAdapter.complete(prepared,session));
        assertSame(state.world(),running.world());assertSame(state.development(),running.development());assertSame(state.finance(),running.finance());assertSame(state.ranking(),running.ranking());
        assertTrue(running.development().reports().isEmpty());assertEquals(6,running.results().size());assertFalse(running.currentTournament().isFinished());
    }

    @Test void canonicalSeasonEvidenceRetainsCompleteDevelopmentProvenanceOrdersAndNullProgress() throws Exception {
        var content=TournamentSettlementTest.shortContent();var report=SeasonRunner.run(42,PrototypeRulesJson.bundled(),content);
        var json=(Map<?,?>)JsonParser.parse(report.canonicalJson());
        assertTrue(json.containsKey("development"),"the canonical month must include the weekly journal");
        var development=(Map<?,?>)json.get("development");
        assertEquals(report.state().development().rulesHash(),development.get("rulesHash"));
        assertEquals(report.state().mapIds(),development.get("mapIds"));assertEquals("42",development.get("worldSeed"));assertNotNull(development.get("rules"));
        assertEquals(40,((List<?>)development.get("players")).size());
        var weeks=(List<?>)development.get("reports");assertEquals(4,weeks.size());
        boolean sawZero=false;
        for(int i=0;i<4;i++) {
            var expected=report.state().development().reports().get(i);var week=(Map<?,?>)weeks.get(i);
            assertEquals(i+1,((Number)week.get("absoluteWeek")).intValue());assertEquals(expected.inputDigest(),week.get("inputDigest"));
            assertEquals(expected.rulesHash(),week.get("rulesHash"));assertEquals(1,((Number)week.get("ruleVersion")).intValue());assertEquals("42",week.get("worldSeed"));
            var orders=(List<?>)week.get("orders");assertEquals(8,orders.size());assertEquals(List.of(),week.get("coaches"));
            var firstOrder=(Map<?,?>)orders.getFirst();assertNotNull(firstOrder.get("allocation"));assertEquals(10,((List<?>)firstOrder.get("targets")).size());
            var players=(List<?>)week.get("players");assertEquals(40,players.size());
            for(int p=0;p<40;p++) {
                var row=(Map<?,?>)players.get(p);var original=expected.players().get(p);
                assertEquals(original.player().value(),row.get("player"));assertNotNull(row.get("order"));
                assertEquals(original.seriesPlayed(),((Number)row.get("seriesPlayed")).intValue());assertEquals(original.wins(),((Number)row.get("wins")).intValue());assertEquals(original.losses(),((Number)row.get("losses")).intValue());
                assertEquals(original.attributeZeroProgress(),row.get("attributeZeroProgress"));assertEquals(original.dispositionZeroProgress(),row.get("dispositionZeroProgress"));
                var before=(Map<?,?>)row.get("before");var after=(Map<?,?>)row.get("after");
                assertNotNull(before.get("personality"));assertNotNull(after.get("iglProfile"));
                assertEquals(original.before().attributes().aim(),((Number)((Map<?,?>)before.get("attributes")).get("aim")).doubleValue());
                assertEquals(original.after().attributes().aim(),((Number)((Map<?,?>)after.get("attributes")).get("aim")).doubleValue());
                var start=(Map<?,?>)row.get("developmentBefore");var end=(Map<?,?>)row.get("developmentAfter");
                assertEquals(original.developmentBefore().targets(),start.get("targets"));assertEquals(original.developmentAfter().mapKnowledge(),end.get("mapKnowledge"));
                assertEquals(original.developmentAfter().load(),((Number)end.get("load")).doubleValue());assertEquals(original.developmentAfter().morale(),((Number)end.get("morale")).doubleValue());
                var attributes=(List<?>)row.get("attributes");assertEquals(10,attributes.size());
                for(int a=0;a<10;a++) {
                    var change=(Map<?,?>)attributes.get(a);var originalChange=original.attributes().get(a);
                    assertEquals(originalChange.attribute().name(),change.get("attribute"));
                    assertEquals(originalChange.training(),((Number)change.get("training")).doubleValue());assertEquals(originalChange.practice(),((Number)change.get("practice")).doubleValue());assertEquals(originalChange.decline(),((Number)change.get("decline")).doubleValue());
                    if(originalChange.training()==0&&originalChange.practice()==0)sawZero=true;
                }
            }
        }
        assertTrue(sawZero,"zero random progress remains explicit evidence");
    }
}
