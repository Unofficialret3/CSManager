package io.github.unofficialret3.cssim.persistence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;
class DatabaseTest {
    @Test void anEmptyFileIsMigratedToTheCurrentVersionAndReopeningIsANoOp(@TempDir Path dir) throws Exception {
        var file=dir.resolve("a.db");
        try(var db=Database.open(file)) { assertEquals(Migrations.CURRENT,db.version());assertTrue(db.tables().containsAll(java.util.List.of("career","snapshot"))); }
        try(var db=Database.open(file)) { assertEquals(Migrations.CURRENT,db.version()); }
    }
    @Test void aNewerFileIsRejectedAndLeftUntouched(@TempDir Path dir) throws Exception {
        var file=dir.resolve("b.db");
        try(var c=DriverManager.getConnection("jdbc:sqlite:"+file);var s=c.createStatement()) { s.execute("PRAGMA user_version="+(Migrations.CURRENT+1));s.execute("CREATE TABLE marker(x)"); }
        var before=Files.readAllBytes(file);
        var failure=assertThrows(IllegalStateException.class,()->Database.open(file));
        assertTrue(failure.getMessage().contains("b.db"));assertArrayEquals(before,Files.readAllBytes(file));
    }
    @Test void anExceptionRollsTheTransactionBack(@TempDir Path dir) throws Exception {
        try(var db=Database.open(dir.resolve("c.db"))) {
            assertThrows(IllegalArgumentException.class,()->db.inTransaction(c->{ try(var s=c.createStatement()) { s.execute("INSERT INTO career(id,seed,schema_version,content_fingerprint,rules_hash,created_utc) VALUES('x',1,1,'f','h','t')"); }
                throw new IllegalArgumentException("boom"); }));
            assertEquals(Integer.valueOf(0),db.<Integer>inTransaction(c->{ try(var s=c.createStatement();var r=s.executeQuery("SELECT COUNT(*) FROM career")) { r.next();return r.getInt(1); } }));
            assertEquals(Integer.valueOf(1),db.<Integer>inTransaction(c->{ try(var s=c.createStatement()) { s.execute("INSERT INTO career(id,seed,schema_version,content_fingerprint,rules_hash,created_utc) VALUES('x',1,1,'f','h','t')"); } return 1; }));
        }
    }
    @Test void foreignKeysAreEnforced(@TempDir Path dir) throws Exception {
        try(var db=Database.open(dir.resolve("d.db"))) {
            assertThrows(SQLException.class,()->db.inTransaction(c->{ try(var s=c.createStatement()) { s.execute("INSERT INTO snapshot(career_id,revision,kind,payload,sha256) VALUES('nobody',1,'WEEK','{}','00')"); } return 0; }));
        }
    }
}
