package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.match.FastSeries;
import io.github.unofficialret3.cssim.manager.season.*;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** A large-world season that is saved in the middle, loaded and finished equals the uninterrupted run, and two uninterrupted runs of one seed are identical. */
class LargeWorldResumeTest {
    static String evidence(CareerState c) { var all=new ArrayList<>(c.archive());if(c.season().phase()==SeasonPhase.SEASON_FINISHED)all.add(new SeasonReport(c.season()));return CareerReport.sha(new CareerReport(c,all,Optional.empty()).canonicalJson()); }
    @Test void resumingFromTheSavegameGivesTheSameSeasonAsNeverStopping() throws Exception {
        var base=ScriptedMarket.shortInputs();var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var rules=ScriptedMarket.fundedWorld(40);var devRules=io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson.bundled();
        var start=CareerState.initial(9,rules,Optional.empty(),devRules,maps);
        var captured=new CareerState[1];int[] n={0};
        var whole=CareerRunner.resume(start,base,1,x->{},c->c,(label,c)->{ if(label.startsWith("series:")&&++n[0]==700&&captured[0]==null)captured[0]=c; },false,new FastSeries());
        var again=CareerRunner.resume(start,base,1,x->{},c->c,(l,c)->{ },false,new FastSeries());
        assertEquals(evidence(whole.career()),evidence(again.career()),"one seed, one season");
        var dir=Files.createTempDirectory("resume");
        try(var db=Database.open(dir.resolve("r.db"))) {
            var store=new SqliteCareerStore(db);var id=store.create(9,ContentFingerprint.of(base));store.save(id,captured[0]);
            var loaded=store.load(id,base);
            var resumed=CareerRunner.resume(loaded,base,1,x->{},c->c,(l,c)->{ },false,new FastSeries());
            assertEquals(evidence(whole.career()),evidence(resumed.career()),"a saved and loaded mid-season career finishes exactly like the original");
            assertEquals(whole.career().revision(),resumed.career().revision());
        }
    }
}
