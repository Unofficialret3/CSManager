package io.github.unofficialret3.cssim.persistence;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
/** One open savegame file: WAL journal, enforced foreign keys, a busy timeout and explicit transactions.
 * Not thread-safe; use one instance per thread or serialize access. */
public final class Database implements AutoCloseable {
    /** Unit of work inside a transaction.
     * @param <T> result type
     */
    @FunctionalInterface public interface SqlWork<T> {
        /** Runs against the transaction's connection.
         * @param connection connection with an open transaction
         * @return result
         * @throws SQLException on database failure
         */
        T run(Connection connection) throws SQLException;
    }
    private final Connection connection;
    private final Path file;
    /** Wraps an already configured connection. */
    private Database(Connection connection,Path file) { this.connection=connection;this.file=file; }
    /** Opens or creates a savegame file and migrates it to the supported version.
     * @param file database path; created if absent
     * @return open database
     * @throws NullPointerException if file is null
     * @throws IllegalStateException if the file is newer than this build or cannot be opened; the file is not modified in the newer case
     */
    public static Database open(Path file) {
        Objects.requireNonNull(file);Connection c=null;
        try {
            var props=new java.util.Properties();props.setProperty("transaction_mode","IMMEDIATE");
            c=DriverManager.getConnection("jdbc:sqlite:"+file.toAbsolutePath(),props);
            try(var s=c.createStatement()) { s.execute("PRAGMA busy_timeout=5000"); }
            try(var s=c.createStatement();var r=s.executeQuery("PRAGMA user_version")) { r.next();int v=r.getInt(1);if(v>Migrations.CURRENT)throw new IllegalStateException("Savegame "+file+" has schema "+v+", this build supports up to "+Migrations.CURRENT); }
            try(var s=c.createStatement()) { s.execute("PRAGMA journal_mode=WAL");s.execute("PRAGMA foreign_keys=ON");s.execute("PRAGMA busy_timeout=5000"); }
            Migrations.migrate(c);return new Database(c,file);
        } catch(SQLException failure) { closeQuietly(c);throw new IllegalStateException("Cannot open savegame "+file+": "+failure.getMessage(),failure); }
        catch(IllegalStateException failure) { closeQuietly(c);throw failure; }
    }
    private static void closeQuietly(Connection c) { if(c!=null)try { c.close(); } catch(SQLException ignored) { } }
    /** Runs work in one transaction: commit on return, rollback on any exception.
     * @param work the work
     * @param <T> result type
     * @return the work's result
     * @throws SQLException if the work or the commit fails; nothing is persisted
     * @throws RuntimeException rethrown after rollback
     */
    public <T> T inTransaction(SqlWork<T> work) throws SQLException {
        connection.setAutoCommit(false);
        try { T result=work.run(connection);connection.commit();return result; }
        catch(SQLException | RuntimeException failure) { connection.rollback();throw failure; }
        finally { connection.setAutoCommit(true); }
    }
    /** Reads the schema version.
     * @return {@code user_version}
     */
    public int version() {
        try(var s=connection.createStatement();var r=s.executeQuery("PRAGMA user_version")) { r.next();return r.getInt(1); } catch(SQLException e) { throw new IllegalStateException(e); }
    }
    /** Lists the user tables, sorted.
     * @return table names
     */
    public List<String> tables() {
        var list=new ArrayList<String>();
        try(var s=connection.createStatement();var r=s.executeQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name")) { while(r.next())list.add(r.getString(1)); } catch(SQLException e) { throw new IllegalStateException(e); }
        return list;
    }
    /** Exposes the file for diagnostics.
     * @return path of the savegame
     */
    public Path file() { return file; }
    /** Closes the connection. */
    @Override public void close() { closeQuietly(connection); }
}
