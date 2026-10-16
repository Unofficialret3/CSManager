package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.development.DevelopmentRulesJson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
/** Saving, ending the process, loading in a new JVM and playing on must give the same bytes as never having stopped. */
class ResumeDeterminismTest {
    @Test void resumingFromAnySavedBoundaryEqualsTheUninterruptedRun(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();var rules=ScriptedMarket.fundedCard();
        var maps=base.setup().mapPool().stream().map(m->m.map().mapId().value()).toList();
        var initial=CareerState.initial(42,rules,Optional.empty(),DevelopmentRulesJson.bundled(),maps);
        var wanted=List.of("series:season-1-week-2-qf-2","window-start:1","window-after-hook:1");
        var files=new LinkedHashMap<String,Path>();var ids=new LinkedHashMap<String,SqliteCareerStore.CareerId>();
        var result=CareerRunner.resume(initial,base,2,r->{ },ScriptedMarket::firstWindow,(label,career)-> {
            if(!wanted.contains(label))return;
            try(var db=Database.open(dir.resolve(label.replace(':','_')+".db"))) {
                var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(base));store.save(id,career);files.put(label,dir.resolve(label.replace(':','_')+".db"));ids.put(label,id);
            }
        },false);
        assertTrue(result.report().collapse().isEmpty());assertEquals(wanted.size(),files.size(),"every boundary was saved");
        var expected=result.report().canonicalJson()+"\n";
        var java=Path.of(System.getProperty("java.home"),"bin","java").toString();var cp=System.getProperty("java.class.path");var procs=new LinkedHashMap<String,Process>();
        for(var label:wanted) {
            var out=dir.resolve("out-"+label.replace(':','_'));
            procs.put(label,new ProcessBuilder(java,"--enable-native-access=ALL-UNNAMED","-cp",cp,ResumeMain.class.getName(),files.get(label).toString(),ids.get(label).value(),"2",Boolean.toString(label.startsWith("window-after-hook")),out.toString())
                .redirectErrorStream(true).redirectOutput(dir.resolve(label.replace(':','_')+".log").toFile()).start());
        }
        for(var e:procs.entrySet()) {
            assertEquals(0,e.getValue().waitFor(),()->"child failed for "+e.getKey()+": "+read(dir.resolve(e.getKey().replace(':','_')+".log")));
            assertEquals(expected,Files.readString(dir.resolve("out-"+e.getKey().replace(':','_')).resolve("career-summary.json")),"resume from "+e.getKey());
        }
    }
    private static String read(Path p) { try { return Files.readString(p); } catch(Exception e) { return "?"; } }
}
