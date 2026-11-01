package io.github.unofficialret3.cssim.manager.career;
import io.github.unofficialret3.cssim.manager.contracts.ContractService;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Opens a transfer window: introduces prospects and retires careers that reach the age limit or stay without a contract for too long.
 * Everything is derived from the state, so repeating the same window changes nothing. */
public final class WindowService {
    /** Age at which a career ends. */
    public static final int RETIREMENT_AGE=40;
    /** Contractless weeks after which a free agent leaves the market. */
    public static final int MARKET_EXIT_WEEKS=52;
    /** Stateless service. */
    private WindowService() { }
    /** Applies the window rules at a completed week without changing the revision.
     * New prospects start developing from the next week; retirees lose registration and contracts but keep their identity and history;
     * an active slot of a retiree stays as a visible repair place.
     * @param career current career
     * @param absoluteWeek completed career week at which the window opens
     * @return career with prospects, retirements and their consequences, or the same state for a repeated window
     * @throws NullPointerException if career is null
     */
    public static CareerState openWindow(CareerState career,int absoluteWeek) {
        var season=career.season();var rules=career.transfers().rules();var world=season.world();var contracts=season.contracts();var development=season.development();
        var retirements=new ArrayList<>(season.retirements());
        var added=new ArrayList<CareerPlayer>();
        var taken=new LinkedHashSet<String>();for(var x:world.players())taken.add(x.name().toLowerCase(Locale.ROOT));
        for(var p:ProspectGenerator.generate(season.seed(),season.seasonIndex(),rules.prospectsPerWindow(),taken))
            if(world.players().stream().noneMatch(x->x.id().equals(p.id())))added.add(p);
        if(!added.isEmpty()) { world=world.withAdditionalPlayers(added);development=development.withProspects(added,absoluteWeek+1,season.developmentRules(),PotentialModel.of(season.rules(),season.seed())); }
        for(var player:world.players().stream().sorted(Comparator.comparing(CareerPlayer::id)).toList()) {
            if(retirements.stream().anyMatch(r->r.player().equals(player.id())))continue;
            var owner=world.ownerOf(player.id());String reason=null;
            if(player.age()>=RETIREMENT_AGE)reason="Retired at age "+RETIREMENT_AGE;
            else if(owner.isEmpty()&&contracts.active().stream().noneMatch(c->c.player().equals(player.id()))&&absoluteWeek-freeSince(contracts,development,player.id())+1>=MARKET_EXIT_WEEKS)reason="Left the market after "+MARKET_EXIT_WEEKS+" weeks without a contract";
            if(reason==null)continue;
            if(owner.isPresent()) { world=RosterService.unregisterForRepair(world,owner.get(),player.id());contracts=ContractService.terminate(contracts,player.id(),owner.get(),absoluteWeek+1); }
            retirements.add(new Retirement(player.id(),absoluteWeek,reason));
        }
        // Keep a surplus on the market after the retirements: free agents cost no transfer fee, so insolvent or short-handed clubs can always refill from it.
        final var settled=world;final var gone=retirements;
        long freeNow=settled.players().stream().filter(x->settled.ownerOf(x.id()).isEmpty()&&gone.stream().noneMatch(r->r.player().equals(x.id()))).count();
        int target=season.rules().world().map(w->w.freeAgentExtras()).orElse(rules.freeAgentPool());
        var extras=new ArrayList<CareerPlayer>();
        if(freeNow<target) {
            var topUp=season.rules().world().map(w->ProspectGenerator.topUpLarge(season.seed(),season.seasonIndex(),(int)(target-freeNow),w.freeAgentMinAge(),w.freeAgentMaxAge(),taken)).orElseGet(()->ProspectGenerator.topUp(season.seed(),season.seasonIndex(),(int)(target-freeNow),taken));
            for(var p:topUp)if(settled.players().stream().noneMatch(x->x.id().equals(p.id())))extras.add(p);
        }
        if(!extras.isEmpty()) { world=world.withAdditionalPlayers(extras);development=development.withProspects(extras,absoluteWeek+1,season.developmentRules(),PotentialModel.of(season.rules(),season.seed())); }
        if(added.isEmpty()&&extras.isEmpty()&&retirements.size()==season.retirements().size())return career;
        return career.withSeasonInPlace(season.withWindow(world,contracts,development,retirements));
    }
    /** First week of the current contractless stretch: the end of the latest contract, or the week the career first existed. */
    static int freeSince(io.github.unofficialret3.cssim.manager.contracts.ContractState contracts,io.github.unofficialret3.cssim.manager.development.DevelopmentState development,CareerPlayerId player) {
        return contracts.ended().stream().filter(c->c.player().equals(player)).mapToInt(c->c.endWeek()).max().orElse(development.player(player).startWeek());
    }
}
