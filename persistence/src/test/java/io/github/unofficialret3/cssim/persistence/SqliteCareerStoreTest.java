package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
class SqliteCareerStoreTest {
    static String evidence(CareerState c) { var all=new ArrayList<>(c.archive());if(c.season().phase()==SeasonPhase.SEASON_FINISHED)all.add(new SeasonReport(c.season()));return new CareerReport(c,all,Optional.empty()).canonicalJson(); }
    static long count(Database db,String table) throws Exception { return db.inTransaction(c->{ try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM "+table)) { r.next();return r.getLong(1); } }); }
    static SqliteCareerStore.CareerId newCareer(SqliteCareerStore store,CareerState c) throws Exception { return store.create(c.season().seed(),ContentFingerprint.of(ScriptedMarket.shortInputs())); }
    @Test void aSavedCareerLoadsBackWithIdenticalEvidenceAndSavingAgainDuplicatesNothing(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();var base=ScriptedMarket.shortInputs();
        try(var db=Database.open(dir.resolve("a.db"))) {
            var store=new SqliteCareerStore(db);var id=newCareer(store,w.getFirst());
            assertTrue(store.save(id,w.getFirst()).wrote());assertEquals(evidence(w.getFirst()),evidence(store.load(id,base)));
            long ledger=count(db,"ledger_entry"),results=count(db,"series_result");
            assertFalse(store.save(id,w.getFirst()).wrote(),"the same revision is a no-op");assertEquals(ledger,count(db,"ledger_entry"));assertEquals(results,count(db,"series_result"));
            assertTrue(store.save(id,w.getLast()).wrote());assertEquals(evidence(w.getLast()),evidence(store.load(id,base)));
            assertEquals(56,count(db,"series_result"),"two seasons of 28, season one stored once");
        }
    }
    @Test void anOlderRevisionIsRefusedAndChangesNothing(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();
        try(var db=Database.open(dir.resolve("b.db"))) {
            var store=new SqliteCareerStore(db);var id=newCareer(store,w.getFirst());store.save(id,w.getLast());long rows=count(db,"ledger_entry");
            assertThrows(IllegalStateException.class,()->store.save(id,w.getFirst()));assertEquals(rows,count(db,"ledger_entry"));
            assertEquals(evidence(w.getLast()),evidence(store.load(id,ScriptedMarket.shortInputs())));
        }
    }
    @Test void aFailureHalfWayThroughASaveLeavesThePreviousStateLoadable(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();var base=ScriptedMarket.shortInputs();
        try(var db=Database.open(dir.resolve("c.db"))) {
            var store=new SqliteCareerStore(db);var id=newCareer(store,w.getFirst());store.save(id,w.getFirst());long ledger=count(db,"ledger_entry"),snapshots=count(db,"snapshot");
            for(var stage:List.of("after-snapshot","after-ledger","after-results")) {
                store.failAfterForTest(stage);
                assertThrows(IllegalStateException.class,()->store.save(id,w.getLast()),stage);
                assertEquals(ledger,count(db,"ledger_entry"),stage);assertEquals(snapshots,count(db,"snapshot"),stage);
                assertEquals(evidence(w.getFirst()),evidence(store.load(id,base)),stage);
            }
            store.failAfterForTest(null);assertTrue(store.save(id,w.getLast()).wrote(),"a later save still works");
        }
    }
    @Test void aRunningSeriesIsRefused(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();var c=CareerState.initial(42,ScriptedMarket.fundedCard(),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),base.setup().mapPool().stream().map(x->x.map().mapId().value()).toList());
        var s=c.season();var f=s.nextFixture().orElseThrow();var p=io.github.unofficialret3.cssim.manager.match.ManagerMatchAdapter.prepare(s.world(),s.development(),f,s.controlledClub(),base,s.revision());
        var running=CareerCoordinator.apply(c,new CareerCommand.ApplySeason("b",c.revision(),new SeasonCommand.BeginMatch("begin",s.revision(),p)));
        try(var db=Database.open(dir.resolve("d.db"))) { var store=new SqliteCareerStore(db);var id=newCareer(store,c);assertThrows(IllegalArgumentException.class,()->store.save(id,running));assertEquals(0,count(db,"snapshot")); }
    }
    @Test void aDifferentContentFingerprintAndATamperedSnapshotBlockLoading(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();var base=ScriptedMarket.shortInputs();
        try(var db=Database.open(dir.resolve("e.db"))) {
            var store=new SqliteCareerStore(db);var id=newCareer(store,w.getFirst());store.save(id,w.getFirst());
            var s=base.setup();var other=base.withSetup(new io.github.unofficialret3.cssim.engine.core.FullMatchSetup(s.teamA(),s.teamB(),s.mapPool(),new io.github.unofficialret3.cssim.engine.core.MatchFormat(3,1,1,60,500_000)));
            var failure=assertThrows(IllegalStateException.class,()->store.load(id,other));assertTrue(failure.getMessage().contains("content"));
            db.inTransaction(c->{ try(var st=c.createStatement()) { st.execute("UPDATE snapshot SET payload=replace(payload,'\"week\":4','\"week\":3')"); } return 0; });
            assertThrows(IllegalStateException.class,()->store.load(id,base),"the stored digest no longer matches");
        }
    }
    @Test void twoCareersInOneFileStayApart(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();var base=ScriptedMarket.shortInputs();
        try(var db=Database.open(dir.resolve("f.db"))) {
            var store=new SqliteCareerStore(db);var a=newCareer(store,w.getFirst());var b=newCareer(store,w.getLast());store.save(a,w.getFirst());store.save(b,w.getLast());
            assertEquals(evidence(w.getFirst()),evidence(store.load(a,base)));assertEquals(evidence(w.getLast()),evidence(store.load(b,base)));
            assertEquals(2,store.list().size());store.delete(a);assertEquals(1,store.list().size());assertEquals(evidence(w.getLast()),evidence(store.load(b,base)));
            assertThrows(IllegalStateException.class,()->store.load(a,base));
        }
    }
    @Test void aSecondWriterWaitsForTheFirstInsteadOfFailing(@TempDir Path dir) throws Exception {
        var w=CodecFixtures.windows();var file=dir.resolve("g.db");
        try(var one=Database.open(file);var two=Database.open(file)) {
            var storeOne=new SqliteCareerStore(one);var id=newCareer(storeOne,w.getFirst());storeOne.save(id,w.getFirst());
            var started=new CountDownLatch(1);
            var holder=Executors.newSingleThreadExecutor();
            var blocking=holder.submit(()-> { one.inTransaction(c-> { try(var st=c.createStatement()) { st.execute("UPDATE career SET seed=seed"); started.countDown();Thread.sleep(400); } catch(InterruptedException e) { throw new IllegalStateException(e); } return 0; });return 0; });
            assertTrue(started.await(5,TimeUnit.SECONDS));
            long t0=System.nanoTime();var storeTwo=new SqliteCareerStore(two);assertTrue(storeTwo.save(id,w.getLast()).wrote());
            assertTrue((System.nanoTime()-t0)>=100_000_000L,"the second save had to wait");blocking.get();holder.shutdown();
            assertEquals(evidence(w.getLast()),evidence(storeOne.load(id,ScriptedMarket.shortInputs())));
        }
    }
}
