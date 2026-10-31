package io.github.unofficialret3.cssim.manager.view;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.contracts.CoachCandidate;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Read-only market view: strangers appear only as {@link PlayerEstimate}, the own club is exact elsewhere.
 * @param club viewing club
 * @param marketOpen whether offers and hires are legal at this boundary
 * @param clubTransfersOpen whether fees may change hands, true only in the transfer window
 * @param freeAgents estimates of every free agent still on the market, by career ID
 * @param clubs other clubs with estimates of their registered players
 * @param mail offers addressed to or sent by the club; buyer and seller post carry different keys for one offer
 * @param recent the latest decided offers with their reasons
 * @param coaches the fixed coach catalog with minimum wages but no quality values
 */
public record TransferView(ClubId club,boolean marketOpen,boolean clubTransfersOpen,List<PlayerEstimate> freeAgents,List<ClubRow> clubs,List<Mail> mail,List<OfferOutcome> recent,List<CoachRow> coaches) {
    /** Another club as seen from outside.
     * @param club club identity
     * @param name club name
     * @param players estimates of its registered players
     */
    public record ClubRow(ClubId club,String name,List<PlayerEstimate> players) { }
    /** One piece of post.
     * @param key {@code buy:<offer>} for the buyer's copy, {@code sell:<offer>} for the seller's copy
     * @param offer the proposal
     * @param sellerAccepted whether the selling club agreed
     * @param playerAccepted whether the player agreed
     */
    public record Mail(String key,ContractOffer offer,boolean sellerAccepted,boolean playerAccepted) { }
    /** A hireable coach as shown to the club.
     * @param id candidate identity
     * @param specialty trained category
     * @param minimumWeeklyCents lowest wage
     */
    public record CoachRow(String id,String specialty,long minimumWeeklyCents) { }
    /** Copies lists.
     * @throws NullPointerException if input is null
     */
    public TransferView { freeAgents=List.copyOf(freeAgents);clubs=List.copyOf(clubs);mail=List.copyOf(mail);recent=List.copyOf(recent);coaches=List.copyOf(coaches);Objects.requireNonNull(club); }
    /** Projects the market for one club.
     * @param career current career
     * @param club viewing club
     * @return projection
     * @throws IllegalArgumentException if the club is unknown
     */
    public static TransferView of(CareerState career,ClubId club) {
        var s=career.season();s.world().club(club);var phase=s.phase();
        boolean open=phase==SeasonPhase.MATCH_PENDING||phase==SeasonPhase.TOURNAMENT_REPORT||phase==SeasonPhase.SEASON_FINISHED;
        var free=new ArrayList<PlayerEstimate>();
        for(var p:s.world().players().stream().sorted(Comparator.comparing(CareerPlayer::id)).toList())
            if(s.world().ownerOf(p.id()).isEmpty()&&career.archivedPlayer(p.id()).isEmpty())free.add(PlayerEstimate.noisy(p,margin(career,p.id()),s.seed()));
        var others=new ArrayList<ClubRow>();
        for(var c:s.world().clubs())if(!c.id().equals(club))others.add(new ClubRow(c.id(),c.name(),c.registeredRoster().stream().map(id->PlayerEstimate.noisy(s.world().player(id),margin(career,id),s.seed())).toList()));
        var mail=new ArrayList<Mail>();
        for(var o:career.transfers().open()) {
            var a=career.transfers().agreement(o.id());boolean sa=a.map(TransferAgreement::sellerAccepted).orElse(false),pa=a.map(TransferAgreement::playerAccepted).orElse(false);
            if(o.buyer().equals(club))mail.add(new Mail("buy:"+o.id(),o,sa,pa));
            if(o.seller().equals(Optional.of(club)))mail.add(new Mail("sell:"+o.id(),o,sa,pa));
        }
        var history=career.transfers().history();var recent=history.subList(Math.max(0,history.size()-10),history.size());
        var coaches=CoachCandidate.catalog().stream().map(c->new CoachRow(c.id(),c.specialty().name(),c.minimumWeeklyCents())).toList();
        return new TransferView(club,open,career.season().transferWindowOpen(),free,others,mail,recent,coaches);
    }
    /** Margin of the estimate the human club sees for a player: narrowed by scouting in the large world, otherwise the fixed margin. */
    private static double margin(CareerState career,CareerPlayerId player) {
        return io.github.unofficialret3.cssim.manager.management.ManagementService.available(career)?io.github.unofficialret3.cssim.manager.management.ManagementService.marginOf(career,player):PlayerEstimate.MARGIN;
    }
    /** Checks an offer with exactly the rules acceptance uses.
     * @param career current career
     * @param offer proposal
     * @return verdict with reason and the liquidity figures
     */
    public static OfferService.Verdict preview(CareerState career,ContractOffer offer) { return OfferService.preview(career,offer); }
}
