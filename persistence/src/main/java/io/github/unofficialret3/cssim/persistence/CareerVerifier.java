package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.batch.MatchInputs;
import io.github.unofficialret3.cssim.batch.MatchSession;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.manager.career.CareerReport;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.match.CompletedSeries;
import java.sql.*;
import java.util.*;
/** Reads a savegame and reports damage instead of throwing: file integrity, digests, redundant columns against payloads, the join of snapshot and history,
 * and optionally a replay of stored series against their recorded event hashes. Never changes the file. */
public final class CareerVerifier {
    /** How thorough a verification is. */
    public enum Depth {
        /** Integrity, digests, columns, snapshot and history cross-links. */ QUICK,
        /** Quick checks plus replaying stored series through the engine. */ DEEP
    }
    /** One detected problem.
     * @param table where it was found
     * @param key which row or object
     * @param message what is wrong
     */
    public record Finding(String table,String key,String message) { }
    /** Result of a verification.
     * @param ok true if nothing was found
     * @param findings every problem in discovery order
     * @param replaysChecked number of series replayed
     */
    public record VerificationReport(boolean ok,List<Finding> findings,int replaysChecked) { }
    private final Database db;
    /** Creates a verifier over an open database.
     * @param db open savegame
     * @throws NullPointerException if db is null
     */
    public CareerVerifier(Database db) { this.db=Objects.requireNonNull(db); }
    /** Verifies one career.
     * @param id stored career
     * @param depth thoroughness
     * @param base loaded engine content the career was played with
     * @param replays number of series to replay in deep mode, spread over the whole history
     * @return report with every finding
     * @throws NullPointerException if an argument is null
     */
    public VerificationReport verify(SqliteCareerStore.CareerId id,Depth depth,MatchInputs base,int replays) {
        var findings=new ArrayList<Finding>();int replayed=0;
        try {
            db.inTransaction(c-> { checks(c,id,findings);return 0; });
        } catch(SQLException | RuntimeException failure) { findings.add(new Finding("sqlite","-",String.valueOf(failure.getMessage()))); }
        CareerState career=null;
        try { career=new SqliteCareerStore(db).load(id,base); }
        catch(RuntimeException failure) { findings.add(new Finding(tableOf(String.valueOf(failure.getMessage())),id.value(),String.valueOf(failure.getMessage()))); }
        if(depth==Depth.DEEP&&career!=null)replayed=replay(career,replays,findings);
        return new VerificationReport(findings.isEmpty(),List.copyOf(findings),replayed);
    }
    /** Guesses the table from a load failure message so the finding points at the right place. */
    private static String tableOf(String message) {
        String m=message.toLowerCase(Locale.ROOT);
        if(m.contains("ranking"))return "ranking_history";if(m.contains("ledger"))return "ledger_entry";if(m.contains("journal"))return "command_journal";
        if(m.contains("report")||m.contains("development"))return "development_report";if(m.contains("result")||m.contains("snapshot of")||m.contains("series"))return "series_result";if(m.contains("snapshot"))return "snapshot";
        return "career";
    }
    private void checks(Connection c,SqliteCareerStore.CareerId id,List<Finding> out) throws SQLException {
        try(var s=c.createStatement();var r=s.executeQuery("PRAGMA integrity_check")) { while(r.next())if(!"ok".equals(r.getString(1)))out.add(new Finding("sqlite","integrity",r.getString(1))); }
        try(var s=c.createStatement();var r=s.executeQuery("PRAGMA foreign_key_check")) { while(r.next())out.add(new Finding(r.getString(1),String.valueOf(r.getLong(2)),"foreign key violation")); }
        try(var s=c.prepareStatement("SELECT revision,payload,sha256 FROM snapshot WHERE career_id=? ORDER BY revision")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())if(!CareerReport.sha(r.getString(2)).equals(r.getString(3)))out.add(new Finding("snapshot","revision "+r.getLong(1),"digest mismatch")); } }
        try(var s=c.prepareStatement("SELECT club,entry_id,week,kind,amount,payload FROM ledger_entry WHERE career_id=? ORDER BY club,seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next()) {
            var p=(Map<?,?>)JsonParser.parse(r.getString(6));
            if(!r.getString(2).equals(p.get("id"))||r.getInt(3)!=((Number)p.get("week")).intValue()||!r.getString(4).equals(p.get("kind"))||r.getLong(5)!=((Number)p.get("amount")).longValue())out.add(new Finding("ledger_entry",r.getString(1)+"/"+r.getString(2),"columns disagree with the stored entry")); } } }
        try(var s=c.prepareStatement("SELECT fixture_id,winner,event_hash,payload,sha256 FROM series_result WHERE career_id=? ORDER BY seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next()) {
            if(!CareerReport.sha(r.getString(4)).equals(r.getString(5))) { out.add(new Finding("series_result",r.getString(1),"digest mismatch"));continue; }
            var p=(Map<?,?>)JsonParser.parse(r.getString(4));
            if(!r.getString(2).equals(p.get("winner"))||!r.getString(3).equals(p.get("eventHash")))out.add(new Finding("series_result",r.getString(1),"columns disagree with the stored result")); } } }
        try(var s=c.prepareStatement("SELECT week,input_digest,payload,sha256 FROM development_report WHERE career_id=? ORDER BY week")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next()) {
            if(!CareerReport.sha(r.getString(3)).equals(r.getString(4))) { out.add(new Finding("development_report","week "+r.getInt(1),"digest mismatch"));continue; }
            var p=(Map<?,?>)JsonParser.parse(r.getString(3));
            if(!r.getString(2).equals(p.get("inputDigest"))||r.getInt(1)!=((Number)p.get("absoluteWeek")).intValue())out.add(new Finding("development_report","week "+r.getInt(1),"columns disagree with the stored report")); } } }
    }
    /** Replays an evenly spread sample of stored series and compares the event hash and map score. */
    private int replay(CareerState career,int wanted,List<Finding> out) {
        var all=new ArrayList<CompletedSeries>();var preparedBy=new HashMap<String,io.github.unofficialret3.cssim.manager.match.PreparedMatch>();
        var seasons=new ArrayList<io.github.unofficialret3.cssim.manager.season.SeasonState>();career.archive().forEach(r->seasons.add(r.state()));seasons.add(career.season());
        for(var s:seasons)for(var r:s.results()) { all.add(r);preparedBy.put(r.fixtureId().value(),s.preparedFor(r.fixtureId()).orElseThrow()); }
        int n=Math.min(wanted,all.size());int checked=0;
        for(int k=0;k<n;k++) {
            var r=all.get(n==1?0:(int)((long)k*(all.size()-1)/(n-1)));var p=preparedBy.get(r.fixtureId().value());
            try {
                var session=MatchSession.replay(p.inputs(),r.replayJson());int calls=0;
                while(!session.engine().isFinished()) { session.advance(1000,true);if(++calls>p.inputs().setup().format().maxTicksPerSeries()+100)throw new IllegalStateException("replay guard"); }
                var e=session.engine();
                if(e.isAborted()||!e.state().eventStream().contentHash().equals(r.eventHash())||e.seriesScore().wins(p.inputs().setup().teamA().id())!=r.scoreA()||e.seriesScore().wins(p.inputs().setup().teamB().id())!=r.scoreB())
                    out.add(new Finding("series_result",r.fixtureId().value(),"replay does not reproduce the stored event hash or score"));
            } catch(RuntimeException failure) { out.add(new Finding("series_result",r.fixtureId().value(),"replay failed: "+failure.getMessage())); }
            checked++;
        }
        return checked;
    }
}
