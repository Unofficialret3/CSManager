package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.transfer.OfferService;
import io.github.unofficialret3.cssim.persistence.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Controller-level checks of saving and loading; no JavaFX is started. */
class PersistenceControllerTest {
    static String evidence(CareerState c) { var all=new ArrayList<>(c.archive());if(c.season().phase()==SeasonPhase.SEASON_FINISHED)all.add(new io.github.unofficialret3.cssim.manager.season.SeasonReport(c.season()));return new CareerReport(c,all,Optional.empty()).canonicalJson(); }
    static long storedRevision(Database db,SqliteCareerStore.CareerId id) throws Exception { return db.inTransaction(c->{ try(var s=c.prepareStatement("SELECT MAX(revision) FROM snapshot WHERE career_id=?")) { s.setString(1,id.value());try(var r=s.executeQuery()) { r.next();return r.getLong(1); } } }); }
    @Test void everyAcceptedRevisionAtAStableBoundaryIsSavedAndARunningSeriesIsNot(@TempDir Path dir) throws Exception {
        var c=TransferControllerTest.controller();var content=ManagerControllerTest.content();
        try(var db=Database.open(dir.resolve("a.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(content));c.attachSavegame(store,id);
            assertEquals(c.career().revision(),storedRevision(db,id),"attaching saves the current state");
            var fa=TransferControllerTest.freeAgent(c,1);c.offer(fa,OfferService.minimumWeeklyCents(c.state().world().player(fa)),8);assertEquals(c.career().revision(),storedRevision(db,id));
            c.resolveOffers();assertEquals(c.career().revision(),storedRevision(db,id));
            c.playBackground();long before=storedRevision(db,id);
            var live=c.startFixture(c.state().nextFixture().orElseThrow().id(),MatchMode.INSTANT);
            assertEquals(SeasonPhase.MATCH_RUNNING,c.state().phase());assertEquals(before,storedRevision(db,id),"a running series is never stored");
            ManagerControllerTest.drain(live.session());c.complete();assertEquals(c.career().revision(),storedRevision(db,id),"the official result is saved");
            assertTrue(c.saveError().isEmpty());
        }
    }
    @Test void aSaveFailureIsVisibleAndDoesNotChangeTheAcceptedState(@TempDir Path dir) throws Exception {
        var c=TransferControllerTest.controller();var content=ManagerControllerTest.content();
        var db=Database.open(dir.resolve("b.db"));var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(content));c.attachSavegame(store,id);
        long saved=c.career().revision();db.close();
        var fa=TransferControllerTest.freeAgent(c,2);c.offer(fa,OfferService.minimumWeeklyCents(c.state().world().player(fa)),8);
        assertEquals(1,c.career().transfers().open().size(),"the accepted command stands");assertTrue(c.career().revision()>saved);
        assertTrue(c.saveError().isPresent(),"the failure is shown, not swallowed");assertFalse(c.saveNow());
    }
    @Test void loadingRestoresPhaseMarketAndRosterAndLoadingTwiceChangesNothing(@TempDir Path dir) throws Exception {
        var c=TransferControllerTest.controller();var content=ManagerControllerTest.content();
        try(var db=Database.open(dir.resolve("c.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(content));c.attachSavegame(store,id);
            var fa=TransferControllerTest.freeAgent(c,3);c.offer(fa,OfferService.minimumWeeklyCents(c.state().world().player(fa)),8);c.signCoach("coach-2",75_000,8);
            var one=ManagerController.fromSavegame(store,id,content);var two=ManagerController.fromSavegame(store,id,content);
            assertEquals(evidence(c.career()),evidence(one.career()));assertEquals(evidence(one.career()),evidence(two.career()));
            assertEquals(c.career().transfers(),one.career().transfers(),"open offers survive");assertEquals(c.contracts(),one.contracts());assertEquals(c.roster().players(),one.roster().players());assertEquals(c.career().commands(),one.career().commands());
            assertEquals(storedRevision(db,id),one.career().revision(),"loading writes nothing");
            one.resolveOffers();assertTrue(one.career().revision()>c.career().revision());
        }
    }
    /** FUNDED test card (1,000,000.00 € per club) so that the AI can renew; the normal card collapses by design. */
    static ManagerController fundedController() throws Exception {
        var b=io.github.unofficialret3.cssim.manager.data.PrototypeRulesJson.bundled();var f=b.finance();var content=ManagerControllerTest.content();
        var rules=new io.github.unofficialret3.cssim.manager.data.PrototypeRules(b.schemaVersion(),b.generatorVersion(),b.teams(),b.weeks(),b.bestOf(),b.initialRating(),b.rankingK(),b.rankingScale(),
            new io.github.unofficialret3.cssim.manager.finance.FinanceRules(100_000_000,f.weeklyWage(),f.regularWinner(),f.regularFinalist(),f.regularSemifinalist(),f.majorWinner(),f.majorFinalist(),f.majorSemifinalist(),40_000_000,40_000_000,20_000_000,f.loanPayout(),f.loanMaxOutstanding(),f.loanFeeBasisPoints(),f.loanTermWeeks()));
        var maps=content.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        return new ManagerController(CareerState.initial(42,rules,Optional.of(TransferControllerTest.HUMAN),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps),content);
    }
    @Test void aLoadedWindowCareerStartsTheNextSeasonExactlyLikeTheOriginal(@TempDir Path dir) throws Exception {
        var c=fundedController();var content=ManagerControllerTest.content();TransferControllerTest.playSeason(c);
        try(var db=Database.open(dir.resolve("d.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(content));c.attachSavegame(store,id);
            var loaded=ManagerController.fromSavegame(store,id,content);assertEquals(CareerPhase.TRANSFER_WINDOW,loaded.career().phase());
            c.startNextSeason();loaded.startNextSeason();
            assertEquals(evidence(c.career()),evidence(loaded.career()));assertEquals(c.career().revision(),storedRevision(db,id),"the new season is saved too");
        }
    }
}
