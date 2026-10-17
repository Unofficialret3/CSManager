package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.persistence.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class CareerVerifierTest {
    record Saved(Database db,SqliteCareerStore store,SqliteCareerStore.CareerId id) { }
    static Saved saved(Path file) throws Exception {
        var db=Database.open(file);var store=new SqliteCareerStore(db);var id=store.create(42,ContentFingerprint.of(ScriptedMarket.shortInputs()));store.save(id,CodecFixtures.windows().getLast());return new Saved(db,store,id);
    }
    static void exec(Database db,String sql) throws Exception { db.inTransaction(c->{ try(var s=c.createStatement()) { s.execute(sql); } return 0; }); }
    @Test void anUntouchedSavegamePassesQuickAndDeepChecks(@TempDir Path dir) throws Exception {
        var s=saved(dir.resolve("a.db"));try(var dbx=s.db()) {
            var verifier=new CareerVerifier(s.db());var base=ScriptedMarket.shortInputs();
            var quick=verifier.verify(s.id(),CareerVerifier.Depth.QUICK,base,0);assertTrue(quick.ok(),quick.findings().toString());
            var deep=verifier.verify(s.id(),CareerVerifier.Depth.DEEP,base,2);assertTrue(deep.ok(),deep.findings().toString());assertEquals(2,deep.replaysChecked());
        }
    }
    @Test void everyKindOfDamageIsReportedWithItsPlace(@TempDir Path dir) throws Exception {
        var base=ScriptedMarket.shortInputs();
        var cases=new LinkedHashMap<String,String>();
        cases.put("ledger_entry","UPDATE ledger_entry SET amount=amount+1 WHERE rowid=(SELECT MIN(rowid) FROM ledger_entry)");
        cases.put("series_result","UPDATE series_result SET event_hash='"+"0".repeat(64)+"' WHERE rowid=(SELECT MIN(rowid) FROM series_result)");
        cases.put("snapshot","UPDATE snapshot SET payload=replace(payload,'\"week\":4','\"week\":3')");
        cases.put("development_report","UPDATE development_report SET payload=replace(payload,'\"wins\":','\"wins\":9') WHERE rowid=(SELECT MIN(rowid) FROM development_report)");
        cases.put("ranking_history","DELETE FROM ranking_history WHERE seq=(SELECT MAX(seq) FROM ranking_history)");
        int n=0;
        for(var c:cases.entrySet()) {
            var s=saved(dir.resolve("d"+(n++)+".db"));try(var dbx=s.db()) {
                exec(s.db(),c.getValue());var report=new CareerVerifier(s.db()).verify(s.id(),CareerVerifier.Depth.QUICK,base,0);
                assertFalse(report.ok(),c.getKey());assertTrue(report.findings().stream().anyMatch(f->f.table().equals(c.getKey())),c.getKey()+" -> "+report.findings());
            }
        }
    }
    @Test void deepVerificationCatchesAReplayAlteredBySomeoneWhoAlsoFixedTheDigest(@TempDir Path dir) throws Exception {
        var s=saved(dir.resolve("e.db"));try(var dbx=s.db()) {
            var base=ScriptedMarket.shortInputs();
            String fixture=s.db().inTransaction(c->{ try(var st=c.createStatement();var r=st.executeQuery("SELECT fixture_id,payload FROM series_result ORDER BY seq LIMIT 1")) { r.next();return r.getString(1)+"\u0000"+r.getString(2); } });
            var parts=fixture.split("\u0000",2);var json=(Map<String,Object>)new LinkedHashMap<>((Map<String,Object>)io.github.unofficialret3.cssim.engine.data.JsonParser.parse(parts[1]));
            String replay=(String)json.get("replay");json.put("replay",replay.replaceFirst("\"seed\":\"(-?\\d+)\"","\"seed\":\"1\""));
            String forged=io.github.unofficialret3.cssim.engine.data.JsonWriter.write(json);
            try(var c=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("e.db"));var st=c.prepareStatement("UPDATE series_result SET payload=?,sha256=? WHERE fixture_id=?")) { st.setString(1,forged);st.setString(2,CareerReport.sha(forged));st.setString(3,parts[0]);st.executeUpdate(); }
            var quick=new CareerVerifier(s.db()).verify(s.id(),CareerVerifier.Depth.QUICK,base,0);assertTrue(quick.ok(),"digests were forged consistently: "+quick.findings());
            var deep=new CareerVerifier(s.db()).verify(s.id(),CareerVerifier.Depth.DEEP,base,100);assertFalse(deep.ok());assertTrue(deep.findings().stream().anyMatch(f->f.table().equals("series_result")));
        }
    }
    @Test void aFutureSchemaVersionMigratesExistingDataWithoutLoss(@TempDir Path dir) throws Exception {
        var file=dir.resolve("f.db");final var s=saved(file);final long seed;try(var db=s.db()) { seed=s.store().list().getFirst().seed(); }
        try(var c=DriverManager.getConnection("jdbc:sqlite:"+file)) {
            assertEquals(Migrations.CURRENT,Migrations.migrate(c,List.of(Schema.V1,Schema.V2,List.of("ALTER TABLE career ADD COLUMN note TEXT"))),"from the current version");
            try(var st=c.createStatement();var r=st.executeQuery("PRAGMA user_version")) { r.next();assertEquals(Migrations.CURRENT+1,r.getInt(1)); }
            try(var st=c.createStatement();var r=st.executeQuery("SELECT seed,note FROM career")) { r.next();assertEquals(seed,r.getLong(1));assertNull(r.getString(2)); }
            try(var st=c.createStatement();var r=st.executeQuery("SELECT COUNT(*) FROM series_result")) { r.next();assertEquals(56,r.getInt(1)); }
        }
    }
}
