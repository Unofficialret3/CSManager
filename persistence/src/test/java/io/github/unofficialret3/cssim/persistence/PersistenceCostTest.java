package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.persistence.CodecFixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
/** Measures what saving costs; the loose bounds only catch pathological regressions, the printed values are the evidence. */
class PersistenceCostTest {
    @Test void savingAndLoadingCostsAreMeasured(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();var w=CodecFixtures.windows();var file=dir.resolve("cost.db");
        try(var db=Database.open(file)) {
            var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(base));
            for(var career:w) {
                var first=store.save(id,career);long t0=System.nanoTime();store.load(id,base);long loadMs=(System.nanoTime()-t0)/1_000_000;
                var again=store.save(id,career);
                System.out.println("PERSIST-COST season="+career.clock().seasonIndex()+" saveMs="+first.millis()+" noopSaveMs="+again.millis()+" loadMs="+loadMs+" hotChars="+first.payloadBytes()+" fileBytes="+Files.size(file));
                assertTrue(first.millis()<60_000&&loadMs<60_000);
            }
        }
        var json=new CareerReport(w.getLast(),w.getLast().archive(),java.util.Optional.empty()).canonicalJson().length();
        System.out.println("PERSIST-COST summaryJsonChars="+json+" walBytes="+(Files.exists(Path.of(file+"-wal"))?Files.size(Path.of(file+"-wal")):0));
    }
}
