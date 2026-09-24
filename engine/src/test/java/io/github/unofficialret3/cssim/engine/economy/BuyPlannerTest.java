package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.ai.Role;
import io.github.unofficialret3.cssim.engine.ai.RoleAssignment;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** J-05 acceptance fixtures for {@link BuyPlanner}: full/force/eco/save mode selection,
 * AWPer priority with a genuine team gift, capacity/side legality and real ledger
 * commits of every produced recommendation. */
class BuyPlannerTest {
    private static final TeamId A = new TeamId("alpha"), B = new TeamId("bravo");
    private static final TeamRoster TA = new TeamRoster(A, ids(0, 5)), TB = new TeamRoster(B, ids(5, 10));

    private static PlayerId p(int id) { return new PlayerId(id); }
    private static List<PlayerId> ids(int from, int to) {
        var result = new ArrayList<PlayerId>(); for (int i = from; i < to; i++) result.add(p(i)); return result;
    }
    private static String json() throws Exception { return Files.readString(Path.of(System.getProperty("cssim.dataDir"), "match-rules/simulator-mr12-v2.json")); }
    private static WeaponCatalog weapons() { return WeaponCatalogLoader.load(Path.of(System.getProperty("cssim.dataDir"), "weapons.json")); }
    private static EconomyRules rules(int start) throws Exception {
        return EconomyRules.load(json().replace("\"startMoney\": 800", "\"startMoney\": " + start), weapons());
    }
    private static BuyPolicy policy() throws Exception {
        return BuyPolicy.load(Path.of(System.getProperty("cssim.dataDir"), "match-rules/buy-policy-v1.json"));
    }
    private static EconomyLedger start(int cash) throws Exception {
        return EconomyLedger.start(rules(cash), TA, TB, new RoundContext(0, 0, 0, new SideAssignment(A, B)));
    }
    private static EconomyLedger live(EconomyLedger state, Map<TeamId, List<Purchase>> batches) { return state.buy(state.context(), batches); }
    /** Nobody dies; the round times out and CT wins the objective — the real save/eco rule (timeoutSurvivingT: NO_LOSS_AWARD). */
    private static RoundEconomyFacts timeExpired() {
        return new RoundEconomyFacts(new RoundOutcome(Side.CT, RoundEndReason.TIME_EXPIRED), List.of(), Optional.empty(), Optional.empty(), ids(0, 10));
    }
    private static EconomyLedger nextRound(EconomyLedger state, Map<PlayerId, Loadout> carry) {
        return state.nextRound(new RoundContext(0, state.context().roundIndex() + 1, state.context().startTick() + 100, state.context().sides()),
                EconomyLedger.Reset.NONE, carry);
    }
    private static Map<PlayerId, Loadout> unchangedCarry(EconomyLedger state) {
        var carry = new LinkedHashMap<PlayerId, Loadout>();
        for (var id : ids(0, 10)) carry.put(id, state.account(id).loadout());
        return carry;
    }
    private static Purchase gun(int payer, int recipient, String weapon) { return new Purchase(p(payer), p(recipient), Purchase.Kind.WEAPON, weapon); }
    private static Purchase item(int id, Purchase.Kind kind) { return new Purchase(p(id), p(id), kind, ""); }
    private static Map<PlayerId, RoleAssignment> awper(int id) {
        return Map.of(p(id), new RoleAssignment(new Role("AWPer", List.of()), Optional.empty()));
    }
    /** Committing every recommended purchase through the real ledger must never throw. */
    private static void assertLedgerLegal(EconomyLedger state, TeamId team, BuyPlanner.Recommendation recommendation) {
        TeamId other = team.equals(A) ? B : A;
        assertDoesNotThrow(() -> state.buy(state.context(), Map.of(team, recommendation.purchases(), other, List.of())));
    }

    @Test void pistolRoundIsEcoWithinPerPlayerBudgetAndLedgerLegal() throws Exception {
        var state = start(800);
        var recommendation = BuyPlanner.plan(policy(), rules(800), state, A, Map.of(), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.ECO, recommendation.mode());
        assertEquals(2000, recommendation.reserveTarget());
        Map<PlayerId, Integer> spend = new LinkedHashMap<>();
        for (var line : recommendation.items()) {
            var w = line.purchase();
            int cost = switch (w.kind()) {
                case WEAPON -> weapons().require(w.weaponId()).price();
                case KEVLAR -> 650; case HELMET -> 1000; case KIT -> 400; case SMOKE -> 300; case FLASH -> 200;
            };
            spend.merge(w.payer(), cost, Integer::sum);
        }
        for (var v : spend.values()) assertTrue(v <= 700, "ECO purchase exceeded the per-player budget cap: " + v);
        assertLedgerLegal(state, A, recommendation);
    }

    @Test void fullBuyReachesRifleArmorAndUtilityAndStaysSideLegal() throws Exception {
        var state = start(9000);
        var recommendation = BuyPlanner.plan(policy(), rules(9000), state, B, Map.of(), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.FULL, recommendation.mode());
        var w = weapons();
        boolean anyRifle = false, anySmoke = false, anyFlash = false, anyHelmet = false;
        for (var line : recommendation.items()) {
            var pur = line.purchase();
            if (pur.kind() == Purchase.Kind.WEAPON) {
                var def = w.require(pur.weaponId());
                assertTrue(def.purchaseSides().contains(Side.CT), "T-only weapon recommended for CT: " + pur.weaponId());
                if (def.category() == WeaponCategory.RIFLE) anyRifle = true;
            }
            if (pur.kind() == Purchase.Kind.SMOKE) anySmoke = true;
            if (pur.kind() == Purchase.Kind.FLASH) anyFlash = true;
            if (pur.kind() == Purchase.Kind.HELMET) anyHelmet = true;
        }
        assertTrue(anyRifle); assertTrue(anySmoke); assertTrue(anyFlash); assertTrue(anyHelmet);
        assertLedgerLegal(state, B, recommendation);
    }

    @Test void savedRifleCarriesForwardAsSaveModeWithNoPurchases() throws Exception {
        var state = start(3000);
        state = live(state, Map.of(A, List.of(gun(0, 0, "ak_47"), gun(1, 1, "ak_47"), gun(2, 2, "ak_47"), gun(3, 3, "ak_47"), gun(4, 4, "ak_47")), B, List.of()));
        state = state.settle(state.context(), timeExpired());
        for (var id : ids(0, 5)) assertEquals(300, state.account(id).money()); // 3000 - 2700, excluded from award
        state = nextRound(state, unchangedCarry(state));
        var recommendation = BuyPlanner.plan(policy(), rules(3000), state, A, Map.of(), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.SAVE, recommendation.mode());
        assertTrue(recommendation.items().isEmpty());
        assertLedgerLegal(state, A, recommendation);
    }

    @Test void depletedArmorIsToppedUpWithinFullBuyAndGrenadeCarryLimitsAreRespected() throws Exception {
        var state = start(9000);
        state = live(state, Map.of(A, List.of(item(0, Purchase.Kind.HELMET), item(0, Purchase.Kind.SMOKE), item(0, Purchase.Kind.FLASH), item(0, Purchase.Kind.FLASH)), B, List.of()));
        state = state.settle(state.context(), timeExpired());
        var carry = unchangedCarry(state);
        // Simulate combat depletion the ledger itself cannot express: armor partially spent, grenades already at their carry limits.
        var before = state.account(p(0)).loadout();
        var depleted = new Loadout(before.primary(), before.secondary(), 30, before.helmet(), before.kit(), before.smokes(), before.flashes());
        carry.put(p(0), depleted);
        state = nextRound(state, carry);
        var recommendation = BuyPlanner.plan(policy(), rules(9000), state, A, Map.of(), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.FULL, recommendation.mode());
        var p0Items = recommendation.items().stream().filter(l -> l.purchase().payer().equals(p(0))).toList();
        assertTrue(p0Items.stream().anyMatch(l -> l.purchase().kind() == Purchase.Kind.KEVLAR), "expected an armor refill, not a repurchased helmet");
        assertTrue(p0Items.stream().noneMatch(l -> l.purchase().kind() == Purchase.Kind.SMOKE), "smoke already at its carry limit");
        assertTrue(p0Items.stream().noneMatch(l -> l.purchase().kind() == Purchase.Kind.FLASH), "flash already at its carry limit");
        assertLedgerLegal(state, A, recommendation);
    }

    @Test void designatedAwperSelfFundsTheBestAffordableSniper() throws Exception {
        var state = start(9000);
        var recommendation = BuyPlanner.plan(policy(), rules(9000), state, A, awper(0), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.FULL, recommendation.mode());
        var sniper = recommendation.items().stream().filter(l -> l.purchase().payer().equals(p(0)) && l.purchase().kind() == Purchase.Kind.WEAPON).findFirst().orElseThrow();
        assertEquals(sniper.purchase().recipient(), sniper.purchase().payer());
        assertEquals(WeaponCategory.SNIPER, weapons().require(sniper.purchase().weaponId()).category());
        assertTrue(sniper.reason().contains("self-funded"));
        assertLedgerLegal(state, A, recommendation);
    }

    @Test void awperUnaffordableAloneReceivesASinglePayerTeamGift() throws Exception {
        var state = start(6000);
        // p0 (designated AWPer) spends down to 1600 — below even the cheapest sniper (ssg_08, 1700).
        // p1 spends down to exactly 4750 (the AWP's price) so the gift resolves to a specific, assertable weapon.
        // p2-p4 keep enough for their own rifle+armor package but strictly less than p1, so p1 is the unique richest donor.
        state = live(state, Map.of(A, List.of(
                gun(0, 0, "ak_47"), item(0, Purchase.Kind.HELMET), item(0, Purchase.Kind.SMOKE), item(0, Purchase.Kind.FLASH), item(0, Purchase.Kind.FLASH),
                gun(1, 1, "mac_10"), item(1, Purchase.Kind.FLASH),
                gun(2, 2, "mac_10"), item(2, Purchase.Kind.FLASH), item(2, Purchase.Kind.FLASH),
                gun(3, 3, "mac_10"), item(3, Purchase.Kind.FLASH), item(3, Purchase.Kind.FLASH),
                gun(4, 4, "mac_10"), item(4, Purchase.Kind.FLASH), item(4, Purchase.Kind.FLASH)
        ), B, List.of()));
        assertEquals(1600, state.account(p(0)).money());
        assertEquals(4750, state.account(p(1)).money());
        assertTrue(state.account(p(2)).money() < 4750 && state.account(p(2)).money() >= 2800);
        state = state.settle(state.context(), timeExpired());
        state = nextRound(state, unchangedCarry(state));

        var recommendation = BuyPlanner.plan(policy(), rules(6000), state, A, awper(0), IglProfile.NEUTRAL);
        assertEquals(BuyPlanner.Mode.FULL, recommendation.mode());
        var gift = recommendation.items().stream()
                .filter(l -> l.purchase().recipient().equals(p(0)) && l.purchase().kind() == Purchase.Kind.WEAPON
                        && weapons().require(l.purchase().weaponId()).category() == WeaponCategory.SNIPER)
                .findFirst().orElseThrow();
        assertEquals(p(1), gift.purchase().payer());
        assertEquals("awp", gift.purchase().weaponId());
        assertTrue(gift.reason().contains("team gift"));
        assertLedgerLegal(state, A, recommendation);
    }
}
