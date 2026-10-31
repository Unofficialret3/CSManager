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
    /** Most remedies tried for one club in one round before the round gives up on it. */
    static final int MAX_REMEDIES=9;
    /** An AI club cannot pay for the players it needs; the round answers with remedies instead of ending the world. */
    public static final class Distress extends IllegalStateException {
        private final ClubId club;
        /** Creates the signal.
         * @param club distressed club
         * @param message club, week and the shortfall
         */
        Distress(ClubId club,String message) { super(message);this.club=club; }
        /** Names the club.
         * @return distressed club
         */
        public ClubId club() { return club; }
    }
    /** Stateless planner. */
    private AiRosterPlanner() { }
    /** Week from which a signing must be entitled: next week in the window and, in the large world, between weeks (the round runs before the next week opens); otherwise the current one. */
    private static int entitledWeek(CareerState career) {
        var season=career.season();
        boolean next=season.phase()==SeasonPhase.SEASON_FINISHED||season.rules().largeWorld()&&season.phase()==SeasonPhase.TOURNAMENT_REPORT;
        return next?season.absoluteWeek()+1:season.absoluteWeek();
    }
    /** Plans the commands that keep one club playable, in application order.
     * Each command carries the revision it will have when applied after its predecessors, so the list is applied unchanged.
     * Commands are offers (renewals, then hole fillers, then at most one upgrade) followed, if a legal lineup change exists now, by one lineup command.
     * @param career current career
     * @param club AI club to plan for
     * @return commands, empty if nothing is needed or the market is closed
     * @throws NullPointerException if an argument is null
     * @throws Distress if a starter or caller cannot be replaced within the budget; the message names club, week and the shortfall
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
            var offer=new ContractOffer(id,club,player,OfferService.minimumWeeklyCents(career,world.player(player),club),Math.min(rules.maxDurationWeeks(),rules.defaultDurationWeeks()+STAGGER_WEEKS*(c.activeRoster().indexOf(player)%3)),Optional.empty(),0,now,now+rules.offerValidityWeeks(),base+out.size());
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
            if(pick.isEmpty())throw new Distress(club,"AI club "+club.value()+" cannot replace "+hole.value()+" in week "+now+": no affordable free agent (cash "+season.finance().ledger(club).cash()+", reserve "+OfferService.reserve(career,club,now+rules.reserveHorizonWeeks())+")");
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
        record Candidate(ContractOffer offer,PlayerEstimate estimate,boolean justReleased) { }
        var list=new ArrayList<Candidate>();
        for(var player:season.world().players().stream().sorted(Comparator.comparing(CareerPlayer::id)).toList()) {
            if(season.world().ownerOf(player.id()).isPresent()||taken.contains(player.id())||career.archivedPlayer(player.id()).isPresent())continue;
            if(career.transfers().open().stream().anyMatch(o->o.player().equals(player.id())&&o.buyer().equals(club)))continue;
            var offer=new ContractOffer("ai-fa-"+club.value()+"-w"+now+"-r"+career.revision()+"-"+player.id().value(),club,player.id(),OfferService.minimumWeeklyCents(career,player,club),rules.defaultDurationWeeks(),Optional.empty(),0,now,now+rules.offerValidityWeeks(),career.revision());
            if(OfferService.preview(career,offer).accepted())list.add(new Candidate(offer,PlayerEstimate.of(player),season.contracts().ended().stream().anyMatch(x->x.player().equals(player.id())&&x.club().equals(club)&&x.endWeek()>now)));
        }
        // A player this club just let go (contract ended early, i.e. after this week) is taken back only if nobody else is affordable: otherwise the remedy would be undone.
        Comparator<Candidate> order=Comparator.comparing(Candidate::justReleased).thenComparingDouble((Candidate x)->-(leadershipFirst?x.estimate().attribute("leadership").low():0))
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
    /** Says why an AI club would not answer an offer for one of its players; mirrors the checks of {@link #answerTransfers}.
     * @param career current career
     * @param seller selling AI club
     * @param player its registered player
     * @param feeCents offered fee
     * @return the reason, empty if the club would agree
     */
    public static Optional<String> refusalReason(CareerState career,ClubId seller,CareerPlayerId player,long feeCents) {
        var season=career.season();var c=season.world().club(seller);final int entitled=entitledWeek(career);
        if(season.contracts().active().stream().noneMatch(x->x.player().equals(player)&&x.club().equals(seller)))return Optional.of("he has no running contract with the club");
        long ask=askingFee(career,seller,player);if(feeCents<ask)return Optional.of("the fee is below the club's asking fee");
        if(c.activeRoster().contains(player)&&c.registeredRoster().size()<5&&c.registeredRoster().stream().noneMatch(p->!c.activeRoster().contains(p)&&!p.equals(player)&&ContractService.eligible(season.contracts(),seller,p,entitled)))
            return Optional.of("the club has too few players to sell one from its lineup");
        if(!canAffordReplacement(career,seller,player,feeCents))return Optional.of("the club could not afford a replacement for him");
        return Optional.empty();
    }
    /** Whether a club that sold a player for the fee could still pay the cheapest free agent for the whole reserve horizon, so a sale never pushes it into the distress ladder. */
    private static boolean canAffordReplacement(CareerState career,ClubId seller,CareerPlayerId player,long feeCents) {
        try {
            var season=career.season();int now=season.absoluteWeek();var rules=career.transfers().rules();int through=now+rules.reserveHorizonWeeks();int weeks=through-now;
            var contract=season.contracts().active().stream().filter(x->x.player().equals(player)&&x.club().equals(seller)).findFirst();
            if(contract.isEmpty())return false;
            long soldWage=contract.get().weeklyCents();int soldWeeks=Math.max(0,Math.min(weeks,contract.get().endWeek()-now-1));
            long cheapest=Long.MAX_VALUE;
            for(var p:season.world().players())
                if(season.world().ownerOf(p.id()).isEmpty()&&career.archivedPlayer(p.id()).isEmpty())cheapest=Math.min(cheapest,OfferService.minimumWeeklyCents(career,p,seller));
            if(cheapest==Long.MAX_VALUE)return false;
            long headroom=Math.subtractExact(Math.addExact(Math.subtractExact(season.finance().ledger(seller).cash(),OfferService.reserve(career,seller,through)),Math.addExact(feeCents,Math.multiplyExact(soldWage,(long)soldWeeks))),Math.multiplyExact(cheapest,(long)weeks));
            return headroom>=0;
        } catch(ArithmeticException overflow) { return false; }
    }
    /** Lets AI selling clubs answer open club transfers: the sale is accepted if the fee reaches {@value #ASKING_WEEKS} weekly wages of the player
     * and the club can afford a replacement and keeps at least four registered players; a spare player covers the lineup slot first, otherwise the slot is filled by the next repair round. The player accepts the terms that already passed the minimum-wage rule.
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
            boolean employed=season.contracts().active().stream().anyMatch(x->x.player().equals(offer.player())&&x.club().equals(seller));
            if(!employed||refusalReason(state,seller,offer.player(),offer.feeCents()).isPresent())continue;
            if(c.activeRoster().contains(offer.player())) {
                var spare=c.registeredRoster().stream().filter(p->!c.activeRoster().contains(p)&&!p.equals(offer.player())&&ContractService.eligible(season.contracts(),seller,p,entitled)).sorted().findFirst();
                // Without a spare the club still sells while it keeps four registered players; its next repair round signs a replacement.
                if(spare.isEmpty()) { if(c.registeredRoster().size()<5)continue; }
                else {
                var order=new ArrayList<>(c.activeRoster());order.set(order.indexOf(offer.player()),spare.get());
                var igl=order.contains(c.designatedIgl())?c.designatedIgl():order.getFirst();
                state=CareerCoordinator.apply(state,new CareerCommand.SetActiveRoster("ai-cover-"+offer.id(),state.revision(),seller,order,igl));
                }
            }
            if(!state.transfers().agreement(offer.id()).orElseThrow().sellerAccepted())state=CareerCoordinator.apply(state,new CareerCommand.AcceptSale("ai-sale-"+offer.id(),state.revision(),offer.id()));
            if(!state.transfers().agreement(offer.id()).orElseThrow().playerAccepted())state=CareerCoordinator.apply(state,new CareerCommand.AcceptPlayerTerms("ai-terms-"+offer.id(),state.revision(),offer.id()));
        }
        return state;
    }
    /** One step of the AI answer to money trouble: let the most expensive registered player go if a replacement would cost at least a fifth less,
     * and when nothing is left to shed, dissolve the club and start a new team with a cash injection. */
    private static CareerState remedy(CareerState state,ClubId club) {
        var season=state.season();var c=season.world().club(club);var rules=state.transfers().rules();
        long cheapest=season.world().players().stream().filter(p->season.world().ownerOf(p.id()).isEmpty()&&state.archivedPlayer(p.id()).isEmpty()).mapToLong(p->OfferService.minimumWeeklyCents(state,p,club)).min().orElse(Long.MAX_VALUE);
        CareerPlayerId worst=null;long worstWage=0;
        for(var p:c.registeredRoster().stream().sorted().toList()) {
            long wage=season.contracts().active().stream().filter(x->x.player().equals(p)&&x.club().equals(club)).mapToLong(PlayerContract::weeklyCents).max().orElse(0);
            boolean bench=!c.activeRoster().contains(p);
            if(wage*4>cheapest*5&&(wage>worstWage||wage==worstWage&&bench&&worst!=null&&c.activeRoster().contains(worst))) { worst=p;worstWage=wage; }
        }
        String tag="ai-"+club.value()+"-w"+season.absoluteWeek()+"-r"+state.revision();
        if(worst!=null) {
            var sold=sell(state,club,worst,worstWage,tag);
            return sold.isPresent()?sold.get():CareerCoordinator.apply(state,new CareerCommand.ReleasePlayer(tag+"-release",state.revision(),club,worst));
        }
        return CareerCoordinator.apply(state,new CareerCommand.RebootClub(tag+"-reboot",state.revision(),club));
    }
    /** The fee an AI club asks for one of its players: {@value #ASKING_WEEKS} weekly wages in the legacy card, the value-based {@link PlayerValue#fee} in the large world.
     * @param career current career
     * @param seller selling club
     * @param player his registered player
     * @return fee in cents
     * @throws ArithmeticException if the amount overflows
     */
    public static long askingFee(CareerState career,ClubId seller,CareerPlayerId player) {
        var season=career.season();
        long wage=season.contracts().active().stream().filter(x->x.player().equals(player)&&x.club().equals(seller)).mapToLong(PlayerContract::weeklyCents).max().orElse(0);
        if(season.rules().largeWorld())return PlayerValue.fee(season.world().player(player),wage,career.trophyPoints(player));
        return Math.multiplyExact(wage,(long)ASKING_WEEKS);
    }
    /** Tries to sell a player to the first AI club (by club ID) that can pay {@value #ASKING_WEEKS} weekly wages as fee plus his minimum wage, through the ordinary transfer rules.
     * Only possible in the transfer window; the seller must be able to cover the lineup slot. Any rule that fails means no sale.
     * @return career after the completed sale, or empty if no buyer, window or cover exists, in which case the caller releases the player
     */
    private static Optional<CareerState> sell(CareerState state,ClubId seller,CareerPlayerId player,long wage,String tag) {
        if(!state.season().transferWindowOpen())return Optional.empty();
        var season=state.season();var human=season.controlledClub();var rules=state.transfers().rules();var p=season.world().player(player);
        for(var buyer:season.world().clubs().stream().map(Club::id).sorted().toList()) {
            if(buyer.equals(seller)||human.filter(buyer::equals).isPresent())continue;
            var offer=new ContractOffer(tag+"-sale-"+buyer.value(),buyer,player,OfferService.minimumWeeklyCents(state,p,buyer),rules.defaultDurationWeeks(),Optional.of(seller),askingFee(state,seller,player),season.absoluteWeek(),season.absoluteWeek()+rules.offerValidityWeeks(),state.revision());
            if(!OfferService.preview(state,offer).accepted())continue;
            try {
                var next=CareerCoordinator.apply(state,new CareerCommand.SubmitOffer("ai-submit-"+offer.id(),state.revision(),offer));
                next=answerTransfers(next);
                if(next.transfers().agreement(offer.id()).filter(TransferAgreement::ready).isEmpty())return Optional.empty();
                next=CareerCoordinator.apply(next,new CareerCommand.CompleteTransfer("ai-complete-"+offer.id(),next.revision(),offer.id()));
                return Optional.of(next);
            } catch(IllegalArgumentException | IllegalStateException refused) { return Optional.empty(); }
        }
        return Optional.empty();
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
        for(var club:clubs) {
            for(int attempt=0;;attempt++) {
                List<CareerCommand> commands;
                try { commands=plan(state,club); }
                catch(Distress distress) {
                    if(attempt>=MAX_REMEDIES)throw distress;
                    state=remedy(state,club);continue;
                }
                for(var cmd:commands) {
                    if(cmd instanceof CareerCommand.SetActiveRoster)continue;
                    state=CareerCoordinator.apply(state,cmd);offered=true;
                }
                break;
            }
        }
        if(offered)state=CareerCoordinator.apply(state,new CareerCommand.ResolveOffers("ai-resolve-w"+state.season().absoluteWeek()+"-r"+state.revision(),state.revision()));
        for(var club:clubs) {
            var cmd=lineup(state,club,state.revision());
            if(cmd.isPresent())state=CareerCoordinator.apply(state,cmd.get());
        }
        return state;
    }
    /** Counts starters of AI clubs who may not play right now, i.e. the holes still to fill. */
    private static int holes(CareerState state) {
        var season=state.season();var human=season.controlledClub();int n=0;final int week=entitledWeek(state);
        for(var club:season.world().clubs()) {
            if(human.filter(club.id()::equals).isPresent())continue;
            for(var p:club.activeRoster())if(!(ContractService.eligible(season.contracts(),club.id(),p,week)&&season.world().ownerOf(p).equals(Optional.of(club.id()))))n++;
        }
        return n;
    }
    /** Extra weeks per slot group added to AI renewals so that a roster does not expire all at once. */
    static final int STAGGER_WEEKS=4;
    /** Most rounds {@link #settle} plays before it forces remedies on clubs that do not progress. */
    static final int MAX_SETTLE_ROUNDS=14;
    /** Runs AI rounds until every AI club can field five entitled players.
     * A round that does not reduce the number of holes triggers one remedy step (let the most expensive player go, or reboot the club) for each club that still has a hole,
     * so the loop cannot stall on a club whose cash only ever allows a single signing.
     * @param career career at a boundary where a market round is legal and no series of the current week has begun
     * @return career in which all AI clubs are ready, or the best state reached after {@value #MAX_SETTLE_ROUNDS} rounds
     * @throws NullPointerException if career is null
     */
    public static CareerState settle(CareerState career) {
        var state=career;
        for(int i=0;i<MAX_SETTLE_ROUNDS;i++) {
            int before=holes(state);if(before==0)return state;
            state=round(state);
            if(holes(state)==0)return state;
            if(holes(state)>=before) {
                var human=state.season().controlledClub();
                for(var club:state.season().world().clubs().stream().map(Club::id).sorted().toList()) {
                    if(human.filter(club::equals).isPresent())continue;
                    final var snapshot=state;var c=snapshot.season().world().club(club);
                    if(c.activeRoster().stream().anyMatch(p->!snapshot.season().world().ownerOf(p).equals(Optional.of(club))||!ContractService.eligible(snapshot.season().contracts(),club,p,snapshot.season().absoluteWeek())))state=remedy(state,club);
                }
            }
        }
        // Last resort, as the owner decided: a club that still cannot field five players after all rounds and remedies is dissolved and restarted with fresh capital.
        if(holes(state)>0) {
            var human=state.season().controlledClub();
            for(var club:state.season().world().clubs().stream().map(Club::id).sorted().toList()) {
                if(human.filter(club::equals).isPresent())continue;
                final var snapshot=state;var c=snapshot.season().world().club(club);
                if(c.activeRoster().stream().anyMatch(p->!snapshot.season().world().ownerOf(p).equals(Optional.of(club))||!ContractService.eligible(snapshot.season().contracts(),club,p,snapshot.season().absoluteWeek())))
                    state=CareerCoordinator.apply(state,new CareerCommand.RebootClub("ai-"+club.value()+"-w"+snapshot.season().absoluteWeek()+"-r"+state.revision()+"-final-reboot",state.revision(),club));
            }
            for(int i=0;i<3&&holes(state)>0;i++)state=round(state);
        }
        return state;
    }
}
