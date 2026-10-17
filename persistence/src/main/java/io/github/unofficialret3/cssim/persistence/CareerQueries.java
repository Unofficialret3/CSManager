package io.github.unofficialret3.cssim.persistence;
import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.manager.finance.LedgerEntry;
import io.github.unofficialret3.cssim.manager.persistence.FinanceCodec;
import io.github.unofficialret3.cssim.manager.transfer.OfferOutcome;
import io.github.unofficialret3.cssim.manager.world.*;
import java.sql.*;
import java.util.*;
/** Read-only questions about a saved career: contracts, transfers, money, results, market decisions and retirements.
 * Every query has an explicit order and returns an empty list when there is nothing; none of them changes the file. */
public final class CareerQueries {
    /** One contract as stored, player or coach.
     * @param kind {@code PLAYER} or {@code COACH}
     * @param contractId contract identity
     * @param subject career player ID or coach ID
     * @param club employer
     * @param startWeek first week, inclusive
     * @param endWeek first week without the contract, exclusive
     * @param weeklyCents wage per week
     * @param ended whether the contract is in history
     */
    public record ContractRowView(String kind,String contractId,String subject,ClubId club,int startWeek,int endWeek,long weeklyCents,boolean ended) { }
    /** A club transfer with a fee.
     * @param offerId offer that created it
     * @param from selling club
     * @param to buying club
     * @param week week the fee was booked
     * @param feeCents fee in cents
     */
    public record PlayerMove(String offerId,ClubId from,ClubId to,int week,long feeCents) { }
    /** One stored series.
     * @param fixtureId fixture identity
     * @param winner winning club
     * @param scoreA map wins of team A
     * @param scoreB map wins of team B
     * @param eventHash event stream digest
     */
    public record ResultSummary(String fixtureId,String winner,int scoreA,int scoreB,String eventHash) { }
    private final Database db;
    /** Creates the query facade.
     * @param db open savegame
     * @throws NullPointerException if db is null
     */
    public CareerQueries(Database db) { this.db=Objects.requireNonNull(db); }
    private <T> T read(Database.SqlWork<T> work) { try { return db.inTransaction(work); } catch(SQLException e) { throw new IllegalStateException("Query failed: "+e.getMessage(),e); } }
    /** Lists a club's player and coach contracts, soonest first.
     * @param id stored career
     * @param club employer
     * @return contracts ordered by start, end, then subject
     */
    public List<ContractRowView> contractTimeline(SqliteCareerStore.CareerId id,ClubId club) {
        return read(c-> { var out=new ArrayList<ContractRowView>();
            try(var s=c.prepareStatement("SELECT kind,contract_id,subject,club,start_week,end_week,weekly,ended FROM contract_row WHERE career_id=? AND club=? ORDER BY start_week,end_week,subject,ord")) {
                s.setString(1,id.value());s.setString(2,club.value());try(var r=s.executeQuery()) { while(r.next())out.add(new ContractRowView(r.getString(1),r.getString(2),r.getString(3),new ClubId(r.getString(4)),r.getInt(5),r.getInt(6),r.getLong(7),r.getInt(8)==1)); } }
            return out; });
    }
    /** Lists every contract of a player or coach, in the order they began.
     * @param id stored career
     * @param subject career player ID or coach ID
     * @return contracts ordered by start, end, then club
     */
    public List<ContractRowView> contractsOf(SqliteCareerStore.CareerId id,String subject) {
        return read(c-> { var out=new ArrayList<ContractRowView>();
            try(var s=c.prepareStatement("SELECT kind,contract_id,subject,club,start_week,end_week,weekly,ended FROM contract_row WHERE career_id=? AND subject=? ORDER BY start_week,end_week,club,ord")) {
                s.setString(1,id.value());s.setString(2,subject);try(var r=s.executeQuery()) { while(r.next())out.add(new ContractRowView(r.getString(1),r.getString(2),r.getString(3),new ClubId(r.getString(4)),r.getInt(5),r.getInt(6),r.getLong(7),r.getInt(8)!=0)); } }
            return out; });
    }
    /** Lists a club's signings: contracts created by accepted offers, current and past.
     * @param id stored career
     * @param club employer
     * @return player contracts whose identity starts with {@code contract-}, soonest first
     */
    public List<ContractRowView> signingsOfClub(SqliteCareerStore.CareerId id,ClubId club) { return contractTimeline(id,club).stream().filter(r->r.kind().equals("PLAYER")&&r.contractId().startsWith("contract-")).toList(); }
    /** Lists the fee-bearing club transfers of a player, found through the seller's fee booking of the contract's offer.
     * @param id stored career
     * @param player career identity
     * @return moves in booking order
     */
    public List<PlayerMove> movesOfPlayer(SqliteCareerStore.CareerId id,CareerPlayerId player) {
        return read(c-> { var out=new ArrayList<PlayerMove>();
            try(var s=c.prepareStatement("SELECT k.contract_id,k.club,e.club,e.week,e.amount FROM contract_row k JOIN ledger_entry e ON e.career_id=k.career_id AND e.entry_id='transfer-in-'||substr(k.contract_id,10) AND e.kind='TRANSFER_IN' WHERE k.career_id=? AND k.kind='PLAYER' AND k.subject=? AND k.contract_id LIKE 'contract-%' ORDER BY e.week,k.start_week,k.contract_id")) {
                s.setString(1,id.value());s.setString(2,player.value());try(var r=s.executeQuery()) { while(r.next())out.add(new PlayerMove(r.getString(1).substring(9),new ClubId(r.getString(3)),new ClubId(r.getString(2)),r.getInt(4),r.getLong(5))); } }
            return out; });
    }
    /** Lists a club's bookings in a week range.
     * @param id stored career
     * @param club club
     * @param fromWeek first absolute week, inclusive
     * @param toWeek last absolute week, inclusive
     * @return entries in booking order
     */
    public List<LedgerEntry> ledgerByClubAndWeek(SqliteCareerStore.CareerId id,ClubId club,int fromWeek,int toWeek) {
        return read(c-> { var out=new ArrayList<LedgerEntry>();
            try(var s=c.prepareStatement("SELECT payload FROM ledger_entry WHERE career_id=? AND club=? AND week BETWEEN ? AND ? ORDER BY seq")) {
                s.setString(1,id.value());s.setString(2,club.value());s.setInt(3,fromWeek);s.setInt(4,toWeek);try(var r=s.executeQuery()) { while(r.next())out.add(FinanceCodec.decodeEntry(JsonParser.parse(r.getString(1)))); } }
            return out; });
    }
    /** Lists the series of a season in completion order.
     * @param id stored career
     * @param season one-based season
     * @return summaries, empty for an unknown season
     */
    public List<ResultSummary> resultsOfSeason(SqliteCareerStore.CareerId id,int season) {
        return read(c-> { var out=new ArrayList<ResultSummary>();
            try(var s=c.prepareStatement("SELECT fixture_id,winner,event_hash,payload FROM series_result WHERE career_id=? AND season=? ORDER BY seq")) {
                s.setString(1,id.value());s.setInt(2,season);try(var r=s.executeQuery()) { while(r.next()) { var p=(Map<?,?>)JsonParser.parse(r.getString(4));out.add(new ResultSummary(r.getString(1),r.getString(2),((Number)p.get("scoreA")).intValue(),((Number)p.get("scoreB")).intValue(),r.getString(3))); } } }
            return out; });
    }
    /** Lists every decided offer.
     * @param id stored career
     * @return outcomes in decision order
     */
    public List<OfferOutcome> marketOutcomes(SqliteCareerStore.CareerId id) {
        return read(c-> { var out=new ArrayList<OfferOutcome>();
            try(var s=c.prepareStatement("SELECT offer_id,accepted,reason,week FROM market_outcome WHERE career_id=? ORDER BY seq")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())out.add(new OfferOutcome(r.getString(1),r.getInt(2)==1,r.getString(3),r.getInt(4))); } }
            return out; });
    }
    /** Lists the careers that left the game.
     * @param id stored career
     * @return retirements in departure order
     */
    public List<Retirement> retiredPlayers(SqliteCareerStore.CareerId id) {
        return read(c-> { var out=new ArrayList<Retirement>();
            try(var s=c.prepareStatement("SELECT player,week,reason FROM retired_player WHERE career_id=? ORDER BY ord")) { s.setString(1,id.value());try(var r=s.executeQuery()) { while(r.next())out.add(new Retirement(new CareerPlayerId(r.getString(1)),r.getInt(2),r.getString(3))); } }
            return out; });
    }
}
