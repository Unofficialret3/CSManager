package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.season.SeasonCommand;
import io.github.unofficialret3.cssim.manager.world.*;
import io.github.unofficialret3.cssim.manager.transfer.ContractOffer;
import java.util.*;
/** Explicit revision-checked input to the whole career. */
public sealed interface CareerCommand permits CareerCommand.ApplySeason,CareerCommand.StartNextSeason,CareerCommand.SetActiveRoster,CareerCommand.SubmitOffer,CareerCommand.WithdrawOffer,CareerCommand.ResolveOffers,CareerCommand.AcceptSale,CareerCommand.AcceptPlayerTerms,CareerCommand.CompleteTransfer,CareerCommand.SignCoach,CareerCommand.ReleaseCoach,CareerCommand.ReleasePlayer,CareerCommand.RebootClub,CareerCommand.SetVetoPreferences,CareerCommand.UpgradeHq,CareerCommand.UpgradeScouting,CareerCommand.OrderScouting,CareerCommand.CancelScouting {
    /** Stable input identity for duplicate detection.
     * @return command identity
     */
    String id();
    /** Expected career revision, which is the season revision.
     * @return nonnegative revision
     */
    long revision();
    /** Forwards one season command unchanged to the season coordinator.
     * @param id career command identity
     * @param revision expected revision; must equal the wrapped command's revision
     * @param command wrapped season input
     */
    record ApplySeason(String id,long revision,SeasonCommand command) implements CareerCommand {
        /** Validates the wrapper.
         * @throws NullPointerException if a reference is null
         * @throws IllegalArgumentException if the id is blank or the revisions differ
         */
        public ApplySeason { Objects.requireNonNull(command);if(id==null||id.isBlank()||revision!=command.revision())throw new IllegalArgumentException("Invalid season wrapper"); }
    }
    /** Leaves the transfer window and starts the next season.
     * @param id command identity
     * @param revision expected career revision
     */
    record StartNextSeason(String id,long revision) implements CareerCommand {
        /** Validates the identity.
         * @throws IllegalArgumentException if the id is blank
         */
        public StartNextSeason { if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Chooses the five active players and the caller of a club from its registered players, e.g. to repair a roster after an expiry.
     * @param id command identity
     * @param revision expected career revision
     * @param club club to change
     * @param order five distinct registered players in slot order
     * @param igl caller, one of the five
     */
    record SetActiveRoster(String id,long revision,ClubId club,List<CareerPlayerId> order,CareerPlayerId igl) implements CareerCommand {
        /** Validates the identity and copies the order.
         * @throws NullPointerException if a reference is null
         * @throws IllegalArgumentException if the id is blank
         */
        public SetActiveRoster { Objects.requireNonNull(club);Objects.requireNonNull(igl);order=List.copyOf(order);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Stores a free-agent or renewal offer for resolution; it is neither a contract nor a payment.
     * @param id command identity
     * @param revision expected career revision
     * @param offer proposal; its own revision is provenance only
     */
    record SubmitOffer(String id,long revision,ContractOffer offer) implements CareerCommand {
        /** Validates the wrapper.
         * @throws NullPointerException if the offer is null
         * @throws IllegalArgumentException if the id is blank
         */
        public SubmitOffer { Objects.requireNonNull(offer);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Withdraws an open offer before it is resolved.
     * @param id command identity
     * @param revision expected career revision
     * @param offerId open offer to remove
     */
    record WithdrawOffer(String id,long revision,String offerId) implements CareerCommand {
        /** Validates the wrapper.
         * @throws IllegalArgumentException if an id is blank
         */
        public WithdrawOffer { if(id==null||id.isBlank()||offerId==null||offerId.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Resolves all open free-agent and renewal offers now, without moving the calendar.
     * @param id command identity
     * @param revision expected career revision
     */
    record ResolveOffers(String id,long revision) implements CareerCommand {
        /** Validates the identity.
         * @throws IllegalArgumentException if the id is blank
         */
        public ResolveOffers { if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** The selling club agrees to a club transfer; nothing else changes.
     * @param id command identity
     * @param revision expected career revision
     * @param offerId open club transfer
     */
    record AcceptSale(String id,long revision,String offerId) implements CareerCommand {
        /** Validates the identities.
         * @throws IllegalArgumentException if an id is blank
         */
        public AcceptSale { if(id==null||id.isBlank()||offerId==null||offerId.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** The player agrees to the contract terms of a club transfer; nothing else changes.
     * @param id command identity
     * @param revision expected career revision
     * @param offerId open club transfer
     */
    record AcceptPlayerTerms(String id,long revision,String offerId) implements CareerCommand {
        /** Validates the identities.
         * @throws IllegalArgumentException if an id is blank
         */
        public AcceptPlayerTerms { if(id==null||id.isBlank()||offerId==null||offerId.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Commits a fully agreed club transfer atomically: fee, ownership, registration and contracts.
     * @param id command identity
     * @param revision expected career revision
     * @param offerId club transfer with both consents
     */
    record CompleteTransfer(String id,long revision,String offerId) implements CareerCommand {
        /** Validates the identities.
         * @throws IllegalArgumentException if an id is blank
         */
        public CompleteTransfer { if(id==null||id.isBlank()||offerId==null||offerId.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Hires one of the catalog coaches; the wage is paid from signing on and only a paid contract has an effect on development.
     * @param id command identity
     * @param revision expected career revision
     * @param club hiring club
     * @param coachId catalog candidate
     * @param weeklyCents offered wage per week in cents
     * @param durationWeeks contract length in weeks
     */
    record SignCoach(String id,long revision,ClubId club,String coachId,long weeklyCents,int durationWeeks) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if the club is null
         * @throws IllegalArgumentException if an id is blank
         */
        public SignCoach { Objects.requireNonNull(club);if(id==null||id.isBlank()||coachId==null||coachId.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Releases a club's coach at a legal boundary; v1 has no severance and no refund.
     * @param id command identity
     * @param revision expected career revision
     * @param club releasing club
     */
    record ReleaseCoach(String id,long revision,ClubId club) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if the club is null
         * @throws IllegalArgumentException if the id is blank
         */
        public ReleaseCoach { Objects.requireNonNull(club);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Lets a registered player go: his contract ends after the paid week without refund or severance.
     * @param id command identity
     * @param revision expected career revision
     * @param club releasing club
     * @param player registered player
     */
    record ReleasePlayer(String id,long revision,ClubId club,CareerPlayerId player) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if a reference is null
         * @throws IllegalArgumentException if the id is blank
         */
        public ReleasePlayer { Objects.requireNonNull(club);Objects.requireNonNull(player);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Dissolves an insolvent AI club and starts a new team with a marked cash injection.
     * @param id command identity
     * @param revision expected career revision
     * @param club AI club, never the human club
     */
    record RebootClub(String id,long revision,ClubId club) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if the club is null
         * @throws IllegalArgumentException if the id is blank
         */
        public RebootClub { Objects.requireNonNull(club);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Builds the next level of the human club's scouting department.
     * @param id command identity
     * @param revision expected career revision
     */
    record UpgradeScouting(String id,long revision) implements CareerCommand {
        /** Validates the shape.
         * @throws IllegalArgumentException if the id is blank
         */
        public UpgradeScouting { if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Gives a scouting order for one player.
     * @param id command identity
     * @param revision expected career revision
     * @param player player to scout
     */
    record OrderScouting(String id,long revision,CareerPlayerId player) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if the player is null
         * @throws IllegalArgumentException if the id is blank
         */
        public OrderScouting { Objects.requireNonNull(player);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Stops a running scouting order.
     * @param id command identity
     * @param revision expected career revision
     * @param player scouted player
     */
    record CancelScouting(String id,long revision,CareerPlayerId player) implements CareerCommand {
        /** Validates the shape.
         * @throws NullPointerException if the player is null
         * @throws IllegalArgumentException if the id is blank
         */
        public CancelScouting { Objects.requireNonNull(player);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Builds the next level of the human club's headquarters training facility.
     * @param id command identity
     * @param revision expected career revision
     */
    record UpgradeHq(String id,long revision) implements CareerCommand {
        /** Validates the shape.
         * @throws IllegalArgumentException if the id is blank
         */
        public UpgradeHq { if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
    /** Sets how the human club's automatic map veto behaves.
     * @param id command identity
     * @param revision expected career revision
     * @param bans map ids to ban whenever possible, in priority order
     * @param picks map ids to pick whenever possible, in priority order
     */
    record SetVetoPreferences(String id,long revision,List<String> bans,List<String> picks) implements CareerCommand {
        /** Validates the shape and copies the lists.
         * @throws NullPointerException if a list is null
         * @throws IllegalArgumentException if the id is blank
         */
        public SetVetoPreferences { bans=List.copyOf(bans);picks=List.copyOf(picks);if(id==null||id.isBlank())throw new IllegalArgumentException("Invalid command identity"); }
    }
}
