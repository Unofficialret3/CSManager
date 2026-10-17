package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.match.FastSeries;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LargeWorldSaveTest {
    static String evidence(CareerState c) { var all=new ArrayList<>(c.archive());if(c.season().phase()==SeasonPhase.SEASON_FINISHED)all.add(new SeasonReport(c.season()));return new CareerReport(c,all,Optional.empty()).canonicalJson(); }
    @Test void aMidSeasonLargeWorldCareerSavesAndLoadsBackIdentically(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var start=CareerState.initial(5,ScriptedMarket.fundedWorld(40),Optional.empty(),io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled(),maps);
        var captured=new CareerState[1];int[] n={0};
        CareerRunner.resume(start,base,1,x->{},c->c,(label,c)->{ if(label.startsWith("series:")&&++n[0]==250&&captured[0]==null)captured[0]=c; },false,new FastSeries());
        var mid=captured[0];assertNotNull(mid);
        try(var db=Database.open(dir.resolve("large.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(5,ContentFingerprint.of(base));
            long t0=System.nanoTime();var saved=store.save(id,mid);long saveMs=(System.nanoTime()-t0)/1_000_000;
            t0=System.nanoTime();var loaded=store.load(id,base);long loadMs=(System.nanoTime()-t0)/1_000_000;
            System.out.println("DBG large save ms="+saveMs+" load ms="+loadMs+" hotChars="+saved.payloadBytes()+" file="+Files.size(dir.resolve("large.db")));
            assertEquals(evidence(mid),evidence(loaded));assertEquals(mid.revision(),loaded.revision());
            assertEquals(mid.season().tournaments(),loaded.season().tournaments());assertEquals(mid.trophies(),loaded.trophies(),"titles survive a save");assertFalse(mid.trophies().isEmpty(),"some tournament was finished by series 250");assertEquals(mid.season().ranking(),loaded.season().ranking());
        }
    }
}
