package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.season.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.RosterService;
import java.util.*;
/** Single authoritative transition boundary of the multi-season career. */
public final class CareerCoordinator {
    /** Stateless command boundary. */
    private CareerCoordinator() { }
    /** Applies one career input atomically; an identical repeated command is a no-op.
     * @param state current career
     * @param command explicit input
     * @return new career, or the same instance for an already accepted command
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the command is stale, conflicting or illegal in this phase
     * @throws IllegalStateException if an AI club cannot be financed when the next season opens
     */
    public static CareerState apply(CareerState state,CareerCommand command) {
        Objects.requireNonNull(state);Objects.requireNonNull(command);
        for(var previous:state.commands())if(previous.id().equals(command.id())) { if(previous.equals(command))return state;throw new IllegalArgumentException("Conflicting command identity"); }
        return switch(command) {
            case CareerCommand.ApplySeason apply -> {
                if(apply.command() instanceof SeasonCommand.BeginMatch&&state.phase()==CareerPhase.ROSTER_DECISION)throw new IllegalArgumentException("Matches are locked until the roster is valid");
                // Open offers are decided before the next week opens, in the same revision as the week change.
                var base=apply.command() instanceof SeasonCommand.NextWeek&&state.season().phase()==SeasonPhase.TOURNAMENT_REPORT&&apply.command().revision()==state.revision()&&!state.transfers().open().isEmpty()?OfferService.resolve(state,state.season().absoluteWeek()):state;
                var season=SeasonCoordinator.apply(base.season(),apply.command());
                var next=base.withSeason(season);
                // A title is entered the moment the final is decided, so wages and fees see it at once.
                if(season.rules().largeWorld()&&apply.command() instanceof SeasonCommand.FinishMatch finish) {
                    var id=finish.result().fixtureId();var was=base.season().tournamentOf(id);var now=season.tournamentOf(id);
                    if(was.isPresent()&&now.isPresent()&&!was.get().isFinished()&&now.get().isFinished()) { var all=new ArrayList<>(next.trophies());all.addAll(season.trophiesOf(now.get()));next=next.withTrophies(all); }
                }
                // The headquarters add their training bonus the moment the week's training is frozen.
                if(!state.season().trainingFrozen()&&season.trainingFrozen())next=io.github.unofficialret3.cssim.manager.management.ManagementService.applyHqToFrozenTraining(next);
                // Running scouting orders work for the week that has just opened.
                if(apply.command() instanceof SeasonCommand.NextWeek&&season!=state.season())next=io.github.unofficialret3.cssim.manager.management.ManagementService.advance(next);
                // Reaching the end of the season opens the window in the same revision.
                yield season==state.season()?state:state.season().phase()!=SeasonPhase.SEASON_FINISHED&&season.phase()==SeasonPhase.SEASON_FINISHED?WindowService.openWindow(io.github.unofficialret3.cssim.manager.management.ManagementService.awardBoardBonuses(next),season.absoluteWeek()):next;
            }
            case CareerCommand.SubmitOffer submit -> {
                requireMarket(state,submit.revision());var offer=submit.offer();int now=state.season().absoluteWeek();
                if(offer.submittedWeek()!=now||offer.expiresWeek()!=now+state.transfers().rules().offerValidityWeeks()||offer.revision()!=submit.revision())throw new IllegalArgumentException("Offer calendar or provenance does not match the career");
                if(state.transfers().knows(offer.id()))throw new IllegalArgumentException("Offer identity already used");
                var verdict=OfferService.preview(state,offer);if(!verdict.accepted())throw new IllegalArgumentException("Offer rejected: "+verdict.reason());
                var open=new ArrayList<>(state.transfers().open());open.add(offer);
                yield publish(state,submit,state.transfers().withOpen(open,List.of()));
            }
            case CareerCommand.WithdrawOffer withdraw -> {
                requireMarket(state,withdraw.revision());
                if(state.transfers().find(withdraw.offerId()).isEmpty())throw new IllegalArgumentException("No such open offer");
                var open=new ArrayList<>(state.transfers().open());open.removeIf(o->o.id().equals(withdraw.offerId()));
                yield publish(state,withdraw,state.transfers().withOpen(open,List.of()));
            }
            case CareerCommand.ResolveOffers resolve -> {
                requireMarket(state,resolve.revision());
                var resolved=OfferService.resolve(state,state.season().absoluteWeek());
                yield publish(resolved,resolve,resolved.transfers());
            }
            case CareerCommand.AcceptSale accept -> {
                requireMarket(state,accept.revision());
                var next=TransferService.accept(state,accept.offerId(),true);yield publish(next,accept,next.transfers());
            }
            case CareerCommand.AcceptPlayerTerms accept -> {
                requireMarket(state,accept.revision());
                var next=TransferService.accept(state,accept.offerId(),false);yield publish(next,accept,next.transfers());
            }
            case CareerCommand.CompleteTransfer complete -> {
                requireMarket(state,complete.revision());
                var next=TransferService.commit(state,complete.offerId());
                yield next==state?state:publish(next,complete,next.transfers());
            }
            case CareerCommand.SignCoach sign -> {
                requireMarket(state,sign.revision());
                var next=StaffMarket.hire(state,sign.club(),sign.coachId(),sign.weeklyCents(),sign.durationWeeks());yield publish(next,sign,next.transfers());
            }
            case CareerCommand.ReleaseCoach release -> {
                requireMarket(state,release.revision());
                var next=StaffMarket.release(state,release.club());yield publish(next,release,next.transfers());
            }
            case CareerCommand.ReleasePlayer release -> {
                requireMarket(state,release.revision());
                var next=ClubLifecycle.release(state,release.club(),release.player());yield publish(next,release,next.transfers());
            }
            case CareerCommand.RebootClub reboot -> {
                requireMarket(state,reboot.revision());
                var next=ClubLifecycle.reboot(state,reboot.club());yield publish(next,reboot,next.transfers());
            }
            case CareerCommand.SetActiveRoster set -> {
                if(set.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                var season=state.season();
                if(season.phase()!=SeasonPhase.MATCH_PENDING&&season.phase()!=SeasonPhase.TOURNAMENT_REPORT&&season.phase()!=SeasonPhase.SEASON_FINISHED)throw new IllegalArgumentException("Roster cannot be changed now");
                var world=RosterService.setActive(season.world(),set.club(),set.order(),set.igl());
                var journal=new ArrayList<>(state.commands());journal.add(set);
                yield new CareerState(season.withMarket(world,season.contracts(),season.finance()),state.archive(),journal,state.transfers(),state.trophies(),state.management());
            }
            case CareerCommand.SetVetoPreferences veto -> {
                if(veto.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                yield publishManagement(io.github.unofficialret3.cssim.manager.management.ManagementService.setVetoPreferences(state,veto.bans(),veto.picks()),veto,state);
            }
            case CareerCommand.UpgradeHq hq -> {
                if(hq.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                yield publishManagement(io.github.unofficialret3.cssim.manager.management.ManagementService.upgradeHq(state),hq,state);
            }
            case CareerCommand.UpgradeScouting up -> {
                if(up.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                yield publishManagement(io.github.unofficialret3.cssim.manager.management.ManagementService.upgrade(state),up,state);
            }
            case CareerCommand.OrderScouting order -> {
                if(order.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                yield publishManagement(io.github.unofficialret3.cssim.manager.management.ManagementService.order(state,order.player()),order,state);
            }
            case CareerCommand.CancelScouting cancel -> {
                if(cancel.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                yield publishManagement(io.github.unofficialret3.cssim.manager.management.ManagementService.cancel(state,cancel.player()),cancel,state);
            }
            case CareerCommand.StartNextSeason start -> {
                if(start.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                if(state.phase()!=CareerPhase.TRANSFER_WINDOW)throw new IllegalArgumentException("Next season can only start from the transfer window");
                var decided=TransferService.closeWindow(OfferService.resolve(state,state.season().absoluteWeek()),state.season().absoluteWeek());
                var archive=new ArrayList<>(state.archive());archive.add(new SeasonReport(decided.season()));
                var journal=new ArrayList<>(state.commands());journal.add(start);
                yield new CareerState(SeasonCoordinator.startNextSeason(decided.season()),archive,journal,decided.transfers(),state.trophies(),state.management());
            }
        };
    }
    /** Publishes a scouting change as exactly one new revision and journals the command. */
    private static CareerState publishManagement(CareerState changed,CareerCommand command,CareerState before) {
        var s=changed.season();var season=s.withMarket(s.world(),s.contracts(),s.finance());
        var journal=new ArrayList<>(before.commands());journal.add(command);
        return new CareerState(season,before.archive(),journal,before.transfers(),before.trophies(),changed.management());
    }
    /** Common guard of market commands: current revision and a boundary without a running series, debt decision or game over. */
    private static void requireMarket(CareerState state,long revision) {
        if(revision!=state.revision())throw new IllegalArgumentException("Stale career revision");
        var phase=state.season().phase();
        if(phase!=SeasonPhase.MATCH_PENDING&&phase!=SeasonPhase.TOURNAMENT_REPORT&&phase!=SeasonPhase.SEASON_FINISHED)throw new IllegalArgumentException("The market is closed now");
    }
    /** Publishes market changes as exactly one new revision and journals the command. */
    private static CareerState publish(CareerState state,CareerCommand command,TransferState transfers) {
        var season=state.season().withMarket(state.season().world(),state.season().contracts(),state.season().finance());
        var journal=new ArrayList<>(state.commands());journal.add(command);
        return new CareerState(season,state.archive(),journal,transfers,state.trophies(),state.management());
    }
}
