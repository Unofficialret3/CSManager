package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.persistence.*;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import java.sql.*;
import java.time.Instant;
import java.util.*;
/** Stores careers in a savegame file: one transaction per accepted revision, a small hot snapshot per stable boundary and append-only history.
 * The in-memory {@link CareerState} stays the truth at runtime; this class never decides anything. Not thread-safe; one store per {@link Database}. */
public final class SqliteCareerStore {
    /** Identity of one career inside a file.
     * @param value stable identifier
     */
    public record CareerId(String value) { }
    /** What a save did.
     * @param revision revision now stored
     * @param wrote false if that revision was already stored
     * @param payloadBytes size of the hot snapshot in characters
     * @param millis wall time of the save, diagnostic only
     */
    public record SaveResult(long revision,boolean wrote,int payloadBytes,long millis) { }
    /** One stored career.
     * @param id identity
     * @param seed world seed
     * @param revision latest stored revision, -1 if nothing saved yet
     * @param createdUtc creation time, metadata only
     */
    public record CareerSummary(CareerId id,long seed,long revision,String createdUtc) { }
    /** Number of recent stable snapshots kept besides every season-end snapshot. */
    static final int KEEP_RECENT=8;
    /** Season-end snapshots kept; only the newest snapshot is ever loaded, the rest are restore points. */
    static final int KEEP_WINDOWS=3;
    private final Database db;
    private String failAfter;
    /** Creates a store over an open database.
     * @param db open savegame
     * @throws NullPointerException if db is null
     */
    public SqliteCareerStore(Database db) { this.db=Objects.requireNonNull(db); }
    /** Test seam: makes the next saves fail after the named stage (after-snapshot, after-ledger, after-results) to prove atomicity.
     * Package-private because only the store's own tests may break a save on purpose.
     * @param stage stage name or null to disable
     */
    void failAfterForTest(String stage) { failAfter=stage; }
    private void stage(String name) { if(name.equals(failAfter))throw new IllegalStateException("Injected failure "+name); }
    /** Registers a new career.
     * @param seed world seed
     * @param contentFingerprint fingerprint of the engine content it is played with
     * @return its identity
     */
    public CareerId create(long seed,String contentFingerprint) {
        var id=new CareerId(UUID.randomUUID().toString());
        run(c-> { try(var s=c.prepareStatement("INSERT INTO career(id,seed,schema_version,content_fingerprint,rules_hash,created_utc) VALUES(?,?,?,?,?,?)")) { s.setString(1,id.value());s.setLong(2,seed);s.setInt(3,CareerCodec.VERSION);s.setString(4,contentFingerprint);s.setString(5,"");s.setString(6,Instant.now().toString());s.executeUpdate(); }return 0; });
        return id;
    }
    /** Lists stored careers.
     * @return summaries ordered by creation then identity
     */
    public List<CareerSummary> list() {
        return run(c-> { var out=new ArrayList<CareerSummary>();
            try(var s=c.createStatement();var r=s.executeQuery("SELECT k.id,k.seed,COALESCE((SELECT MAX(revision) FROM snapshot WHERE career_id=k.id),-1),k.created_utc FROM career k ORDER BY k.created_utc,k.id")) { while(r.next())out.add(new CareerSummary(new CareerId(r.getString(1)),r.getLong(2),r.getLong(3),r.getString(4))); }
            return out; });
    }
    /** Opens the readable match and player history of the stored careers.
     * @return query facade over the same file
     */
    public CareerHistory history() { return new CareerHistory(db); }
    /** Opens the contract, transfer and money queries of the stored careers.
     * @return query facade over the same file
     */
    public CareerQueries queries() { return new CareerQueries(db); }
    /** Deletes a career and all its history.
     * @param id career to delete
     */
    public void delete(CareerId id) { run(c-> { try(var s=c.prepareStatement("DELETE FROM career WHERE id=?")) { s.setString(1,id.value());s.executeUpdate(); }return 0; }); }
    /** Saves the career at its current revision atomically.
     * @param id registered career
     * @param career stable career, no series running
     * @return what happened
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if a series is running
     * @throws IllegalStateException if the revision is older than the stored one, conflicts with it, or the write fails; nothing is changed then
     */
    public SaveResult save(CareerId id,CareerState career) {
        long t0=System.nanoTime();var image=CareerCodec.split(career);long revision=career.revision();String sha=CareerReport.sha(image.hot());
        return run(c-> {
            long stored=-1;String storedSha=null;
            try(var s=c.prepareStatement("SELECT revision,sha256 FROM snapshot WHERE career_id=? ORDER BY revision DESC LIMIT 1")) { s.setString(1,id.value());try(var r=s.executeQuery()) { if(r.next()) { stored=r.getLong(1);storedSha=r.getString(2); } } }
            if(revision<stored)throw new IllegalStateException("Revision "+revision+" is older than the stored revision "+stored);
            if(revision==stored) { if(!sha.equals(storedSha))throw new IllegalStateException("Revision "+revision+" is already stored with different content");return new SaveResult(revision,false,image.hot().length(),(System.nanoTime()-t0)/1_000_000); }
            try(var s=c.prepareStatement("INSERT INTO snapshot(career_id,revision,kind,payload,sha256) VALUES(?,?,?,?,?)")) { s.setString(1,id.value());s.setLong(2,revision);s.setString(3,kind(career));s.setString(4,image.hot());s.setString(5,sha);s.executeUpdate(); }
            stage("after-snapshot");
            insertLedger(c,id,image);stage("after-ledger");
            insertResults(c,id,image);stage("after-results");
            insertRest(c,id,image);
            requireCounts(c,id,image);writeProjections(c,id,career);HistoryWriter.write(c,id,career);prune(c,id);
            return new SaveResult(revision,true,image.hot().length(),(System.nanoTime()-t0)/1_000_000);
        });
    }
    /** Replaces the current-state tables that make contracts and retirements queryable; they are derived from the snapshot and rewritten with every revision. */
    private void writeProjections(Connection c,CareerId id,CareerState career) throws SQLException {
        try(var s=c.prepareStatement("DELETE FROM contract_row WHERE career_id=?")) { s.setString(1,id.value());s.executeUpdate(); }
        try(var s=c.prepareStatement("DELETE FROM retired_player WHERE career_id=?")) { s.setString(1,id.value());s.executeUpdate(); }
        var contracts=career.season().contracts();int ord=0;
        try(var s=c.prepareStatement("INSERT INTO contract_row(career_id,ord,contract_id,kind,subject,club,start_week,end_week,weekly,ended) VALUES(?,?,?,?,?,?,?,?,?,?)")) {
            for(int pass=0;pass<4;pass++) {
                boolean ended=pass%2==1;
                if(pass<2)for(var k:ended?contracts.ended():contracts.active()) { row(s,id,ord++,k.id(),"PLAYER",k.player().value(),k.club().value(),k.startWeek(),k.endWeek(),k.weeklyCents(),ended); }
                else for(var k:ended?contracts.endedCoaches():contracts.coaches()) { row(s,id,ord++,k.id(),"COACH",k.coachId(),k.club().value(),k.startWeek(),k.endWeek(),k.weeklyCents(),ended); }
            }
            s.executeBatch();
        }
        try(var s=c.prepareStatement("INSERT INTO retired_player(career_id,ord,player,week,reason) VALUES(?,?,?,?,?)")) {
            int i=0;for(var r:career.season().retirements()) { s.setString(1,id.value());s.setInt(2,i++);s.setString(3,r.player().value());s.setInt(4,r.week());s.setString(5,r.reason());s.addBatch(); }
            s.executeBatch();
        }
    }
    private static void row(PreparedStatement s,CareerId id,int ord,String contract,String kind,String subject,String club,int start,int end,long weekly,boolean ended) throws SQLException {
        s.setString(1,id.value());s.setInt(2,ord);s.setString(3,contract);s.setString(4,kind);s.setString(5,subject);s.setString(6,club);s.setInt(7,start);s.setInt(8,end);s.setLong(9,weekly);s.setInt(10,ended?1:0);s.addBatch();
    }
    private static String kind(CareerState c) { return c.season().phase()==SeasonPhase.SEASON_FINISHED?"WINDOW":"WEEK"; }
    private void insertLedger(Connection c,CareerId id,CareerImage image) throws SQLException {
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO ledger_entry(career_id,club,entry_id,seq,week,kind,amount,payload) VALUES(?,?,?,?,?,?,?,?)")) {
            for(var r:image.ledger()) { s.setString(1,id.value());s.setString(2,r.club());s.setString(3,r.entryId());s.setInt(4,r.seq());s.setInt(5,r.week());s.setString(6,r.kind());s.setLong(7,r.amount());s.setString(8,r.payload());s.addBatch(); }
            s.executeBatch();
        }
    }
    private void insertResults(Connection c,CareerId id,CareerImage image) throws SQLException {
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO series_result(career_id,fixture_id,seq,season,winner,event_hash,payload,sha256) VALUES(?,?,?,?,?,?,?,?)")) {
            for(var r:image.results()) { s.setString(1,id.value());s.setString(2,r.fixtureId());s.setInt(3,r.seq());s.setInt(4,r.season());s.setString(5,r.winner());s.setString(6,r.eventHash());s.setString(7,r.payload());s.setString(8,r.sha256());s.addBatch(); }
            s.executeBatch();
        }
    }
    private void insertRest(Connection c,CareerId id,CareerImage image) throws SQLException {
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO ranking_history(career_id,seq,fixture_id,payload) VALUES(?,?,?,?)")) { for(var r:image.ranking()) { s.setString(1,id.value());s.setInt(2,r.seq());s.setString(3,r.fixtureId());s.setString(4,r.payload());s.addBatch(); }s.executeBatch(); }
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO development_report(career_id,week,input_digest,payload,sha256) VALUES(?,?,?,?,?)")) { for(var r:image.reports()) { s.setString(1,id.value());s.setInt(2,r.week());s.setString(3,r.inputDigest());s.setString(4,r.payload());s.setString(5,r.sha256());s.addBatch(); }s.executeBatch(); }
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO command_journal(career_id,scope,seq,command_id,payload) VALUES(?,?,?,?,?)")) { for(var r:image.journal()) { s.setString(1,id.value());s.setString(2,r.scope());s.setInt(3,r.seq());s.setString(4,r.commandId());s.setString(5,r.payload());s.addBatch(); }s.executeBatch(); }
        try(var s=c.prepareStatement("INSERT OR IGNORE INTO market_outcome(career_id,seq,offer_id,accepted,reason,week) VALUES(?,?,?,?,?,?)")) { for(var r:image.outcomes()) { s.setString(1,id.value());s.setInt(2,r.seq());s.setString(3,r.offerId());s.setInt(4,r.accepted()?1:0);s.setString(5,r.reason());s.setInt(6,r.week());s.addBatch(); }s.executeBatch(); }
    }
    /** After an append-only insert the stored row counts must equal the image; a surplus or deficit means the history diverged. */
    private void requireCounts(Connection c,CareerId id,CareerImage image) throws SQLException {
        check(c,id,"ledger_entry",image.ledger().size());check(c,id,"series_result",image.results().size());check(c,id,"ranking_history",image.ranking().size());
        check(c,id,"development_report",image.reports().size());check(c,id,"command_journal",image.journal().size());check(c,id,"market_outcome",image.outcomes().size());
    }
    private void check(Connection c,CareerId id,String table,int expected) throws SQLException {
        try(var s=c.prepareStatement("SELECT COUNT(*) FROM "+table+" WHERE career_id=?")) { s.setString(1,id.value());try(var r=s.executeQuery()) { r.next();if(r.getInt(1)!=expected)throw new IllegalStateException("Stored "+table+" has "+r.getInt(1)+" rows but the career has "+expected+"; the history diverged"); } }
    }
    private void prune(Connection c,CareerId id) throws SQLException {
        try(var s=c.prepareStatement("DELETE FROM snapshot WHERE career_id=? AND kind<>'WINDOW' AND revision NOT IN (SELECT revision FROM snapshot WHERE career_id=? ORDER BY revision DESC LIMIT "+KEEP_RECENT+")")) { s.setString(1,id.value());s.setString(2,id.value());s.executeUpdate(); }
        try(var s=c.prepareStatement("DELETE FROM snapshot WHERE career_id=? AND kind='WINDOW' AND revision NOT IN (SELECT revision FROM snapshot WHERE career_id=? AND kind='WINDOW' ORDER BY revision DESC LIMIT "+KEEP_WINDOWS+")")) { s.setString(1,id.value());s.setString(2,id.value());s.executeUpdate(); }
    }
    /** Loads the latest stored revision.
     * @param id stored career
     * @param base loaded engine content; it must match the fingerprint the career was created with
     * @return the career at its latest stable boundary
     * @throws NullPointerException if an argument is null
     * @throws IllegalStateException if the career is unknown, nothing was saved, the content differs, or a digest or invariant fails
     */
    public CareerState load(CareerId id,MatchInputs base) {
        Objects.requireNonNull(base);
        var image=run(c-> {
            String fingerprint;try(var s=c.prepareStatement("SELECT content_fingerprint FROM career WHERE id=?")) { s.setString(1,id.value());try(var r=s.executeQuery()) { if(!r.next())throw new IllegalStateException("Unknown career "+id.value());fingerprint=r.getString(1); } }
            if(!fingerprint.equals(ContentFingerprint.of(base)))throw new IllegalStateException("The engine content differs from the content this career was played with");
            String hot,sha;try(var s=c.prepareStatement("SELECT payload,sha256 FROM snapshot WHERE career_id=? ORDER BY revision DESC LIMIT 1")) { s.setString(1,id.value());try(var r=s.executeQuery()) { if(!r.next())throw new IllegalStateException("Career "+id.value()+" has no saved snapshot");hot=r.getString(1);sha=r.getString(2); } }
            if(!CareerReport.sha(hot).equals(sha))throw new IllegalStateException("The stored snapshot digest does not match its content");
            return readImage(c,id,hot);
        });
        try { return CareerCodec.join(image,base); } catch(IllegalArgumentException failure) { throw new IllegalStateException("Stored career is inconsistent: "+failure.getMessage(),failure); }
    }
    private CareerImage readImage(Connection c,CareerId id,String hot) throws SQLException {
        var ledger=new ArrayList<CareerImage.LedgerRow>();var results=new ArrayList<CareerImage.ResultRow>();var ranking=new ArrayList<CareerImage.RankingRow>();var reports=new ArrayList<CareerImage.ReportRow>();var journal=new ArrayList<CareerImage.JournalRow>();var outcomes=new ArrayList<CareerImage.OutcomeRow>();
        try(var s=c.prepareStatement("SELECT club,entry_id,seq,week,kind,amount,payload FROM ledger_entry WHERE career_id=? ORDER BY club,seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())ledger.add(new CareerImage.LedgerRow(r.getString(1),r.getString(2),r.getInt(3),r.getInt(4),r.getString(5),r.getLong(6),r.getString(7))); } }
        try(var s=c.prepareStatement("SELECT fixture_id,seq,season,winner,event_hash,payload,sha256 FROM series_result WHERE career_id=? ORDER BY seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())results.add(new CareerImage.ResultRow(r.getString(1),r.getInt(2),r.getInt(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7))); } }
        try(var s=c.prepareStatement("SELECT seq,fixture_id,payload FROM ranking_history WHERE career_id=? ORDER BY seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())ranking.add(new CareerImage.RankingRow(r.getInt(1),r.getString(2),r.getString(3))); } }
        try(var s=c.prepareStatement("SELECT week,input_digest,payload,sha256 FROM development_report WHERE career_id=? ORDER BY week")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())reports.add(new CareerImage.ReportRow(r.getInt(1),r.getString(2),r.getString(3),r.getString(4))); } }
        try(var s=c.prepareStatement("SELECT scope,seq,command_id,payload FROM command_journal WHERE career_id=? ORDER BY scope,seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())journal.add(new CareerImage.JournalRow(r.getString(1),r.getInt(2),r.getString(3),r.getString(4))); } }
        try(var s=c.prepareStatement("SELECT seq,offer_id,accepted,reason,week FROM market_outcome WHERE career_id=? ORDER BY seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())outcomes.add(new CareerImage.OutcomeRow(r.getInt(1),r.getString(2),r.getInt(3)==1,r.getString(4),r.getInt(5))); } }
        return new CareerImage(hot,ledger,results,ranking,reports,journal,outcomes);
    }
    /** Runs work in a transaction and reports every failure as an unchecked exception with the original as cause. */
    private <T> T run(Database.SqlWork<T> work) {
        try { return db.inTransaction(work); }
        catch(SQLException failure) { throw new IllegalStateException("Savegame operation failed: "+failure.getMessage(),failure); }
    }
}
