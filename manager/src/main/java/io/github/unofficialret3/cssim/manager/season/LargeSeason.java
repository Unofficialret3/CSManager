package io.github.unofficialret3.cssim.manager.season;
import io.github.unofficialret3.cssim.manager.calendar.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.*;
import io.github.unofficialret3.cssim.manager.ranking.*;
import io.github.unofficialret3.cssim.manager.tournament.*;
import io.github.unofficialret3.cssim.manager.transfer.*;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Large-world specifics of the season lifecycle that the legacy four-week month does not have: the starting contracts, the invitations a week ahead and the week's due series. */
final class LargeSeason {
    /** Statics only. */
    private LargeSeason() { }
    /** Starting contracts: every starter earns the minimum wage of his skill and the contracts end between 8 and 39 weeks, spread so that not every roster renews at once.
     * @param world generated world
     * @param seed career seed
     * @param transfers market rules providing the minimum wage
     * @param ranking starting ranking, which decides how much the signing club's rank changes the wage
     * @return contracts starting in week one
     */
    static ContractState startingContracts(WorldState world,long seed,TransferRules transfers,RankingTable ranking) {
        var list=new ArrayList<PlayerContract>();
        for(var club:world.clubs())for(var id:club.registeredRoster()) {
            long wage=OfferService.minimumWeeklyCents(world.player(id),transfers,0,ranking.position(club.id()),world.clubs().size());
            int end=8+(int)Math.floorMod(SeedDerivation.derive(seed,"starting-contract-v1",id.value()),32L);
            list.add(new PlayerContract("start-"+id.value(),id,club.id(),1,end,wage));
        }
        return new ContractState(list,List.of());
    }
    /** Invites the fields of the tournaments that start in a week, in calendar order, so that a club is never booked into two events of the same block.
     * @param rules card with world rules
     * @param seed career seed
     * @param ranking ranking at the draw
     * @param existing tournaments that already exist; events with a known identity are not invited again
     * @param seasonIndex season whose calendar is used
     * @param startWeek week in which the tournaments start
     * @return opened tournaments, empty if none starts then
     */
    static List<TournamentState> invitations(io.github.unofficialret3.cssim.manager.data.PrototypeRules rules,long seed,RankingTable ranking,List<TournamentState> existing,int seasonIndex,int startWeek) {
        var w=rules.world().orElseThrow();var out=new ArrayList<TournamentState>();
        var busy=new LinkedHashMap<Integer,Set<ClubId>>();
        long planning=TournamentPlanner.planningSeed(seasonIndex,seed);
        for(var scheduled:CalendarPlanner.startingIn(CalendarPlanner.plan(w,seasonIndex),startWeek)) {
            var id=scheduled.id(seasonIndex);
            if(existing.stream().anyMatch(t->t.id().equals(id)))continue;
            var unavailable=busy.computeIfAbsent(scheduled.block(),b->new LinkedHashSet<>());
            var t=InvitationService.invite(scheduled,seasonIndex,ranking,w,unavailable,planning);
            unavailable.addAll(t.seeding());out.add(t);
        }
        return out;
    }
    /** Clubs booked in the other tournaments that start in the same week and block as the given one.
     * @param state season
     * @param tournament tournament whose rivals for the same block are wanted
     * @return their field members
     */
    static Set<ClubId> bookedElsewhere(SeasonState state,TournamentState tournament) {
        var out=new LinkedHashSet<ClubId>();
        for(var t:state.tournaments())if(!t.id().equals(tournament.id())&&t.week()==tournament.week()&&t.block()==tournament.block())out.addAll(t.seeding());
        return out;
    }
}
