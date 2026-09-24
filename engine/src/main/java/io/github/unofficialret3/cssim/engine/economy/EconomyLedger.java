package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.core.*;
import java.util.*;

/** Immutable transactional economy for one owning match; no RNG or engine mutation.
 * Operations validate a private draft and return its successor only on complete success.
 * The eventual Engine owner must replace its current ledger once per accepted operation.
 */
public final class EconomyLedger {
    /** Round-boundary reset selected by the owning lifecycle, not by a buy controller. */
    public enum Reset {
        /** Ordinary survivor carry and money continuation. */ NONE,
        /** New map starts with regulation money and empty purchased equipment. */ MAP_START,
        /** Regulation side switch resets to regulation money. */ HALFTIME,
        /** Every overtime half resets to overtime money. */ OVERTIME
    }
    /** Transaction phase; rewards cannot be settled twice or spent during live play. */
    public enum Phase {
        /** Awaiting one complete two-team buy batch, which can be empty. */ BUY,
        /** Purchases committed; waiting for terminal round facts. */ LIVE,
        /** Round facts committed; next round may be constructed. */ SETTLED
    }
    /** Public immutable view of one account.
     * @param player account identity
     * @param team persistent owner team
     * @param money current balance
     * @param loadout owned equipment before physical round depletion
     */
    public record Account(PlayerId player,TeamId team,int money,Loadout loadout) {
        /** Validates account shape.
         * @throws NullPointerException if a reference is null
         * @throws IllegalArgumentException if money is negative
         */
        public Account {
            Objects.requireNonNull(player);Objects.requireNonNull(team);Objects.requireNonNull(loadout);
            if(money<0) throw new IllegalArgumentException("Negative balance");
        }
    }

    private final EconomyRules rules;
    private final List<TeamRoster> teams;
    private final RoundContext context;
    private final Map<PlayerId,Account> accounts;
    private final Map<TeamId,Integer> losses;
    private final List<LedgerEntry> entries;
    private final Phase phase;
    private final List<PlayerId> survivors;

    /** Only validated transitions can construct ledger states. */
    private EconomyLedger(EconomyRules rules,List<TeamRoster> teams,RoundContext context,Draft draft,
            Phase phase,List<PlayerId> survivors) {
        this.rules=rules;this.teams=List.copyOf(teams);this.context=context;
        this.accounts=Collections.unmodifiableMap(new LinkedHashMap<>(draft.accounts));
        this.losses=Collections.unmodifiableMap(new LinkedHashMap<>(draft.losses));
        this.entries=List.copyOf(draft.entries);this.phase=phase;this.survivors=List.copyOf(survivors);
    }

    /** Opens a map's first buy phase, logging every initial grant.
     * @param rules validated rules and firearm table
     * @param teamA first team in canonical transaction order
     * @param teamB second team in canonical transaction order
     * @param context first round of the selected map
     * @return initial ledger with default pistols and no purchased equipment
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if identities overlap or context is incompatible
     */
    public static EconomyLedger start(EconomyRules rules,TeamRoster teamA,TeamRoster teamB,RoundContext context) {
        Objects.requireNonNull(rules);Objects.requireNonNull(teamA);Objects.requireNonNull(teamB);Objects.requireNonNull(context);
        if(teamA.id().equals(teamB.id())||context.roundIndex()!=0) throw bad("Invalid initial context/teams");
        context.sides().sideOf(teamA.id());context.sides().sideOf(teamB.id());
        var teams=List.of(teamA,teamB);var draft=new Draft();
        for(var team:teams) {
            draft.losses.put(team.id(),rules.money().initialLossIndex());
            for(var player:team.players()) {
                if(draft.accounts.containsKey(player)) throw bad("Overlapping rosters");
                draft.accounts.put(player,new Account(player,team.id(),0,defaultLoadout(rules,context.sides().sideOf(team.id()))));
                adjust(draft,context,rules,player,LedgerEntry.Reason.RESET,rules.money().start(),Reset.MAP_START.name());
            }
        }
        return new EconomyLedger(rules,teams,context,draft,Phase.BUY,List.of());
    }

    /** Validates and commits the entire simultaneous buy barrier in team A/B order.
     * @param expected exact current round context
     * @param batches exactly one ordered transaction list per participating team
     * @return successor in LIVE phase, or no result on failure; this value never mutates
     * @throws NullPointerException if an argument, list or request is null
     * @throws IllegalStateException if purchases already committed
     * @throws IllegalArgumentException for stale context, illegal items, gifts, capacity or funds
     */
    public EconomyLedger buy(RoundContext expected,Map<TeamId,List<Purchase>> batches) {
        require(expected,Phase.BUY);Objects.requireNonNull(batches);
        if(batches.size()!=2||!batches.containsKey(teams.get(0).id())||!batches.containsKey(teams.get(1).id()))
            throw bad("Exactly two team batches required");
        var draft=new Draft(this);
        for(var team:teams) for(var request:List.copyOf(batches.get(team.id()))) purchase(draft,team.id(),request);
        return new EconomyLedger(rules,teams,context,draft,Phase.LIVE,List.of());
    }

    /** Computes rewards from complete facts and commits loss progression exactly once.
     * @param expected exact current round context
     * @param facts terminal observations supplied by the engine adapter
     * @return settled successor with reconcilable ledger entries
     * @throws NullPointerException if an argument is null
     * @throws IllegalStateException unless purchases have committed and settlement is pending
     * @throws IllegalArgumentException for stale, duplicate, missing or inconsistent facts
     */
    public EconomyLedger settle(RoundContext expected,RoundEconomyFacts facts) {
        require(expected,Phase.LIVE);Objects.requireNonNull(facts);validateFacts(facts);
        var draft=new Draft(this);
        for(var death:facts.deaths()) {
            if(death.killer().isEmpty()||death.killer().get().equals(death.victim())) continue;
            var killer=account(death.killer().get());var victim=account(death.victim());
            boolean friendly=killer.team().equals(victim.team());
            long amount=friendly ? -(long)rules.money().teamKillPenalty()
                    : death.kind()==RoundEconomyFacts.DeathKind.FIRE ? rules.money().fireKill() : rules.killReward(death.weaponId());
            adjust(draft,context,rules,killer.player(),friendly?LedgerEntry.Reason.TEAM_KILL:LedgerEntry.Reason.KILL,
                    amount,death.kind()+":"+victim.player().value());
        }
        facts.planter().ifPresent(id->adjust(draft,context,rules,id,LedgerEntry.Reason.PLANT,rules.money().plant(),""));
        facts.defuser().ifPresent(id->adjust(draft,context,rules,id,LedgerEntry.Reason.DEFUSE,rules.money().defuse(),""));
        for(var team:teams) {
            boolean won=context.sides().sideOf(team.id())==facts.outcome().winner();
            int tier=losses.get(team.id());
            for(var player:team.players()) {
                boolean excluded=!won&&context.sides().sideOf(team.id())==Side.T
                        &&facts.outcome().reason()==RoundEndReason.TIME_EXPIRED&&facts.survivors().contains(player);
                var reason=won?LedgerEntry.Reason.WIN:excluded?LedgerEntry.Reason.TIMEOUT_EXCLUDED:LedgerEntry.Reason.LOSS;
                int amount=won?rules.money().wins().get(facts.outcome().reason()):excluded?0:rules.money().losses().get(tier);
                adjust(draft,context,rules,player,reason,amount,"");
            }
            draft.losses.put(team.id(),won?Math.max(0,tier-1):Math.min(rules.money().losses().size()-1,tier+1));
        }
        if(facts.planter().isPresent()&&facts.outcome().winner()==Side.CT) {
            for(var team:teams) if(context.sides().sideOf(team.id())==Side.T)
                for(var player:team.players()) adjust(draft,context,rules,player,LedgerEntry.Reason.PLANTED_LOSS,rules.money().plantedLoss(),"");
        }
        return new EconomyLedger(rules,teams,context,draft,Phase.SETTLED,facts.survivors());
    }

    /** Opens a subsequent round using only surviving, depleted inventory or an explicit reset.
     * The lifecycle chooses reset timing; this layer validates context progression and carry.
     * @param next subsequent round context, with nondecreasing global time
     * @param reset lifecycle reset, or NONE for ordinary carry
     * @param remaining exactly the survivors' terminal inventories for NONE; empty for reset
     * @return successor in BUY phase with complete ledger history
     * @throws NullPointerException if an argument or carried loadout is null
     * @throws IllegalStateException unless the current round is settled
     * @throws IllegalArgumentException for reused context, invalid side change or invented carry
     */
    public EconomyLedger nextRound(RoundContext next,Reset reset,Map<PlayerId,Loadout> remaining) {
        Objects.requireNonNull(next);Objects.requireNonNull(reset);Objects.requireNonNull(remaining);
        if(phase!=Phase.SETTLED) throw new IllegalStateException("Settle before opening next round");
        for(var team:teams) next.sides().sideOf(team.id());
        boolean newMap=next.mapIndex()!=context.mapIndex();
        if(next.startTick()<context.startTick() || (newMap
                ? next.roundIndex()!=0||reset!=Reset.MAP_START||entries.stream().anyMatch(e->e.context().mapIndex()==next.mapIndex())
                : (long)next.roundIndex()!=1L+context.roundIndex()||reset==Reset.MAP_START)) throw bad("Invalid next context");
        if(reset==Reset.NONE&&!next.sides().equals(context.sides())) throw bad("Side changes require lifecycle reset");
        if(reset==Reset.NONE) {
            if(remaining.size()!=survivors.size()||!remaining.keySet().containsAll(survivors)) throw bad("Carry must name exactly survivors");
            for(var id:survivors) validateCarry(account(id).loadout(),Objects.requireNonNull(remaining.get(id)));
        } else if(!remaining.isEmpty()) throw bad("Reset cannot carry equipment");
        var draft=new Draft(this);
        for(var team:teams) {
            if(reset!=Reset.NONE) draft.losses.put(team.id(),rules.money().initialLossIndex());
            for(var player:team.players()) {
                var old=draft.accounts.get(player);
                Loadout gear=reset==Reset.NONE&&remaining.containsKey(player)?remaining.get(player)
                        :defaultLoadout(rules,next.sides().sideOf(team.id()));
                draft.accounts.put(player,new Account(player,team.id(),old.money(),gear));
                if(reset!=Reset.NONE) {
                    int grant=reset==Reset.OVERTIME?rules.money().overtime():rules.money().start();
                    adjust(draft,next,rules,player,LedgerEntry.Reason.RESET,(long)grant-old.money(),reset.name());
                }
            }
        }
        return new EconomyLedger(rules,teams,next,draft,Phase.BUY,List.of());
    }

    /** Returns a persistent account snapshot.
     * @param player identity
     * @return immutable account
     * @throws NullPointerException if player is null
     * @throws IllegalArgumentException if player is unknown
     */
    public Account account(PlayerId player) {
        Objects.requireNonNull(player);var account=accounts.get(player);if(account==null) throw bad("Unknown player: "+player);return account;
    }
    /** Returns accounts in team A/B roster order.
     * @return immutable ordered accounts
     */
    public List<Account> accounts() { return List.copyOf(accounts.values()); }
    /** Returns all ledger entries in commit order.
     * @return immutable history
     */
    public List<LedgerEntry> entries() { return entries; }
    /** Returns the current transaction phase.
     * @return phase
     */
    public Phase phase() { return phase; }
    /** Returns the current context.
     * @return round context
     */
    public RoundContext context() { return context; }
    /** Returns the team's next loss-award index.
     * @param team persistent team
     * @return loss tier
     * @throws NullPointerException if team is null
     * @throws IllegalArgumentException if team is unknown
     */
    public int lossIndex(TeamId team) {
        Objects.requireNonNull(team);Integer value=losses.get(team);if(value==null) throw bad("Unknown team");return value;
    }

    /** Validates every fact before constructing any ledger adjustment. */
    private void validateFacts(RoundEconomyFacts facts) {
        var dead=new ArrayList<PlayerId>();
        for(var death:facts.deaths()) {
            account(death.victim());
            if(dead.contains(death.victim())) throw bad("Duplicate death");
            if(death.killer().isPresent()) {
                account(death.killer().get());
                if(death.kind()==RoundEconomyFacts.DeathKind.FIREARM&&dead.contains(death.killer().get())) throw bad("Dead firearm shooter");
            }
            if(death.kind()==RoundEconomyFacts.DeathKind.FIREARM) rules.weapons().require(death.weaponId());
            dead.add(death.victim());
        }
        var living=new ArrayList<PlayerId>();
        for(var id:facts.survivors()) {
            account(id);if(dead.contains(id)||living.contains(id)) throw bad("Invalid survivor partition");living.add(id);
        }
        if(dead.size()+living.size()!=accounts.size()) throw bad("Missing death/survivor facts");
        facts.planter().ifPresent(id->{if(sideOf(id)!=Side.T) throw bad("Planter must be T");});
        facts.defuser().ifPresent(id->{if(sideOf(id)!=Side.CT||!living.contains(id)) throw bad("Defuser must be living CT");});
        var outcome=facts.outcome();
        boolean planted=facts.planter().isPresent();
        if(facts.defuser().isPresent()!=(outcome.reason()==RoundEndReason.BOMB_DEFUSED)) throw bad("Missing/extra defuse attribution");
        if(planted!=(outcome.reason()==RoundEndReason.BOMB_DEFUSED||outcome.reason()==RoundEndReason.BOMB_EXPLODED))
            throw bad("Plant/outcome inconsistency under current round rules");
        switch(outcome.reason()) {
            case BOMB_EXPLODED -> { if(outcome.winner()!=Side.T) throw bad("Bomb winner must be T"); }
            case BOMB_DEFUSED, TIME_EXPIRED -> { if(outcome.winner()!=Side.CT) throw bad("Objective winner must be CT"); }
            case ELIMINATION -> {
                if(living.stream().anyMatch(id->sideOf(id)!=outcome.winner())) throw bad("Elimination loser has survivors");
                // Existing RoundState resolves all-dead ties to CT by checking dead T first.
                if(living.isEmpty()&&outcome.winner()!=Side.CT) throw bad("All-dead tie belongs to CT");
            }
        }
    }

    /** Per-request draft checks make late failures discard the entire buy barrier. */
    private void purchase(Draft draft,TeamId team,Purchase request) {
        var payer=account(request.payer());var recipient=account(request.recipient());
        if(!payer.team().equals(team)||!recipient.team().equals(team)) throw bad("Cross-team purchase");
        if(request.kind()!=Purchase.Kind.WEAPON&&!request.payer().equals(request.recipient())) throw bad("Only firearms may be gifted");
        Side side=context.sides().sideOf(team);var old=draft.accounts.get(request.recipient()).loadout();
        var e=rules.equipment();int cost;Loadout next;
        switch(request.kind()) {
            case WEAPON -> {
                var w=rules.weapons().require(request.weaponId());if(!w.purchaseSides().contains(side)) throw bad("Wrong-side firearm purchase");
                boolean pistol=w.category()==WeaponCategory.PISTOL;
                if(w.id().equals(pistol?old.secondary():old.primary())) throw bad("Already owns this firearm");
                cost=w.price();next=new Loadout(pistol?old.primary():w.id(),pistol?w.id():old.secondary(),old.armor(),old.helmet(),old.kit(),old.smokes(),old.flashes());
            }
            case KEVLAR -> {
                if(old.armor()==e.armorMax()) throw bad("Armor already full");cost=old.armor()==0?e.kevlar():e.armorRefill();
                next=new Loadout(old.primary(),old.secondary(),e.armorMax(),old.helmet(),old.kit(),old.smokes(),old.flashes());
            }
            case HELMET -> {
                if(old.helmet()) throw bad("Helmet already owned; buy armor refill instead");
                cost=old.armor()==e.armorMax()?e.helmetUpgrade():e.helmetPackage();
                next=new Loadout(old.primary(),old.secondary(),e.armorMax(),true,old.kit(),old.smokes(),old.flashes());
            }
            case KIT -> {
                if(side!=Side.CT||old.kit()) throw bad("Kit requires CT without kit");cost=e.kit();
                next=new Loadout(old.primary(),old.secondary(),old.armor(),old.helmet(),true,old.smokes(),old.flashes());
            }
            case SMOKE, FLASH -> {
                boolean smoke=request.kind()==Purchase.Kind.SMOKE;
                if((long)old.smokes()+old.flashes()>=e.grenadeLimit()||(smoke?old.smokes()>=e.smokeLimit():old.flashes()>=e.flashLimit()))
                    throw bad("Grenade capacity exceeded");
                cost=smoke?e.smokePrice():e.flashPrice();
                next=new Loadout(old.primary(),old.secondary(),old.armor(),old.helmet(),old.kit(),old.smokes()+(smoke?1:0),old.flashes()+(smoke?0:1));
            }
            default -> throw new AssertionError(request.kind());
        }
        if(draft.accounts.get(request.payer()).money()<cost) throw bad("Insufficient payer funds");
        adjust(draft,context,rules,request.payer(),LedgerEntry.Reason.PURCHASE,-(long)cost,
                request.kind()+":"+request.weaponId()+":recipient="+request.recipient().value());
        var updated=draft.accounts.get(request.recipient());
        draft.accounts.put(request.recipient(),new Account(updated.player(),updated.team(),updated.money(),next));
    }

    /** Carry may deplete inventory but cannot create or swap items without pickup support. */
    private void validateCarry(Loadout old,Loadout remaining) {
        if(!remaining.primary().equals(old.primary())||!remaining.secondary().equals(old.secondary())
                ||remaining.armor()>old.armor()||remaining.helmet()&&!old.helmet()||remaining.kit()&&!old.kit()
                ||remaining.smokes()>old.smokes()||remaining.flashes()>old.flashes()) throw bad("Invented carry inventory");
    }
    /** Stable team mapping is separate from current side. */
    private Side sideOf(PlayerId id) { return context.sides().sideOf(account(id).team()); }
    /** Rejects stale context before phase or account changes. */
    private void require(RoundContext expected,Phase required) {
        Objects.requireNonNull(expected);if(!context.equals(expected)) throw bad("Stale round context");
        if(phase!=required) throw new IllegalStateException("Expected "+required+", was "+phase);
    }
    /** Default sidearms are grants, not zero-price catalog purchases. */
    private static Loadout defaultLoadout(EconomyRules rules,Side side) {
        return new Loadout("",rules.equipment().defaultPistols().get(side),0,false,false,0,0);
    }
    /** Long intermediates avoid overflow before the authoritative clamp. */
    private static void adjust(Draft draft,RoundContext context,EconomyRules rules,PlayerId player,LedgerEntry.Reason reason,long nominal,String detail) {
        var account=draft.accounts.get(player);int balance=(int)Math.max(0,Math.min(rules.money().cap(),(long)account.money()+nominal));
        draft.entries.add(new LedgerEntry(context,account.team(),player,reason,nominal,balance-account.money(),balance,detail));
        draft.accounts.put(player,new Account(player,account.team(),balance,account.loadout()));
    }
    /** Drafts never escape a validated transition, so rejected batches leave no partial state. */
    private static final class Draft {
        private final Map<PlayerId,Account> accounts=new LinkedHashMap<>();
        private final Map<TeamId,Integer> losses=new LinkedHashMap<>();
        private final List<LedgerEntry> entries=new ArrayList<>();
        /** Empty draft used only for initial grants. */
        private Draft() { }
        /** Copies predecessor state; domain values themselves are immutable. */
        private Draft(EconomyLedger source) { accounts.putAll(source.accounts);losses.putAll(source.losses);entries.addAll(source.entries); }
    }
    /** Domain failures use one predictable exception type. */
    private static IllegalArgumentException bad(String message) { return new IllegalArgumentException(message); }
}
