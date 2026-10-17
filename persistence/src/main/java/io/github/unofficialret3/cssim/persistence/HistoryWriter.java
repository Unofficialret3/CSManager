package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.season.SeasonState;
import java.sql.*;
import java.util.*;
/** Writes the readable match and player history of a career: one row per series, one statistics line per player and series (every field the engine's {@code MatchStatistics} provides),
 * the placements and prizes of finished tournaments and every title. Rows are only ever inserted, never changed; a series or title already stored is skipped, so saving often costs little. */
final class HistoryWriter {
    /** Statics only. */
    private HistoryWriter() { }
    /** Appends everything of the career that is not stored yet.
     * @param c open transaction connection
     * @param id stored career
     * @param career stable career, archived seasons first
     * @throws SQLException if a statement fails
     */
    static void write(Connection c,SqliteCareerStore.CareerId id,CareerState career) throws SQLException {
        var seasons=new ArrayList<SeasonState>();career.archive().forEach(r->seasons.add(r.state()));seasons.add(career.season());
        var storedSeries=keys(c,"SELECT fixture_id FROM series_history WHERE career_id=?",id);
        var storedTournaments=keys(c,"SELECT tournament_id FROM tournament_history WHERE career_id=?",id);
        var prizes=new LinkedHashMap<String,Long>();
        for(var l:career.season().finance().ledgers())for(var e:l.entries())if(e.kind()==LedgerEntry.Kind.PRIZE)prizes.put(e.id(),e.amount());
        try(var series=c.prepareStatement("INSERT OR IGNORE INTO series_history(career_id,fixture_id,season,week,tournament_id,stage,best_of,club_a,club_b,winner,score_a,score_b,event_hash) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)");
            var stat=c.prepareStatement("INSERT OR IGNORE INTO player_series_stat(career_id,fixture_id,player,club,rounds,kills,team_kills,deaths,assists,damage,survived_rounds,traded_deaths,multi_kills,clutch_attempts,clutch_wins,rating) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");
            var tournament=c.prepareStatement("INSERT OR IGNORE INTO tournament_history(career_id,tournament_id,season,kind,tier,start_week,end_week,champion) VALUES(?,?,?,?,?,?,?,?)");
            var placement=c.prepareStatement("INSERT OR IGNORE INTO tournament_placement(career_id,tournament_id,club,placement,prize_cents) VALUES(?,?,?,?,?)");
            var trophy=c.prepareStatement("INSERT OR IGNORE INTO trophy_history(career_id,tournament_id,player,season,points) VALUES(?,?,?,?,?)")) {
            for(var s:seasons) {
                for(var r:s.results()) {
                    if(storedSeries.contains(r.fixtureId().value()))continue;
                    var t=s.tournamentOf(r.fixtureId()).orElseThrow();var f=t.fixture(r.fixtureId());var prepared=s.preparedFor(r.fixtureId()).orElseThrow();
                    series.setString(1,id.value());series.setString(2,r.fixtureId().value());series.setInt(3,s.seasonIndex());series.setInt(4,t.weekOf(f));series.setString(5,t.id().value());series.setString(6,f.stage());series.setInt(7,f.bestOf()==0?s.rules().bestOf():f.bestOf());
                    series.setString(8,prepared.clubA().value());series.setString(9,prepared.clubB().value());series.setString(10,r.winner().value());series.setInt(11,r.scoreA());series.setInt(12,r.scoreB());series.setString(13,r.eventHash());series.addBatch();
                    for(int i=0;i<r.players().size();i++) {
                        var p=r.players().get(i);var st=p.stats();var club=i<5?prepared.clubA():prepared.clubB();
                        stat.setString(1,id.value());stat.setString(2,r.fixtureId().value());stat.setString(3,p.careerId().value());stat.setString(4,club.value());stat.setInt(5,st.roundsPlayed());stat.setInt(6,st.enemyKills());stat.setInt(7,st.teamKills());
                        stat.setInt(8,st.deaths());stat.setInt(9,st.assists());stat.setDouble(10,st.enemyFirearmDamage());stat.setInt(11,st.survivedRounds());stat.setInt(12,st.tradedDeaths());
                        var hist=new TreeMap<String,Object>();st.multiKillHistogram().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->hist.put(Integer.toString(e.getKey()),e.getValue()));
                        stat.setString(13,JsonWriter.write(new LinkedHashMap<>(hist)));stat.setInt(14,st.clutchAttempts());stat.setInt(15,st.clutchWins());
                        if(st.rating().isPresent())stat.setDouble(16,st.rating().get());else stat.setNull(16,Types.REAL);stat.addBatch();
                    }
                }
                for(var t:s.tournaments()) {
                    if(!t.isFinished()||storedTournaments.contains(t.id().value()))continue;
                    tournament.setString(1,id.value());tournament.setString(2,t.id().value());tournament.setInt(3,s.seasonIndex());tournament.setString(4,t.kind().name());tournament.setInt(5,t.tier());tournament.setInt(6,t.week());tournament.setInt(7,t.endWeek());tournament.setString(8,t.champion().orElseThrow().value());tournament.addBatch();
                    for(var e:t.placements().entrySet()) {
                        placement.setString(1,id.value());placement.setString(2,t.id().value());placement.setString(3,e.getKey().value());placement.setString(4,e.getValue().name());
                        placement.setLong(5,prizes.getOrDefault("prize-"+t.id().value()+"-"+e.getKey().value(),0L));placement.addBatch();
                    }
                }
            }
            var all=new ArrayList<>(career.trophies());all.addAll(career.season().earnedTrophies());
            for(var t:all) { trophy.setString(1,id.value());trophy.setString(2,t.tournament().value());trophy.setString(3,t.player().value());trophy.setInt(4,t.seasonIndex());trophy.setInt(5,t.points());trophy.addBatch(); }
            series.executeBatch();stat.executeBatch();tournament.executeBatch();placement.executeBatch();trophy.executeBatch();
        }
    }
    private static Set<String> keys(Connection c,String sql,SqliteCareerStore.CareerId id) throws SQLException {
        var out=new LinkedHashSet<String>();
        try(var s=c.prepareStatement(sql)) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())out.add(r.getString(1)); } }
        return out;
    }
}
