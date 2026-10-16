package io.github.unofficialret3.cssim.manager.persistence;
import java.util.List;
/** The storable form of a career: a small hot document plus append-only history rows. All payloads are canonical JSON text.
 * Rows carry only what a database needs to index; the payload holds the full record.
 * @param hot hot document: current and archived seasons without history, career journal, market without decisions
 * @param ledger every ledger entry, per club in booking order
 * @param results every official series with its season
 * @param ranking every ranking result in completion order
 * @param reports every weekly development report
 * @param journal the season input journals, one scope per season
 * @param outcomes every decided offer in decision order
 */
public record CareerImage(String hot,List<LedgerRow> ledger,List<ResultRow> results,List<RankingRow> ranking,List<ReportRow> reports,List<JournalRow> journal,List<OutcomeRow> outcomes) {
    /** Copies the lists.
     * @throws NullPointerException if input is null
     */
    public CareerImage { java.util.Objects.requireNonNull(hot);ledger=List.copyOf(ledger);results=List.copyOf(results);ranking=List.copyOf(ranking);reports=List.copyOf(reports);journal=List.copyOf(journal);outcomes=List.copyOf(outcomes); }
    /** One ledger entry.
     * @param club owning club
     * @param entryId booking identity
     * @param seq position in the club's ledger
     * @param week absolute week
     * @param kind entry kind name
     * @param amount signed cents
     * @param payload full entry
     */
    public record LedgerRow(String club,String entryId,int seq,int week,String kind,long amount,String payload) { }
    /** One official series.
     * @param fixtureId fixture identity
     * @param seq global completion order
     * @param season one-based season
     * @param winner winning club
     * @param eventHash event stream digest
     * @param payload full result including the replay journal
     * @param sha256 digest of the payload
     */
    public record ResultRow(String fixtureId,int seq,int season,String winner,String eventHash,String payload,String sha256) { }
    /** One ranking result.
     * @param seq completion order
     * @param fixtureId fixture identity
     * @param payload full result
     */
    public record RankingRow(int seq,String fixtureId,String payload) { }
    /** One weekly development report.
     * @param week absolute week
     * @param inputDigest report input digest
     * @param payload full report
     * @param sha256 digest of the payload
     */
    public record ReportRow(int week,String inputDigest,String payload,String sha256) { }
    /** One accepted season command.
     * @param scope {@code season:<n>}
     * @param seq position within the scope
     * @param commandId command identity
     * @param payload full command
     */
    public record JournalRow(String scope,int seq,String commandId,String payload) { }
    /** One decided offer.
     * @param seq decision order
     * @param offerId offer identity
     * @param accepted whether a contract was created
     * @param reason explanation
     * @param week decision week
     */
    public record OutcomeRow(int seq,String offerId,boolean accepted,String reason,int week) { }
}
