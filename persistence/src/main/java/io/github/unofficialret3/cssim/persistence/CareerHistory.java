package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.manager.world.*;
import java.sql.*;
import java.util.*;
/** Read-only questions about the played history of a career: what a player did in every series, which titles a player or club won, how a tournament ended and how two clubs fared against each other.
 * All queries have an explicit order; an unknown identity gives an empty result. */
public final class CareerHistory {
    /** One player's statistics in one series (every field the engine's per-series statistics provide).
     * @param fixtureId series
     * @param season one-based season
     * @param week calendar week of the series
     * @param tournamentId tournament it belonged to
     * @param stage stage within the tournament
     * @param club the player's club in that series
     * @param opponent the other club
     * @param won whether the player's club won
     * @param rounds rounds played
     * @param kills enemy kills
     * @param teamKills team kills
     * @param deaths deaths
     * @param assists assists
     * @param damage enemy firearm damage
     * @param survivedRounds rounds survived
     * @param tradedDeaths deaths that were traded
     * @param clutchAttempts clutch situations
     * @param clutchWins clutches won
     * @param rating rating of this series, empty without rating rules
     */
    public record StatLine(String fixtureId,int season,int week,String tournamentId,String stage,ClubId club,ClubId opponent,boolean won,int rounds,int kills,int teamKills,int deaths,int assists,double damage,int survivedRounds,int tradedDeaths,int clutchAttempts,int clutchWins,Optional<Double> rating) { }
    /** Career totals of one player.
     * @param series series played
     * @param rounds rounds played
     * @param kills kills
     * @param deaths deaths
     * @param assists assists
     * @param damage damage
     * @param seriesWon series won
     * @param averageRating mean of the series ratings that exist, empty if none
     */
    public record Totals(int series,int rounds,int kills,int deaths,int assists,double damage,int seriesWon,Optional<Double> averageRating) { }
    /** A title.
     * @param tournamentId tournament won
     * @param season one-based season
     * @param points one for an ordinary title, three for a Major
     */
    public record Title(String tournamentId,int season,int points) { }
    /** A club's finish in a tournament.
     * @param tournamentId tournament
     * @param club club
     * @param placement finish such as WINNER or GROUP_EXIT
     * @param prizeCents prize money in cents
     */
    public record Finish(String tournamentId,ClubId club,String placement,long prizeCents) { }
    private final Database db;
    /** Creates the facade.
     * @param db open savegame
     * @throws NullPointerException if db is null
     */
    public CareerHistory(Database db) { this.db=Objects.requireNonNull(db); }
    private <T> T read(Database.SqlWork<T> work) { try { return db.inTransaction(work); } catch(SQLException e) { throw new IllegalStateException("Query failed: "+e.getMessage(),e); } }
    /** Lists every series a player played, in the order they were played.
     * @param id stored career
     * @param player career identity
     * @return one line per series
     */
    public List<StatLine> statLines(SqliteCareerStore.CareerId id,CareerPlayerId player) {
        return read(c-> { var out=new ArrayList<StatLine>();
            try(var s=c.prepareStatement("SELECT h.fixture_id,h.season,h.week,h.tournament_id,h.stage,p.club,CASE WHEN p.club=h.club_a THEN h.club_b ELSE h.club_a END,h.winner=p.club,p.rounds,p.kills,p.team_kills,p.deaths,p.assists,p.damage,p.survived_rounds,p.traded_deaths,p.clutch_attempts,p.clutch_wins,p.rating FROM player_series_stat p JOIN series_history h ON h.career_id=p.career_id AND h.fixture_id=p.fixture_id WHERE p.career_id=? AND p.player=? ORDER BY h.season,h.week,h.rowid")) {
                s.setString(1,id.value());s.setString(2,player.value());
                try(var r=s.executeQuery()) { while(r.next()) { double rating=r.getDouble(19);boolean none=r.wasNull();
                    out.add(new StatLine(r.getString(1),r.getInt(2),r.getInt(3),r.getString(4),r.getString(5),new ClubId(r.getString(6)),new ClubId(r.getString(7)),r.getBoolean(8),r.getInt(9),r.getInt(10),r.getInt(11),r.getInt(12),r.getInt(13),r.getDouble(14),r.getInt(15),r.getInt(16),r.getInt(17),r.getInt(18),none?Optional.empty():Optional.of(rating))); } } }
            return out; });
    }
    /** Sums a player's statistics over a whole career.
     * @param id stored career
     * @param player career identity
     * @return totals; all zero for a player who never played
     */
    public Totals totals(SqliteCareerStore.CareerId id,CareerPlayerId player) {
        var lines=statLines(id,player);int rounds=0,kills=0,deaths=0,assists=0,won=0;double damage=0,rating=0;int rated=0;
        for(var l:lines) { rounds+=l.rounds();kills+=l.kills();deaths+=l.deaths();assists+=l.assists();damage+=l.damage();if(l.won())won++;if(l.rating().isPresent()) { rating+=l.rating().get();rated++; } }
        return new Totals(lines.size(),rounds,kills,deaths,assists,damage,won,rated==0?Optional.empty():Optional.of(rating/rated));
    }
    /** Lists the titles a player won.
     * @param id stored career
     * @param player career identity
     * @return titles in tournament order
     */
    public List<Title> titlesOfPlayer(SqliteCareerStore.CareerId id,CareerPlayerId player) {
        return read(c-> { var out=new ArrayList<Title>();
            try(var s=c.prepareStatement("SELECT tournament_id,season,points FROM trophy_history WHERE career_id=? AND player=? ORDER BY season,rowid")) { s.setString(1,id.value());s.setString(2,player.value());try(var r=s.executeQuery()) { while(r.next())out.add(new Title(r.getString(1),r.getInt(2),r.getInt(3))); } }
            return out; });
    }
    /** Lists the tournaments a club won.
     * @param id stored career
     * @param club club
     * @return tournament identities in season order
     */
    public List<String> titlesOfClub(SqliteCareerStore.CareerId id,ClubId club) {
        return read(c-> { var out=new ArrayList<String>();
            try(var s=c.prepareStatement("SELECT tournament_id FROM tournament_history WHERE career_id=? AND champion=? ORDER BY season,start_week,rowid")) { s.setString(1,id.value());s.setString(2,club.value());try(var r=s.executeQuery()) { while(r.next())out.add(r.getString(1)); } }
            return out; });
    }
    /** Lists how every club finished a tournament, best first.
     * @param id stored career
     * @param tournamentId tournament
     * @return finishes ordered by prize, then club
     */
    public List<Finish> finishes(SqliteCareerStore.CareerId id,String tournamentId) {
        return read(c-> { var out=new ArrayList<Finish>();
            try(var s=c.prepareStatement("SELECT club,placement,prize_cents FROM tournament_placement WHERE career_id=? AND tournament_id=? ORDER BY prize_cents DESC,club")) { s.setString(1,id.value());s.setString(2,tournamentId);try(var r=s.executeQuery()) { while(r.next())out.add(new Finish(tournamentId,new ClubId(r.getString(1)),r.getString(2),r.getLong(3))); } }
            return out; });
    }
    /** Sums the prize money a club won over the whole career.
     * @param id stored career
     * @param club club
     * @return cents
     */
    public long prizeMoney(SqliteCareerStore.CareerId id,ClubId club) {
        return read(c-> { try(var s=c.prepareStatement("SELECT COALESCE(SUM(prize_cents),0) FROM tournament_placement WHERE career_id=? AND club=?")) { s.setString(1,id.value());s.setString(2,club.value());try(var r=s.executeQuery()) { r.next();return r.getLong(1); } } });
    }
    /** Counts how two clubs fared against each other.
     * @param id stored career
     * @param a first club
     * @param b second club
     * @return array of series won by a, series won by b
     */
    public int[] headToHead(SqliteCareerStore.CareerId id,ClubId a,ClubId b) {
        return read(c-> { try(var s=c.prepareStatement("SELECT COALESCE(SUM(winner=?),0),COALESCE(SUM(winner=?),0) FROM series_history WHERE career_id=? AND ((club_a=? AND club_b=?) OR (club_a=? AND club_b=?))")) {
            s.setString(1,a.value());s.setString(2,b.value());s.setString(3,id.value());s.setString(4,a.value());s.setString(5,b.value());s.setString(6,b.value());s.setString(7,a.value());
            try(var r=s.executeQuery()) { r.next();return new int[]{r.getInt(1),r.getInt(2)}; } } });
    }
}
