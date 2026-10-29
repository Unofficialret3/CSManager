package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.match.FastSeries;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.tournament.Prizes;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CareerHistoryTest {
    Path dir0;Database db;SqliteCareerStore store;SqliteCareerStore.CareerId id;CareerState mid,end;
    @BeforeAll void playAndSave() throws Exception {
        var base=ScriptedMarket.shortInputs();var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var start=CareerState.initial(3,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        int[] n={0};var captured=new CareerState[1];
        var r=CareerRunner.resume(start,base,1,x->{},c->c,(label,c)->{ if(label.startsWith("series:")&&++n[0]==600&&captured[0]==null)captured[0]=c; },false,new FastSeries());
        mid=captured[0];end=r.career();
        dir0=Files.createTempDirectory("history");db=Database.open(dir0.resolve("history.db"));store=new SqliteCareerStore(db);id=store.create(3,ContentFingerprint.of(base));
        long t0=System.nanoTime();var first=store.save(id,mid);long midMs=(System.nanoTime()-t0)/1_000_000;t0=System.nanoTime();var last=store.save(id,end);long endMs=(System.nanoTime()-t0)/1_000_000;
        t0=System.nanoTime();var back=store.load(id,base);long loadMs=(System.nanoTime()-t0)/1_000_000;
        System.out.println("MEASURED save mid-season "+midMs+" ms, save at season end "+endMs+" ms ("+end.season().results().size()+" series, hot "+last.payloadBytes()+" chars), load at season end "+loadMs+" ms, file "+Files.size(dir0.resolve("history.db"))+" bytes");
        for(var q:java.util.List.of("SELECT SUM(LENGTH(payload)) FROM command_journal","SELECT SUM(LENGTH(payload)) FROM series_result","SELECT SUM(LENGTH(payload)) FROM development_report","SELECT SUM(LENGTH(payload)) FROM ledger_entry","SELECT SUM(LENGTH(payload)) FROM ranking_history","SELECT SUM(LENGTH(payload)) FROM snapshot","SELECT COUNT(*) FROM player_series_stat","SELECT COUNT(*) FROM series_history"))
            System.out.println("SIZE "+q.substring(7)+" = "+count(db,q));
        assertEquals(end.season().results().size(),back.season().results().size());assertEquals(end.trophies(),back.trophies());
    }
    @AfterAll void close() { db.close(); }
    static long count(Database db,String sql) throws Exception { return db.inTransaction(c->{ try(var s=c.createStatement();var r=s.executeQuery(sql)) { r.next();return r.getLong(1); } }); }
    @Test void everySeriesAndEveryPlayerStatLineIsStoredExactlyOnceAcrossSaves() throws Exception {
        int series=end.season().results().size();
        assertEquals(series,count(db,"SELECT COUNT(*) FROM series_history"));assertEquals(10L*series,count(db,"SELECT COUNT(*) FROM player_series_stat"));
        assertEquals(series,count(db,"SELECT COUNT(DISTINCT fixture_id) FROM series_history"));
        store.save(id,end);assertEquals(10L*series,count(db,"SELECT COUNT(*) FROM player_series_stat"),"saving again duplicates nothing");
    }
    @Test void tournamentPlacementsAndPrizesAddUpToTheSeasonPoolsExactly() throws Exception {
        var s=end.season();var w=s.rules().world().orElseThrow();long pools=0;int clubsInEvents=0;
        for(var t:s.tournaments()) { pools+=Prizes.poolCents(w,t);clubsInEvents+=t.seeding().size(); }
        assertEquals(s.tournaments().size(),count(db,"SELECT COUNT(*) FROM tournament_history"));assertEquals(clubsInEvents,count(db,"SELECT COUNT(*) FROM tournament_placement"));
        assertEquals(pools,count(db,"SELECT SUM(prize_cents) FROM tournament_placement"));
        var history=new CareerHistory(db);var major=s.tournaments().stream().filter(t->t.major()).findFirst().orElseThrow();
        var finishes=history.finishes(id,major.id().value());assertEquals(32,finishes.size());assertEquals("WINNER",finishes.getFirst().placement());assertEquals(major.champion().orElseThrow(),finishes.getFirst().club());
        assertEquals(Prizes.poolCents(w,major),finishes.stream().mapToLong(CareerHistory.Finish::prizeCents).sum());
    }
    @Test void aPlayersHistoryListsEverySeriesTitlesAndTotalsThatAgreeWithTheState() throws Exception {
        var s=end.season();var history=new CareerHistory(db);
        var champion=s.tournaments().stream().filter(t->t.major()).findFirst().orElseThrow().champion().orElseThrow();
        var star=s.world().club(champion).registeredRoster().getFirst();
        var lines=history.statLines(id,star);
        long expected=s.results().stream().filter(r->r.players().stream().anyMatch(p->p.careerId().equals(star))).count();
        assertEquals(expected,lines.size());assertTrue(lines.size()>=5);
        for(int i=1;i<lines.size();i++)assertTrue(lines.get(i-1).week()<=lines.get(i).week()||lines.get(i-1).season()<lines.get(i).season(),"played order");
        var totals=history.totals(id,star);assertEquals(lines.size(),totals.series());assertEquals(lines.stream().mapToInt(CareerHistory.StatLine::kills).sum(),totals.kills());assertTrue(totals.averageRating().isPresent());
        var titles=history.titlesOfPlayer(id,star);assertTrue(titles.stream().anyMatch(t->t.tournamentId().endsWith("major")&&t.points()==3),"the Major winner has the Major title");
        assertEquals(end.trophyPoints(star),titles.stream().mapToInt(CareerHistory.Title::points).sum());
        assertTrue(history.titlesOfClub(id,champion).stream().anyMatch(t->t.endsWith("major")));
        assertTrue(history.prizeMoney(id,champion)>0);assertEquals(0,history.statLines(id,new CareerPlayerId("nobody")).size());
    }
    @Test void headToHeadCountsAgreeWithTheResults() throws Exception {
        var s=end.season();var history=new CareerHistory(db);var a=new ClubId("club-01");var b=new ClubId("club-02");
        long wa=0,wb=0;for(var r:s.results()) { var p=s.preparedFor(r.fixtureId()).orElseThrow();boolean ab=p.clubA().equals(a)&&p.clubB().equals(b)||p.clubA().equals(b)&&p.clubB().equals(a);if(ab) { if(r.winner().equals(a))wa++;else wb++; } }
        assertArrayEquals(new int[]{(int)wa,(int)wb},history.headToHead(id,a,b));
    }
}
