package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.*;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.view.PlayerEstimate;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;
/** Deterministic roster upkeep of AI clubs under exactly the market, budget and contract rules of the human club.
 * Priorities: renew expiring starters, fill holes from free agents, then at most one upgrade per window.
 * Own players are judged on exact values; everyone else only through {@link PlayerEstimate}. Nothing is predicted about match results.
 * Own role, caller and map needs are not modelled beyond the caller's leadership; strangers' map knowledge is never read. */
public final class AiRosterPlanner {
    /** Margin by which an outsider's estimated lower bound must beat the weakest own starter for an upgrade. */
    static final double UPGRADE_MARGIN=5;
    /** Stateless planner. */
    private AiRosterPlanner() { }
    /** Week from which a signing must be entitled: next week in the window, otherwise the current one. */
    private static int entitledWeek(CareerState career) { return career.season().phase()==SeasonPhase.SEASON_FINISHED?career.season().absoluteWeek()+1:career.season().absoluteWeek(); }
    /** Plans the commands that keep one club playable, in application order.
     * Each command carries the revision it will have when applied after its predecessors, so the list is applied unchanged.
     * Commands are offers (renewals, then hole fillers, then at most one upgrade) followed, if a legal lineup change exists now, by one lineup command.
     * @param career current career
     * @param club AI club to plan for
     * @return commands, empty if nothing is needed or the market is closed
     * @throws NullPointerException if an argument is null
     * @throws IllegalStateException if a starter or caller cannot be replaced within the budget; the message names club, week and the shortfall
     */
    public static List<CareerCommand> plan(CareerState career,ClubId club) {
        var season=career.season();var phase=season.phase();
        if(phase!=SeasonPhase.MATCH_PENDING&&phase!=SeasonPhase.TOURNAMENT_REPORT&&phase!=SeasonPhase.SEASON_FINISHED)return List.of();
        int now=season.absoluteWeek(),entitled=entitledWeek(career);var world=season.world();var c=world.club(club);var rules=career.transfers().rules();
        var out=new ArrayList<CareerCommand>();var targeted=new LinkedHashSet<CareerPlayerId>();long base=career.revision();
        // 1. Renewals of starters whose last contract ends within the warning horizon.
        var covered=new LinkedHashSet<CareerPlayerId>();
        for(var player:c.activeRoster()) {
            if(!c.registeredRoster().contains(player))continue;
            int lastEnd=season.contracts().active().stream().filter(x->x.player().equals(player)&&x.club().equals(club)).mapToInt(PlayerContract::endWeek).max().orElse(0);
            if(lastEnd-now>ContractService.WARNING_WEEKS)continue;
            if(season.contracts().active().stream().anyMatch(x->x.player().equals(player)&&x.club().equals(club)&&x.startWeek()>=lastEnd&&x.endWeek()>lastEnd))continue;
            String id="ai-renew-"+club.value()+"-w"+now+"-"+player.value();
            if(career.transfers().knows(id)||career.transfers().open().stream().anyMatch(o->o.player().equals(player)))continue;
            var offer=new ContractOffer(id,club,player,OfferService.minimumWeeklyCents(world.player(player),rules),rules.defaultDurationWeeks(),Optional.empty(),0,now,now+rules.offerValidityWeeks(),base+out.size());
            if(OfferService.preview(career,offer).accepted()) { out.add(new CareerCommand.SubmitOffer("ai-submit-"+id,base+out.size(),offer));covered.add(player); }
        }
        // 2. Holes: starters without entitlement at the relevant week who were not just renewed.
        var holes=new ArrayList<CareerPlayerId>();
        for(var player:c.activeRoster())if(!covered.contains(player)&&!ContractService.eligible(season.contracts(),club,player,entitled))holes.add(player);
        boolean anyEntitled=c.registeredRoster().stream().anyMatch(p->ContractService.eligible(season.contracts(),club,p,entitled));
        boolean needCaller=holes.contains(c.designatedIgl())&&!anyEntitled;
        int index=0;
        for(var hole:holes) {
            var pick=bestCandidate(career,club,targeted,needCaller&&index==0);
            if(pick.isEmpty())throw new IllegalStateException("AI club "+club.value()+" cannot replace "+hole.value()+" in week "+now+": no affordable free agent (cash "+season.finance().ledger(club).cash()+", reserve "+OfferService.reserve(career,club,now+rules.reserveHorizonWeeks())+")");
            var offer=pick.get();targeted.add(offer.player());
            out.add(new CareerCommand.SubmitOffer("ai-submit-"+offer.id(),base+out.size(),withRevision(offer,base+out.size())));index++;
        }
        // 3. At most one upgrade per club and window, only when nothing else is pending.
        if(phase==SeasonPhase.SEASON_FINISHED&&holes.isEmpty()&&out.isEmpty()&&c.registeredRoster().size()<rules.maxRegistered()) {
            String id="ai-upgrade-"+club.value()+"-w"+now;
            if(!career.transfers().knows(id)) {
                double weakest=c.activeRoster().stream().mapToDouble(p->mean(world.player(p))).min().orElse(0);
                bestCandidate(career,club,targeted,false).filter(o->PlayerEstimate.of(world.player(o.player())).lowerBoundMean()>weakest+UPGRADE_MARGIN)
                    .ifPresent(o->out.add(new CareerCommand.SubmitOffer("ai-submit-"+id,base+out.size(),new ContractOffer(id,club,o.player(),o.weeklyCents(),o.durationWeeks(),Optional.empty(),0,now,o.expiresWeek(),base+out.size()))));
            }
        }
        lineup(career,club,base+out.size()).ifPresent(out::add);
        return List.copyOf(out);
    }
    /** Rebuilds an offer with the revision it will carry when applied. */
    private static ContractOffer withRevision(ContractOffer o,long revision) { return new ContractOffer(o.id(),o.buyer(),o.player(),o.weeklyCents(),o.durationWeeks(),o.seller(),o.feeCents(),o.submittedWeek(),o.expiresWeek(),revision); }
    /** Mean of the ten exact attributes of an own player. */
    private static double mean(CareerPlayer p) { var a=p.attributes();return (a.aim()+a.rifling()+a.awping()+a.reaction()+a.gameSense()+a.consistency()+a.communication()+a.discipline()+a.leadership()+a.composure())/10.0; }
    /** Chooses the best affordable free agent for the club by estimates only.
     * Order: leadership lower bound when a caller is needed, mean lower bound, then price, then career ID. */
    private static Optional<ContractOffer> bestCandidate(CareerState career,ClubId club,Set<CareerPlayerId> taken,boolean leadershipFirst) {
        var season=career.season();int now=season.absoluteWeek();var rules=career.transfers().rules();
        record Candidate(ContractOffer offer,PlayerEstimate estimate) { }
        var list=new ArrayList<Candidate>();
        for(var player:season.world().players().stream().sorted(Comparator.comparing(CareerPlayer::id)).toList()) {
            if(season.world().ownerOf(player.id()).isPresent()||taken.contains(player.id())||career.archivedPlayer(player.id()).isPresent())continue;
            if(career.transfers().open().stream().anyMatch(o->o.player().equals(player.id())&&o.buyer().equals(club)))continue;
            var offer=new ContractOffer("ai-fa-"+club.value()+"-w"+now+"-"+player.id().value(),club,player.id(),OfferService.minimumWeeklyCents(player,rules),rules.defaultDurationWeeks(),Optional.empty(),0,now,now+rules.offerValidityWeeks(),career.revision());
            if(OfferService.preview(career,offer).accepted())list.add(new Candidate(offer,PlayerEstimate.of(player)));
        }
        Comparator<Candidate> order=Comparator.comparingDouble((Candidate x)->-(leadershipFirst?x.estimate().attribute("leadership").low():0))
            .thenComparingDouble(x->-x.estimate().lowerBoundMean()).thenComparingLong(x->x.offer().weeklyCents()).thenComparing(x->x.offer().player());
        return list.stream().min(order).map(Candidate::offer);
    }
    /** Proposes one lineup change if registered, entitled players can replace unentitled starters or clearly outperform the weakest starter.
     * Own players are compared on exact skills; the caller is the entitled starter with the highest leadership. */
    private static Optional<CareerCommand> lineup(CareerState career,ClubId club,long revision) {
        var season=career.season();int week=entitledWeek(career);var world=season.world();var c=world.club(club);
        var entitled=new ArrayList<CareerPlayerId>();
        for(var p:c.registeredRoster())if(ContractService.eligible(season.contracts(),club,p,week))entitled.add(p);
        var order=new ArrayList<>(c.activeRoster());var bench=new ArrayList<>(entitled);bench.removeAll(order);
        bench.sort(Comparator.comparingDouble((CareerPlayerId p)->-mean(world.player(p))).thenComparing(Comparator.naturalOrder()));
        boolean changed=false;
        for(int slot=0;slot<5&&!bench.isEmpty();slot++)if(!entitled.contains(order.get(slot))) { order.set(slot,bench.removeFirst());changed=true; }
        if(!changed&&!bench.isEmpty()) {
            int weakest=0;for(int slot=1;slot<5;slot++)if(mean(world.player(order.get(slot)))<mean(world.player(order.get(weakest))))weakest=slot;
            if(mean(world.player(bench.getFirst()))>mean(world.player(order.get(weakest)))) { order.set(weakest,bench.removeFirst());changed=true; }
        }
        if(!changed)return Optional.empty();
        if(!entitled.containsAll(order))return Optional.empty();
        var igl=order.stream().max(Comparator.comparingDouble((CareerPlayerId p)->world.player(p).attributes().leadership()).thenComparing(Comparator.<CareerPlayerId>naturalOrder().reversed())).orElseThrow();
        var caller=order.contains(c.designatedIgl())&&entitled.contains(c.designatedIgl())?c.designatedIgl():igl;
        return Optional.of(new CareerCommand.SetActiveRoster("ai-lineup-"+club.value()+"-r"+revision,revision,club,order,caller));
    }
    /** Weekly wages an AI club asks per weekly wage of the player it sells: a placeholder asking price, a review proposal only. */
    static final int ASKING_WEEKS=4;
    /** Lets AI selling clubs answer open club transfers: the sale is accepted if the fee reaches {@value #ASKING_WEEKS} weekly wages of the player
     * and the club can field a valid lineup without them, replacing them in the lineup first if needed. The player accepts the terms that already passed the minimum-wage rule.
     * The human club is never answered for.
     * @param career current career in the transfer window
     * @return career with the consents and lineup changes of the AI clubs
     * @throws NullPointerException if career is null
     */
    public static CareerState answerTransfers(CareerState career) {
        var human=career.season().controlledClub();var state=career;
        for(var agreement:career.transfers().agreements()) {
            var offer=agreement.offer();var seller=offer.seller().orElseThrow();
            if(human.filter(seller::equals).isPresent()||state.transfers().agreement(offer.id()).isEmpty())continue;
            var season=state.season();var c=season.world().club(seller);final int entitled=entitledWeek(state);
            long wage=season.contracts().active().stream().filter(x->x.player().equals(offer.player())&&x.club().equals(seller)).mapToLong(PlayerContract::weeklyCents).max().orElse(Long.MAX_VALUE/ASKING_WEEKS);
            if(offer.feeCents()<Math.multiplyExact(wage,(long)ASKING_WEEKS))continue;
            if(c.activeRoster().contains(offer.player())) {
                var spare=c.registeredRoster().stream().filter(p->!c.activeRoster().contains(p)&&!p.equals(offer.player())&&ContractService.eligible(season.contracts(),seller,p,entitled)).sorted().findFirst();
                if(spare.isEmpty())continue;
                var order=new ArrayList<>(c.activeRoster());order.set(order.indexOf(offer.player()),spare.get());
                var igl=order.contains(c.designatedIgl())?c.designatedIgl():order.getFirst();
                state=CareerCoordinator.apply(state,new CareerCommand.SetActiveRoster("ai-cover-"+offer.id(),state.revision(),seller,order,igl));
            }
            if(!state.transfers().agreement(offer.id()).orElseThrow().sellerAccepted())state=CareerCoordinator.apply(state,new CareerCommand.AcceptSale("ai-sale-"+offer.id(),state.revision(),offer.id()));
            if(!state.transfers().agreement(offer.id()).orElseThrow().playerAccepted())state=CareerCoordinator.apply(state,new CareerCommand.AcceptPlayerTerms("ai-terms-"+offer.id(),state.revision(),offer.id()));
        }
        return state;
    }
    /** Runs one AI round: all AI clubs submit in club-ID order, all offers are resolved together, then lineups are checked.
     * The human club is skipped. A club that lost a contest keeps its hole and is handled by the next round.
     * @param career current career
     * @return career after the round
     * @throws NullPointerException if career is null
     * @throws IllegalStateException if a club cannot finance its roster; nothing is invented
     */
    public static CareerState round(CareerState career) {
        var human=career.season().controlledClub();var clubs=career.season().world().clubs().stream().map(Club::id).sorted().filter(x->human.filter(x::equals).isEmpty()).toList();
        var state=career;boolean offered=false;
        for(var club:clubs)
            for(var cmd:plan(state,club)) {
                if(cmd instanceof CareerCommand.SetActiveRoster)continue;
                state=CareerCoordinator.apply(state,cmd);offered=true;
            }
        if(offered)state=CareerCoordinator.apply(state,new CareerCommand.ResolveOffers("ai-resolve-w"+state.season().absoluteWeek()+"-r"+state.revision(),state.revision()));
        for(var club:clubs) {
            var cmd=lineup(state,club,state.revision());
            if(cmd.isPresent())state=CareerCoordinator.apply(state,cmd.get());
        }
        return state;
    }
}
