package io.github.unofficialret3.cssim.persistence;
import java.sql.*;
import java.util.List;
/** Ordered, forward-only schema migrations tracked in {@code PRAGMA user_version}. */
public final class Migrations {
    /** The schema version this build reads and writes. */
    public static final int CURRENT=2;
    /** Statements per version, index 0 creating version 1. */
    private static final List<List<String>> STEPS=List.of(Schema.V1,Schema.V2);
    /** Statics only. */
    private Migrations() { }
    /** Brings a connection to {@link #CURRENT}, atomically.
     * @param connection open connection with auto-commit enabled
     * @return the version before migration
     * @throws SQLException if a statement fails; the whole migration is rolled back
     * @throws IllegalStateException if the file is newer than this build
     */
    public static int migrate(Connection connection) throws SQLException { return migrate(connection,STEPS); }
    /** Migrates with an explicit ordered step list, so a future version can be rehearsed in tests.
     * @param connection open connection with auto-commit enabled
     * @param steps statements per version, index 0 creating version 1; the target version is the list size
     * @return the version before migration
     * @throws SQLException if a statement fails; the whole migration is rolled back
     * @throws IllegalStateException if the file is newer than the step list
     */
    static int migrate(Connection connection,List<List<String>> steps) throws SQLException {
        int target=steps.size();int from;try(var s=connection.createStatement();var r=s.executeQuery("PRAGMA user_version")) { r.next();from=r.getInt(1); }
        if(from>target)throw new IllegalStateException("Savegame schema "+from+" is newer than supported "+target);
        if(from==target)return from;
        connection.setAutoCommit(false);
        try(var s=connection.createStatement()) {
            for(int v=from;v<target;v++)for(var sql:steps.get(v))s.execute(sql);
            s.execute("PRAGMA user_version="+target);connection.commit();
        } catch(SQLException | RuntimeException failure) { connection.rollback();throw failure; }
        finally { connection.setAutoCommit(true); }
        return from;
    }
}
