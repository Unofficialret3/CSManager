package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.TeamId;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Deterministic, explainable pre-tactic buy planner (J-05, roadmap J2 &#167;7). Reads only
 * one team's own balances, carry, side, loss state, role assignments and IGL profile
 * against the legal catalog; enemy loadouts are never an input. Produces an ordered,
 * ledger-legal purchase list per team plus readable reason codes, without consuming RNG
 * or mutating the ledger itself — the caller (Engine) commits the result through the
 * existing {@link EconomyLedger#buy} barrier.
 *
 * <p>Package selection is a single deterministic construction per computed mode, not a
 * search over enumerated team packages: bounded and explainable, per J-prework &#167;7's
 * warning against unbounded combinatorial search, at the cost of not exploring
 * alternative allocations. This is a documented simulator simplification, not a fitted
 * or verified professional buy policy.
 */
public final class BuyPlanner {

    /** Prices at or above this sentinel are treated as "no legal option for this side",
     * chosen well below {@code Integer.MAX_VALUE} so summing two sentinel-guarded
     * components can never silently overflow into a false-affordable negative cost. */
    private static final int UNAVAILABLE = Integer.MAX_VALUE / 4;

    /** Operational buy mode (J-prework &#167;7); a team-level classification, not a per-player one. */
    public enum Mode {
        /** Reach a policy-defined viable team package where affordable. */ FULL,
        /** Spend more aggressively despite inability to reach the FULL package. */ FORCE,
        /** Preserve a reserve budget, allowing only bounded cheap purchases. */ ECO,
        /** Retain existing gear; no purchases this barrier. */ SAVE
    }

    /** One planned purchase with its human-readable justification.
     * @param purchase the ledger-legal request
     * @param reason readable justification, e.g. "designated sniper priority: team gift from 3"
     */
    public record LineItem(Purchase purchase, String reason) {
        /** Validates shape.
         * @throws NullPointerException if an argument is null
         */
        public LineItem {
            Objects.requireNonNull(purchase);
            Objects.requireNonNull(reason);
        }
    }

    /** One team's complete recommendation for the current buy barrier.
     * @param mode the selected operational mode
     * @param modeReason readable justification for the selected mode
     * @param items ordered planned purchases, ledger-legal in this exact order
     * @param reserveTarget money the plan tries to preserve; informational, not enforced elsewhere
     */
    public record Recommendation(Mode mode, String modeReason, List<LineItem> items, int reserveTarget) {
        /** Copies items.
         * @throws NullPointerException if an argument or item is null
         */
        public Recommendation { items = List.copyOf(items); Objects.requireNonNull(modeReason); }
        /** Returns just the ordered purchase requests, ready for {@link EconomyLedger#buy}.
         * @return ordered purchases
         */
        public List<Purchase> purchases() { return items.stream().map(LineItem::purchase).toList(); }
    }

    private BuyPlanner() { }

    /** Computes one team's buy recommendation for the ledger's current BUY-phase context.
     * @param policy versioned mode thresholds and package priorities
     * @param rules validated economy/equipment rules and firearm catalog
     * @param ledger current ledger, read-only; must be in {@link EconomyLedger.Phase#BUY}
     * @param team persistent team to plan for
     * @param roleAssignments this round's role assignments; need not cover every player
     * @param profile the team's designated-IGL profile, or {@link IglProfile#NEUTRAL}
     * @return immutable recommendation
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if team is unknown to the ledger
     * @throws IllegalStateException if the ledger is not awaiting a buy barrier
     */
    public static Recommendation plan(BuyPolicy policy, EconomyRules rules, EconomyLedger ledger, TeamId team,
            Map<PlayerId, RoleAssignment> roleAssignments, IglProfile profile) {
        Objects.requireNonNull(policy); Objects.requireNonNull(rules); Objects.requireNonNull(ledger);
        Objects.requireNonNull(team); Objects.requireNonNull(roleAssignments); Objects.requireNonNull(profile);
        if (ledger.phase() != EconomyLedger.Phase.BUY) throw new IllegalStateException("Ledger is not awaiting a buy barrier");
        Side side = ledger.context().sides().sideOf(team);
        List<EconomyLedger.Account> members = ledger.accounts().stream().filter(a -> a.team().equals(team)).toList();
        if (members.size() != 5) throw new IllegalArgumentException("Unknown team: " + team);
        WeaponCatalog weapons = rules.weapons();
        EconomyRules.Equipment equipment = rules.equipment();

        Optional<PlayerId> awper = members.stream().map(EconomyLedger.Account::player)
                .filter(id -> { RoleAssignment a = roleAssignments.get(id); return a != null && "AWPer".equals(a.role().name()); })
                .findFirst();

        ModeSelection selection = selectMode(policy, weapons, equipment, side, members, profile);
        Mode mode = selection.mode();

        Map<PlayerId, Integer> remaining = new LinkedHashMap<>();
        for (var a : members) remaining.put(a.player(), a.money());
        List<LineItem> items = new ArrayList<>();

        boolean giftEligible = mode == Mode.FULL && policy.sniperGiftEnabled();
        List<PlayerId> order = processingOrder(members, giftEligible ? awper : Optional.empty());

        switch (mode) {
            case FULL -> buildEquipPass(items, remaining, ledger, weapons, equipment, side, order,
                    policy.weaponTierFullBuy(), policy.kitFullBuy(), giftEligible ? awper : Optional.empty());
            case FORCE -> buildEquipPass(items, remaining, ledger, weapons, equipment, side, order,
                    policy.weaponTierForceBuy(), policy.kitForceBuy(), Optional.empty());
            case ECO -> buildEcoPass(items, remaining, ledger, weapons, equipment, side, order, policy.ecoPerPlayerBudget());
            case SAVE -> { /* Retain existing gear; no purchases this barrier. */ }
        }
        if (mode == Mode.FULL) buildUtilityPass(items, remaining, ledger, equipment, order, policy.utilityFullSmoke(), policy.utilityFullFlash());
        if (mode == Mode.FORCE) buildUtilityPass(items, remaining, ledger, equipment, order, policy.utilityForceSmoke(), policy.utilityForceFlash());

        int reserveTarget = mode == Mode.ECO ? policy.ecoReserveTarget() : 0;
        return new Recommendation(mode, selection.reason(), items, reserveTarget);
    }

    private record ModeSelection(Mode mode, String reason) { }

    /** Chooses the team-level mode from self-sufficiency, force-capability and existing carry. */
    private static ModeSelection selectMode(BuyPolicy policy, WeaponCatalog weapons, EconomyRules.Equipment equipment,
            Side side, List<EconomyLedger.Account> members, IglProfile profile) {
        int rifleTierPrice = cheapestPrice(weapons, WeaponCategory.RIFLE, side);
        int cheapWeaponPrice = Math.min(cheapestPrice(weapons, WeaponCategory.SMG, side), cheapestPrice(weapons, WeaponCategory.PISTOL, side));

        int selfSufficient = 0, forceCapable = 0, savedRifle = 0;
        for (var a : members) {
            Loadout old = a.loadout();
            boolean hasRifleTier = !old.primary().isBlank()
                    && switch (weapons.require(old.primary()).category()) { case RIFLE, SNIPER -> true; default -> false; };
            if (hasRifleTier) savedRifle++;
            int armorCost = plannedArmorCost(old, equipment);

            int fullWeaponComponent = hasRifleTier ? 0 : rifleTierPrice;
            if (fullWeaponComponent < UNAVAILABLE && a.money() >= fullWeaponComponent + armorCost) selfSufficient++;

            int forceWeaponComponent = hasRifleTier ? 0 : Math.min(rifleTierPrice, cheapWeaponPrice);
            if (forceWeaponComponent < UNAVAILABLE && a.money() >= forceWeaponComponent + armorCost) forceCapable++;
        }
        double fullFraction = selfSufficient / 5.0, forceFraction = forceCapable / 5.0, savedFraction = savedRifle / 5.0;
        double riskAdjustment = profile.riskTolerance() * policy.riskToleranceForceSpread();
        double effectiveForceThreshold = Math.max(0, Math.min(1, policy.forceMinPlayerFraction() - riskAdjustment));

        if (fullFraction >= policy.fullBuyMinPlayerFraction())
            return new ModeSelection(Mode.FULL, "FULL: " + selfSufficient + "/5 players self-sufficient for a rifle-tier package");
        if (savedFraction >= policy.saveMinPlayerFraction())
            return new ModeSelection(Mode.SAVE, "SAVE: " + savedRifle + "/5 players already carry a rifle-tier weapon");
        if (forceFraction >= effectiveForceThreshold)
            return new ModeSelection(Mode.FORCE, "FORCE: " + forceCapable + "/5 players can afford a cheap weapon and armor"
                    + (riskAdjustment != 0 ? " (IGL risk-adjusted threshold " + round2(effectiveForceThreshold) + ")" : ""));
        return new ModeSelection(Mode.ECO, "ECO: insufficient team package (" + selfSufficient + "/5 full, " + forceCapable + "/5 force-capable)");
    }

    private static double round2(double v) { return Math.round(v * 100) / 100.0; }

    /** The designated sniper processes first so gift funding draws from pre-spend team money,
     * not from whatever a fixed roster order happens to leave over by the time their turn arrives. */
    private static List<PlayerId> processingOrder(List<EconomyLedger.Account> members, Optional<PlayerId> priorityFirst) {
        if (priorityFirst.isEmpty()) return members.stream().map(EconomyLedger.Account::player).toList();
        List<PlayerId> order = new ArrayList<>();
        order.add(priorityFirst.get());
        for (var a : members) if (!a.player().equals(priorityFirst.get())) order.add(a.player());
        return order;
    }

    /** Shared FULL/FORCE construction: weapon tier (with optional sniper priority), then armor, then kit, per player. */
    private static void buildEquipPass(List<LineItem> items, Map<PlayerId, Integer> remaining, EconomyLedger ledger,
            WeaponCatalog weapons, EconomyRules.Equipment equipment, Side side, List<PlayerId> order,
            List<WeaponCategory> tiers, boolean buyKit, Optional<PlayerId> sniperPriority) {
        for (PlayerId id : order) {
            Loadout old = ledger.account(id).loadout();
            boolean sniperHandled = sniperPriority.isPresent() && sniperPriority.get().equals(id)
                    && trySniperPriority(items, remaining, ledger, weapons, side, id, old);
            if (!sniperHandled) {
                bestAffordable(weapons, tiers, side, remaining.get(id), old).ifPresent(w -> {
                    items.add(new LineItem(new Purchase(id, id, Purchase.Kind.WEAPON, w.id()),
                            "weapon tier: best affordable " + w.category() + " (" + w.id() + ")"));
                    remaining.merge(id, -w.price(), Integer::sum);
                });
            }
            buyArmor(items, remaining, id, old, equipment, "weapon tier");
            if (buyKit && side == Side.CT && !old.kit() && remaining.get(id) >= equipment.kit()) {
                items.add(new LineItem(new Purchase(id, id, Purchase.Kind.KIT, ""), "kit priority: affordable CT kit"));
                remaining.merge(id, -equipment.kit(), Integer::sum);
            }
        }
    }

    /** Self-funds the best affordable sniper; only attempts a single-payer team gift if no sniper is self-affordable.
     * @return whether a sniper (self-funded or gifted) was planned, so the caller skips a normal weapon-tier purchase */
    private static boolean trySniperPriority(List<LineItem> items, Map<PlayerId, Integer> remaining, EconomyLedger ledger,
            WeaponCatalog weapons, Side side, PlayerId awperId, Loadout old) {
        if (!old.primary().isBlank() && weapons.require(old.primary()).category() == WeaponCategory.SNIPER) return false;
        int ownBudget = remaining.get(awperId);
        Optional<WeaponDefinition> own = bestAffordable(weapons, WeaponCategory.SNIPER, side, ownBudget, old.primary());
        if (own.isPresent()) {
            items.add(new LineItem(new Purchase(awperId, awperId, Purchase.Kind.WEAPON, own.get().id()),
                    "designated sniper priority: self-funded " + own.get().id()));
            remaining.merge(awperId, -own.get().price(), Integer::sum);
            return true;
        }
        int cheapest = cheapestPrice(weapons, WeaponCategory.SNIPER, side);
        if (cheapest >= UNAVAILABLE) return false;
        PlayerId donor = null; int donorMoney = -1;
        for (var entry : remaining.entrySet()) {
            if (entry.getKey().equals(awperId) || entry.getValue() < cheapest) continue;
            if (donor == null || entry.getValue() > donorMoney
                    || (entry.getValue() == donorMoney && entry.getKey().value() < donor.value())) {
                donor = entry.getKey(); donorMoney = entry.getValue();
            }
        }
        if (donor == null) return false;
        Optional<WeaponDefinition> gift = bestAffordable(weapons, WeaponCategory.SNIPER, side, donorMoney, old.primary());
        if (gift.isEmpty()) return false;
        items.add(new LineItem(new Purchase(donor, awperId, Purchase.Kind.WEAPON, gift.get().id()),
                "designated sniper priority: team gift from " + donor.value()));
        remaining.merge(donor, -gift.get().price(), Integer::sum);
        return true;
    }

    private static void buildEcoPass(List<LineItem> items, Map<PlayerId, Integer> remaining, EconomyLedger ledger,
            WeaponCatalog weapons, EconomyRules.Equipment equipment, Side side, List<PlayerId> order, int perPlayerBudget) {
        for (PlayerId id : order) {
            Loadout old = ledger.account(id).loadout();
            int cap = Math.min(remaining.get(id), perPlayerBudget);
            int armorCost = plannedArmorCost(old, equipment);
            int spent = 0;
            if (armorCost > 0 && armorCost <= cap) {
                items.add(new LineItem(armorPurchase(id, old), "ECO: armor within per-player budget cap"));
                remaining.merge(id, -armorCost, Integer::sum);
                spent = armorCost;
            }
            bestAffordable(weapons, WeaponCategory.PISTOL, side, cap - spent, old.secondary()).ifPresent(w -> {
                items.add(new LineItem(new Purchase(id, id, Purchase.Kind.WEAPON, w.id()),
                        "ECO: pistol upgrade within per-player budget cap"));
                remaining.merge(id, -w.price(), Integer::sum);
            });
        }
    }

    private static void buildUtilityPass(List<LineItem> items, Map<PlayerId, Integer> remaining, EconomyLedger ledger,
            EconomyRules.Equipment equipment, List<PlayerId> order, int smokeTarget, int flashTarget) {
        for (PlayerId id : order) {
            Loadout old = ledger.account(id).loadout();
            int smokesToBuy = Math.max(0, Math.min(smokeTarget - old.smokes(), equipment.smokeLimit() - old.smokes()));
            int flashesToBuy = Math.max(0, Math.min(flashTarget - old.flashes(), equipment.flashLimit() - old.flashes()));
            int owned = old.smokes() + old.flashes();
            for (int i = 0; i < smokesToBuy && owned < equipment.grenadeLimit() && remaining.get(id) >= equipment.smokePrice(); i++) {
                items.add(new LineItem(new Purchase(id, id, Purchase.Kind.SMOKE, ""), "utility target: smoke"));
                remaining.merge(id, -equipment.smokePrice(), Integer::sum); owned++;
            }
            for (int i = 0; i < flashesToBuy && owned < equipment.grenadeLimit() && remaining.get(id) >= equipment.flashPrice(); i++) {
                items.add(new LineItem(new Purchase(id, id, Purchase.Kind.FLASH, ""), "utility target: flash"));
                remaining.merge(id, -equipment.flashPrice(), Integer::sum); owned++;
            }
        }
    }

    /** Mirrors {@link EconomyLedger}'s exact HELMET/KEVLAR branch and pricing so budgeting never overshoots. */
    private static void buyArmor(List<LineItem> items, Map<PlayerId, Integer> remaining, PlayerId id, Loadout old,
            EconomyRules.Equipment e, String reasonPrefix) {
        int cost = plannedArmorCost(old, e);
        if (cost == 0 || remaining.get(id) < cost) return;
        items.add(new LineItem(armorPurchase(id, old), reasonPrefix + ": full armor/helmet"));
        remaining.merge(id, -cost, Integer::sum);
    }
    private static Purchase armorPurchase(PlayerId id, Loadout old) {
        return new Purchase(id, id, old.helmet() ? Purchase.Kind.KEVLAR : Purchase.Kind.HELMET, "");
    }
    /** Zero means armor/helmet is already complete; mirrors the ledger's own cost branches exactly. */
    private static int plannedArmorCost(Loadout old, EconomyRules.Equipment e) {
        if (!old.helmet()) return old.armor() == e.armorMax() ? e.helmetUpgrade() : e.helmetPackage();
        if (old.armor() < e.armorMax()) return old.armor() == 0 ? e.kevlar() : e.armorRefill();
        return 0;
    }

    private static int cheapestPrice(WeaponCatalog weapons, WeaponCategory category, Side side) {
        int min = UNAVAILABLE;
        for (var w : weapons.weapons()) if (w.category() == category && w.purchaseSides().contains(side)) min = Math.min(min, w.price());
        return min;
    }
    private static Optional<WeaponDefinition> bestAffordable(WeaponCatalog weapons, WeaponCategory category, Side side, int budget, String excludeId) {
        WeaponDefinition best = null;
        for (var w : weapons.weapons()) {
            if (w.category() != category || !w.purchaseSides().contains(side) || w.price() > budget || w.id().equals(excludeId)) continue;
            if (best == null || w.price() > best.price() || (w.price() == best.price() && w.id().compareTo(best.id()) < 0)) best = w;
        }
        return Optional.ofNullable(best);
    }
    /** Tries each tier in order, stopping at the first with an affordable, not-already-owned option. */
    private static Optional<WeaponDefinition> bestAffordable(WeaponCatalog weapons, List<WeaponCategory> tiers, Side side, int budget, Loadout old) {
        for (var tier : tiers) {
            String excludeId = tier == WeaponCategory.PISTOL ? old.secondary() : old.primary();
            Optional<WeaponDefinition> choice = bestAffordable(weapons, tier, side, budget, excludeId);
            if (choice.isPresent()) return choice;
        }
        return Optional.empty();
    }
}
