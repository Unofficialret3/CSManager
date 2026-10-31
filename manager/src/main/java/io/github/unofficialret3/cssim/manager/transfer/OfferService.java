package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.manager.career.CareerState;
import io.github.unofficialret3.cssim.manager.contracts.*;
import io.github.unofficialret3.cssim.manager.finance.FinanceService;
import io.github.unofficialret3.cssim.manager.season.SeasonPhase;
import io.github.unofficialret3.cssim.manager.world.*;
import java.io.IOException;
import java.math.*;
import java.util.*;
/** Offer rules shared by humans and AI: minimum wage, affordability preview and atomic resolution.
 * Only this class reads a player's ambition; it never leaves the private decision path. */
public final class OfferService {
    /** Stateless service. */
    private OfferService() { }
    /** Result of checking an offer; preview and acceptance use the very same computation.
     * @param accepted whether the offer would be accepted now
     * @param reason {@code accepted} or the first violated rule
     * @param reserveCents liquidity already committed to existing contracts and loans inside the horizon
     * @param commitmentCents wages the new contract adds inside the horizon, including an unpaid current week
     */
    public record Verdict(boolean accepted,String reason,long reserveCents,long commitmentCents) { }
    /** Computes the weekly minimum wage with the bundled rule card.
     * @param player candidate
     * @return cents, rounded half up
     * @throws NullPointerException if player is null
     * @throws IllegalStateException if the bundled rule card is unreadable
     */
    public static long minimumWeeklyCents(CareerPlayer player) { return minimumWeeklyCents(player,TransferState.initial().rules()); }
    /** Most title points that still raise the asked wage.
     */
    public static final int MAX_TITLE_POINTS=10;
    /** Wage a player asks from one club: the skill-based minimum, raised by his titles (a proven player asks more) and lowered or raised by the rank of the signing club
     * (a good team attracts players, a weak one has to pay extra). Legacy cards have neither effect.
     * @param career current career: titles and ranking
     * @param player candidate
     * @param club signing or renewing club
     * @return cents
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the club is unknown
     */
    public static long minimumWeeklyCents(CareerState career,CareerPlayer player,ClubId club) {
        var rules=career.transfers().rules();
        if(!rules.wageDependsOnContext())return minimumWeeklyCents(player,rules);
        var ranking=career.season().ranking();
        return minimumWeeklyCents(player,rules,career.trophyPoints(player.id()),ranking.position(club),ranking.entries().size());
    }
    /** The asked wage for explicit titles and club position.
     * @param player candidate
     * @param rules rule card
     * @param titlePoints title points the player has won, a Major counting three
     * @param clubPosition zero-based ranking position of the signing club
     * @param clubs number of ranked clubs
     * @return cents, rounded half up
     * @throws NullPointerException if an argument is null
     */
    public static long minimumWeeklyCents(CareerPlayer player,TransferRules rules,int titlePoints,int clubPosition,int clubs) {
        long base=minimumWeeklyCents(player,rules);
        if(!rules.wageDependsOnContext())return base;
        int points=Math.min(Math.max(0,titlePoints),MAX_TITLE_POINTS);
        // The club-rank adjustment is kept exact (permille with six decimals) and only the final wage is rounded, half up.
        var clubPermille=clubs<2?BigDecimal.ZERO:BigDecimal.valueOf(rules.wageBestClubPermille()).add(BigDecimal.valueOf(rules.wageWorstClubPermille()-rules.wageBestClubPermille()).multiply(BigDecimal.valueOf(clubPosition)).divide(BigDecimal.valueOf(clubs-1),6,RoundingMode.HALF_UP));
        var factor=BigDecimal.valueOf(1000L+rules.wageTrophyPermille()*(long)points).multiply(BigDecimal.valueOf(1000L).add(clubPermille));
        return BigDecimal.valueOf(base).multiply(factor).divide(BigDecimal.valueOf(1_000_000L),0,RoundingMode.HALF_UP).longValueExact();
    }
    /** Computes {@code round_half_up(base + mean attribute * perSkill + ambition * perAmbition)} exactly in decimals; with a wage pivot the skill part is {@code perSkill * pivot * (1 + growth)^(mean - pivot)}.
     * @param player candidate
     * @param rules rule card
     * @return cents
     * @throws NullPointerException if an argument is null
     */
    public static long minimumWeeklyCents(CareerPlayer player,TransferRules rules) {
        var a=player.attributes();var sum=BigDecimal.ZERO;
        for(double v:new double[]{a.aim(),a.rifling(),a.awping(),a.reaction(),a.gameSense(),a.consistency(),a.communication(),a.discipline(),a.leadership(),a.composure()})sum=sum.add(BigDecimal.valueOf(v));
        var mean=sum.divide(BigDecimal.TEN);
        if(rules.wageSkillPivot()>0) {
            double factor=StrictMath.pow(1.0+rules.wageGrowthPermille()/1000.0,mean.doubleValue()-rules.wageSkillPivot());
            var skillPart=BigDecimal.valueOf(rules.minimumWagePerSkill()).multiply(BigDecimal.valueOf(rules.wageSkillPivot())).multiply(BigDecimal.valueOf(factor));
            return BigDecimal.valueOf(rules.minimumWageBase()).add(skillPart).add(BigDecimal.valueOf(player.personality().ambition()).multiply(BigDecimal.valueOf(rules.minimumWagePerAmbition()))).setScale(0,RoundingMode.HALF_UP).longValueExact();
        }
        return BigDecimal.valueOf(rules.minimumWageBase()).add(mean.multiply(BigDecimal.valueOf(rules.minimumWagePerSkill()))).add(BigDecimal.valueOf(player.personality().ambition()).multiply(BigDecimal.valueOf(rules.minimumWagePerAmbition())))
            .setScale(0,RoundingMode.HALF_UP).longValueExact();
    }
    /** Sums everything a club has committed from the week after the current one up to and including a week.
     * Wages already booked this week are not counted; future income never reduces the reserve.
     * @param career current career
     * @param club club to inspect
     * @param throughWeek last absolute week of the horizon
     * @return wages of contracts effective in the range plus unrepaid loan repayments due in it
     * @throws NullPointerException if an argument is null
     * @throws ArithmeticException on overflow
     */
    public static long reserve(CareerState career,ClubId club,int throughWeek) { return reserve(career.season(),club,throughWeek); }
    /** Same reserve computed straight from a season, for views that hold no market state.
     * @param season current season
     * @param club club to inspect
     * @param throughWeek last absolute week of the horizon
     * @return committed wages and loan repayments in the range
     * @throws NullPointerException if an argument is null
     * @throws ArithmeticException on overflow
     */
    public static long reserve(io.github.unofficialret3.cssim.manager.season.SeasonState season,ClubId club,int throughWeek) {
        int now=season.absoluteWeek();long total=0;
        for(int week=now+1;week<=throughWeek;week++)
            for(var s:ContractService.wages(season.contracts(),week))if(s.club().equals(club))total=Math.addExact(total,s.weeklyCents());
        for(var loan:season.finance().loans())if(loan.club().equals(club)&&!loan.repaid()&&loan.dueWeek()>now&&loan.dueWeek()<=throughWeek)total=Math.addExact(total,loan.repayment());
        return total;
    }
    /** First week of a new contract: now between series, otherwise the next unopened week; renewals continue where the old contract ends.
     * @param career current career
     * @param offer proposal
     * @return absolute start week
     */
    public static int startWeek(CareerState career,ContractOffer offer) {
        var season=career.season();int now=season.absoluteWeek();
        if(season.world().ownerOf(offer.player()).equals(Optional.of(offer.buyer())))
            return season.contracts().active().stream().filter(c->c.player().equals(offer.player())&&c.club().equals(offer.buyer())).mapToInt(PlayerContract::endWeek).max().orElse(now+1);
        return season.phase()==SeasonPhase.MATCH_PENDING?now:now+1;
    }
    /** Checks an offer against every rule without changing anything.
     * @param career current career
     * @param offer proposal
     * @return verdict with the committed and the new liquidity
     * @throws NullPointerException if an argument is null
     */
    public static Verdict preview(CareerState career,ContractOffer offer) {
        var rules=career.transfers().rules();var world=career.season().world();
        try {
            boolean transfer=offer.seller().isPresent();
            if(offer.durationWeeks()<rules.minDurationWeeks()||offer.durationWeeks()>rules.maxDurationWeeks())return reject("duration outside "+rules.minDurationWeeks()+"-"+rules.maxDurationWeeks()+" weeks",0,0);
            if(world.clubs().stream().noneMatch(c->c.id().equals(offer.buyer())))return reject("unknown buyer",0,0);
            if(transfer&&world.clubs().stream().noneMatch(c->c.id().equals(offer.seller().orElseThrow())))return reject("unknown seller",0,0);
            if(world.players().stream().noneMatch(p->p.id().equals(offer.player())))return reject("unknown player",0,0);
            if(career.archivedPlayer(offer.player()).isPresent())return reject("player left the market",0,0);
            var owner=world.ownerOf(offer.player());boolean renewal=!transfer&&owner.equals(Optional.of(offer.buyer()));
            if(transfer&&!career.season().transferWindowOpen())return reject("club transfers are only possible in the transfer window",0,0);
            if(transfer&&!owner.equals(offer.seller()))return reject("seller does not employ the player",0,0);
            if(!transfer&&owner.isPresent()&&!renewal)return reject("player belongs to another club",0,0);
            if(offer.weeklyCents()<minimumWeeklyCents(career,world.player(offer.player()),offer.buyer()))return reject("wage below the player's minimum",0,0);
            if(!renewal&&world.club(offer.buyer()).registeredRoster().size()>=rules.maxRegistered())return reject("roster is full",0,0);
            if(transfer&&offer.feeCents()>career.season().finance().ledger(offer.buyer()).allocation().transfers())return reject("fee exceeds the transfers budget",0,0);
            return liquidity(career,offer.buyer(),offer.feeCents(),offer.weeklyCents(),startWeek(career,offer),offer.durationWeeks());
        } catch(ArithmeticException overflow) { return reject("arithmetic overflow",0,0); }
    }
    /** Checks whether a club can carry a new wage commitment and fee: cash after fee, committed reserve and the new wages in the horizon must stay non-negative.
     * Shared by player offers and staff hires so preview and acceptance always use one formula.
     * @param career current career
     * @param club paying club
     * @param fee one-off fee in cents, zero for none
     * @param weeklyCents new weekly wage
     * @param start first week of the new employment
     * @param durationWeeks length of the new employment
     * @return verdict carrying the reserve and the new commitment
     * @throws NullPointerException if career or club is null
     */
    public static Verdict liquidity(CareerState career,ClubId club,long fee,long weeklyCents,int start,int durationWeeks) {
        try {
            var rules=career.transfers().rules();int now=career.season().absoluteWeek(),through=now+rules.reserveHorizonWeeks();
            long reserve=reserve(career,club,through);
            int last=Math.min(through,start+durationWeeks-1);int weeks=Math.max(0,last-start+1);
            long commitment=Math.multiplyExact(weeklyCents,(long)weeks);long cash=career.season().finance().ledger(club).cash();
            if(Math.subtractExact(Math.subtractExact(Math.subtractExact(cash,fee),reserve),commitment)<0)return reject("cash does not cover the liquidity reserve",reserve,commitment);
            return new Verdict(true,"accepted",reserve,commitment);
        } catch(ArithmeticException overflow) { return reject("arithmetic overflow",0,0); }
    }
    /** Shapes a refusal. */
    private static Verdict reject(String reason,long reserve,long commitment) { return new Verdict(false,reason,reserve,commitment); }
    /** Decides every open free-agent and renewal offer valid in a week, atomically and deterministically.
     * Expired offers are removed with an explanation; offers with a seller wait for their own consent flow.
     * Players are handled in career-ID order; competing offers rank by wage, duration, then buyer ID.
     * The revision is left unchanged; the caller publishes the result in its own revision step.
     * @param career current career
     * @param absoluteWeek week of the decision
     * @return career with new contracts, registrations, wage bookings and outcomes
     * @throws NullPointerException if an argument is null
     */
    public static CareerState resolve(CareerState career,int absoluteWeek) {
        var current=career;var outcomes=new ArrayList<OfferOutcome>();var remaining=new ArrayList<ContractOffer>();var pending=new ArrayList<ContractOffer>();
        for(var offer:career.transfers().open()) {
            if(offer.expiresWeek()<=absoluteWeek)outcomes.add(new OfferOutcome(offer.id(),false,"expired",absoluteWeek));
            else if(offer.seller().isPresent())remaining.add(offer);
            else if(offer.submittedWeek()<=absoluteWeek)pending.add(offer);
            else remaining.add(offer);
        }
        var byPlayer=new TreeMap<CareerPlayerId,List<ContractOffer>>();
        for(var offer:pending)byPlayer.computeIfAbsent(offer.player(),k->new ArrayList<>()).add(offer);
        for(var entry:byPlayer.entrySet()) {
            var ranked=new ArrayList<>(entry.getValue());
            ranked.sort(Comparator.comparingLong(ContractOffer::weeklyCents).reversed().thenComparing(Comparator.comparingInt(ContractOffer::durationWeeks).reversed()).thenComparing(ContractOffer::buyer));
            boolean taken=false;
            for(var offer:ranked) {
                if(taken) { outcomes.add(new OfferOutcome(offer.id(),false,"player signed elsewhere",absoluteWeek));continue; }
                var verdict=preview(current,offer);
                if(!verdict.accepted()) { outcomes.add(new OfferOutcome(offer.id(),false,verdict.reason(),absoluteWeek));continue; }
                current=apply(current,offer,absoluteWeek);taken=true;outcomes.add(new OfferOutcome(offer.id(),true,"accepted",absoluteWeek));
            }
        }
        return current.withTransfers(career.transfers().withOpen(remaining,outcomes));
    }
    /** Creates the contract, registration and any immediate wage booking of one accepted offer. */
    private static CareerState apply(CareerState career,ContractOffer offer,int now) {
        var season=career.season();int start=startWeek(career,offer);boolean renewal=season.world().ownerOf(offer.player()).equals(Optional.of(offer.buyer()));
        var contracts=ContractService.sign(season.contracts(),new PlayerContract("contract-"+offer.id(),offer.player(),offer.buyer(),start,start+offer.durationWeeks(),offer.weeklyCents()));
        var world=renewal?season.world():RosterService.register(season.world(),offer.buyer(),offer.player());
        var finance=start==now?FinanceService.bookWage(season.finance(),offer.buyer(),now,offer.player(),offer.weeklyCents()):season.finance();
        return career.withSeasonInPlace(season.withMarketInPlace(world,contracts,finance));
    }
}
