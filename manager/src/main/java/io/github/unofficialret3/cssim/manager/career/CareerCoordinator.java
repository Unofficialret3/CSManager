package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.season.*;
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
                var season=SeasonCoordinator.apply(state.season(),apply.command());
                yield season==state.season()?state:state.withSeason(season);
            }
            case CareerCommand.SetActiveRoster set -> {
                if(set.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                var season=state.season();
                if(season.phase()!=SeasonPhase.MATCH_PENDING&&season.phase()!=SeasonPhase.TOURNAMENT_REPORT&&season.phase()!=SeasonPhase.SEASON_FINISHED)throw new IllegalArgumentException("Roster cannot be changed now");
                var world=RosterService.setActive(season.world(),set.club(),set.order(),set.igl());
                var journal=new ArrayList<>(state.commands());journal.add(set);
                yield new CareerState(season.withMarket(world,season.contracts(),season.finance()),state.archive(),journal);
            }
            case CareerCommand.StartNextSeason start -> {
                if(start.revision()!=state.revision())throw new IllegalArgumentException("Stale career revision");
                if(state.phase()!=CareerPhase.TRANSFER_WINDOW)throw new IllegalArgumentException("Next season can only start from the transfer window");
                var archive=new ArrayList<>(state.archive());archive.add(new SeasonReport(state.season()));
                var journal=new ArrayList<>(state.commands());journal.add(start);
                yield new CareerState(SeasonCoordinator.startNextSeason(state.season()),archive,journal);
            }
        };
    }
}
