package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CareerQueriesTest {
    record Env(Database db,CareerQueries q,SqliteCareerStore.CareerId id,CareerState career) { }
    static Env env(Path file) throws Exception {
        var db=Database.open(file);var store=new SqliteCareerStore(db);var career=CodecFixtures.windows().getLast();
        var id=store.create(42,ContentFingerprint.of(ScriptedMarket.shortInputs()));store.save(id,career);return new Env(db,new CareerQueries(db),id,career);
    }
    @Test void contractTimelinesEqualTheInMemoryContractsInSigningOrder(@TempDir Path dir) throws Exception {
        var e=env(dir.resolve("a.db"));try(var dbx=e.db()) {
            for(var club:e.career().season().world().clubs()) {
                var inMemory=new ArrayList<List<Object>>();var cs=e.career().season().contracts();
                for(var k:concat(cs.active(),cs.ended()))if(k.club().equals(club.id()))inMemory.add(List.of("PLAYER",k.id(),k.player().value(),k.startWeek(),k.endWeek(),k.weeklyCents()));
                for(var k:concat(cs.coaches(),cs.endedCoaches()))if(k.club().equals(club.id()))inMemory.add(List.of("COACH",k.id(),k.coachId(),k.startWeek(),k.endWeek(),k.weeklyCents()));
                var stored=e.q().contractTimeline(e.id(),club.id()).stream().map(r->List.<Object>of(r.kind(),r.contractId(),r.subject(),r.startWeek(),r.endWeek(),r.weeklyCents())).toList();
                assertEquals(new HashSet<>(inMemory),new HashSet<>(stored),club.id().value());assertEquals(inMemory.size(),stored.size());
                var sorted=new ArrayList<>(stored);sorted.sort(Comparator.comparingInt((List<Object> r)->(Integer)r.get(3)).thenComparingInt(r->(Integer)r.get(4)).thenComparing(r->(String)r.get(2)));assertEquals(sorted,stored,"ordered by start, end, subject");
            }
        }
    }
    private static <T> List<T> concat(List<T> a,List<T> b) { var l=new ArrayList<>(a);l.addAll(b);return l; }
    @Test void theSoldPlayersMovesAndFeeAreFoundInTheHistory(@TempDir Path dir) throws Exception {
        var e=env(dir.resolve("b.db"));try(var dbx=e.db()) {
            var sold=e.career().season().contracts().active().stream().filter(x->x.id().equals("contract-hook-transfer")).findFirst().orElseThrow().player();
            var moves=e.q().movesOfPlayer(e.id(),sold);
            assertEquals(1,moves.stream().filter(m->m.offerId().equals("hook-transfer")).count());
            var move=moves.stream().filter(m->m.offerId().equals("hook-transfer")).findFirst().orElseThrow();
            assertEquals("club-02",move.from().value());assertEquals("club-01",move.to().value());assertEquals(250_000,move.feeCents());assertEquals(4,move.week());
            assertTrue(moves.size()>=1);
            var free=new CareerPlayerId("free-agent-01");assertEquals(List.of(),e.q().movesOfPlayer(e.id(),new CareerPlayerId("player-040")).stream().filter(m->m.feeCents()>0).toList());assertNotNull(free);
        }
    }
    @Test void ledgerWindowsAndSeasonResultsMatchTheInMemoryState(@TempDir Path dir) throws Exception {
        var e=env(dir.resolve("c.db"));try(var dbx=e.db()) {
            var club=new ClubId("club-01");var expected=e.career().season().finance().ledger(club).entries().stream().filter(x->x.week()>=3&&x.week()<=6).toList();
            assertEquals(expected,e.q().ledgerByClubAndWeek(e.id(),club,3,6));assertEquals(List.of(),e.q().ledgerByClubAndWeek(e.id(),club,900,901));
            for(int season=1;season<=2;season++) {
                var inMemory=(season==1?e.career().archive().getFirst().state():e.career().season()).results().stream().map(r->List.<Object>of(r.fixtureId().value(),r.winner().value(),r.scoreA(),r.scoreB(),r.eventHash())).toList();
                assertEquals(inMemory,e.q().resultsOfSeason(e.id(),season).stream().map(r->List.<Object>of(r.fixtureId(),r.winner(),r.scoreA(),r.scoreB(),r.eventHash())).toList());
            }
            assertEquals(List.of(),e.q().resultsOfSeason(e.id(),9));
        }
    }
    @Test void marketDecisionsRetirementsAndSigningsAreQueryable(@TempDir Path dir) throws Exception {
        var e=env(dir.resolve("d.db"));try(var dbx=e.db()) {
            assertEquals(e.career().transfers().history(),e.q().marketOutcomes(e.id()));
            assertEquals(e.career().season().retirements(),e.q().retiredPlayers(e.id()));
            var signings=e.q().signingsOfClub(e.id(),new ClubId("club-03"));assertTrue(signings.stream().anyMatch(s->s.contractId().equals("contract-hook-fa-buyer")));
            assertTrue(signings.stream().allMatch(s->s.contractId().startsWith("contract-")));
        }
    }
}
