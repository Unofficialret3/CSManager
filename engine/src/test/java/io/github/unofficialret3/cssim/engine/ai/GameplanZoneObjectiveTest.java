package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.map.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class GameplanZoneObjectiveTest {

    private static GridMap arena01() {
        java.nio.file.Path dataDir = java.nio.file.Path.of(System.getProperty("cssim.dataDir"));
        return GridMapLoader.load(dataDir.resolve("maps/arena_01.json"));
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone) {
        return player(map, id, side, spawnZone, Attributes.AVERAGE, Disposition.NEUTRAL);
    }

    private static Player player(GridMap map, int id, Side side, ZoneId spawnZone, Attributes attributes, Disposition disposition) {
        GridPosition at = map.walkableCellsInZone(spawnZone).getFirst();
        Mover mover = new Mover(map, map.cellCenter(at), 200);
        return new Player(new PlayerId(id), side, mover, attributes, disposition);
    }

    private static AiWeights weights() {
        return new AiWeights("test-gameplan-zone", Map.of());
    }

    /** Runs {@code tactical.candidatesForTesting(player)} {@code trials} times and
     * counts how often both hardcoded site Push candidates were forbidden, leaving
     * only the gameplan objective - i.e. how often the player fully complied. Mirrors
     * {@code ForbidElsewhereRuleTest.countDisobediences}'s exact pattern. */
    private static int countFullyCompliantTrials(TacticalAi tactical, Player player, ZoneId objective, int trials) {
        int compliant = 0;
        for (int i = 0; i < trials; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(player);
            List<ZoneId> pushZones = candidates.stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.equals(List.of(objective))) {
                compliant++;
            }
        }
        return compliant;
    }

    @Test
    void nonPositiveIndependenceMeansTheBoundPlayerAlwaysFollowsTheCall() {
        GridMap map = arena01();
        Attributes highDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 95);
        Disposition noIndependence = new Disposition(0, -1.0, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), highDiscipline, noIndependence);
        Rng rng = new Rng(42L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        int compliant = countFullyCompliantTrials(tactical, t, new ZoneId("MID"), 500);

        assertEquals(500, compliant, "negative (or zero) independence should never leak through, regardless of Discipline");
    }

    @Test
    void highIndependenceLowDisciplineDisobeysMeasurablyMoreOftenThanZeroIndependence() {
        GridMap map = arena01();
        Attributes lowDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 5);
        Disposition highIndependence = new Disposition(0, 1.0, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), lowDiscipline, highIndependence);
        Rng rng = new Rng(42L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        boolean sawMid = false;
        int compliant = 0;
        for (int i = 0; i < 1000; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            List<ZoneId> pushZones = candidates.stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.contains(new ZoneId("MID"))) sawMid = true;
            if (pushZones.equals(List.of(new ZoneId("MID")))) compliant++;
        }
        double rate = compliant / 1000.0;

        assertTrue(sawMid, "the MID objective candidate must be present on every trial, proving the merge mechanism is active");
        assertTrue(rate < 0.5,
                () -> "expected measurably less than fully compliant at low Discipline/high independence, observed rate " + rate);
    }

    @Test
    void higherDisciplineComplianceRateExceedsLowerDisciplineForTheSamePlayer() {
        GridMap map = arena01();
        Disposition someIndependence = new Disposition(0, 0.6, 0);
        Player lowDisciplinePlayer = player(map, 1, Side.T, new ZoneId("T_SPAWN"),
                new Attributes(50, 50, 50, 50, 50, 50, 50, 10), someIndependence);
        Player highDisciplinePlayer = player(map, 1, Side.T, new ZoneId("T_SPAWN"),
                new Attributes(50, 50, 50, 50, 50, 50, 50, 90), someIndependence);
        var lowTactical = new TacticalAi(map, List.of(lowDisciplinePlayer), new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights(), new Rng(7L), Map.of(), Map.of(lowDisciplinePlayer.id(), new ZoneId("MID")), Map.of());
        var highTactical = new TacticalAi(map, List.of(highDisciplinePlayer), new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                weights(), new Rng(7L), Map.of(), Map.of(highDisciplinePlayer.id(), new ZoneId("MID")), Map.of());

        int lowCompliant = countFullyCompliantTrials(lowTactical, lowDisciplinePlayer, new ZoneId("MID"), 1000);
        int highCompliant = countFullyCompliantTrials(highTactical, highDisciplinePlayer, new ZoneId("MID"), 1000);

        assertTrue(highCompliant > lowCompliant,
                () -> "high-Discipline compliant trials (" + highCompliant + ") should exceed low-Discipline (" + lowCompliant + ")");
    }

    @Test
    void aBoundPlayersCandidateListAlwaysIncludesTheHardcodedSitesAlongsideTheObjective() {
        // Proves the mechanism no longer replaces the site candidates outright (P3's
        // old behavior) - they're always present as raw candidates, then filtered
        // probabilistically by ForbidElsewhereRule, not by candidatesFor() itself.
        // Independence must be strictly positive here: EffectiveDiscipline.disobeyChance
        // returns exactly 0 whenever pull=0 (see EffectiveDiscipline.disobeyChance's own
        // doc), so a NEUTRAL (independence=0) player would never disobey and this test
        // would fail deterministically, not flakily - independence=0.7 with moderate
        // Discipline=30 gives disobeyChance ~=0.52 per forbidden candidate, so A_SITE
        // and B_SITE each surviving at least once in 500 trials is all but certain.
        GridMap map = arena01();
        Attributes moderateDiscipline = new Attributes(50, 50, 50, 50, 50, 50, 50, 30);
        Disposition someIndependence = new Disposition(0, 0.7, 0);
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"), moderateDiscipline, someIndependence);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        boolean sawASite = false;
        boolean sawBSite = false;
        for (int i = 0; i < 500; i++) {
            List<ZoneId> pushZones = tactical.candidatesForTesting(t).stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            assertTrue(pushZones.contains(new ZoneId("MID")), "MID missing on trial " + i);
            if (pushZones.contains(new ZoneId("A_SITE"))) sawASite = true;
            if (pushZones.contains(new ZoneId("B_SITE"))) sawBSite = true;
        }
        assertTrue(sawASite, "A_SITE must survive disobedience filtering at least once in 500 trials");
        assertTrue(sawBSite, "B_SITE must survive disobedience filtering at least once in 500 trials");
    }

    @Test
    void anExistingF6RolesOwnZoneMechanicRulesAreRebindNotDuplicated() {
        // An Anchor already carries its own ForbidElsewhereRule(Hold)/PreferZoneRule(Hold)
        // pinned via RoleAssignment.zone(). Binding the SAME player to a gameplan
        // objective must rebind that zone (retargeting Anchor's own rules), not add a
        // second, separate pair of call-specific rules alongside them.
        //
        // Disposition is deliberately NOT neutral: aggression=1.0 gives the Anchor's own
        // AGGRESSION-governed ForbidElsewhereRule(Hold) a real pull=1.0 (observable
        // disobedience leakage even at the DISOBEY_FLOOR), while independence=-1.0 gives
        // a hypothetical duplicate INDEPENDENCE-governed rule pull=max(0,-1.0)=0 (would
        // never leak). If dedup were broken (Fix 1's unwrap() removed), the Anchor's
        // conditional-in-catalog-shape forbid rule wouldn't be recognized as "already
        // defined," a second INDEPENDENCE-governed ForbidElsewhereRule(Hold) would be
        // appended, and every forbidden Hold candidate would need to survive TWO
        // independent RNG draws (the real one plus an always-compliant duplicate)
        // instead of one - suppressing the observable leakage this test asserts below.
        GridMap map = arena01();
        Player ct = player(map, 6, Side.CT, new ZoneId("CT_SPAWN"), Attributes.AVERAGE,
                new Disposition(1.0, -1.0, 0));
        // Wrapped in ConditionalRule, matching data/roles.json's real Anchor.forbidElsewhere
        // shape exactly (it's gated behind "bombPlantedElsewhere", negated) - a bare
        // ForbidElsewhereRule here would never actually exercise Fix 1's unwrap() path,
        // since a bare-rule instanceof check already matches with or without unwrap().
        Role anchor = new Role("Anchor", List.of(
                new ConditionalRule(new BombPlantedElsewhere().negate(),
                        new ForbidElsewhereRule("Hold", DispositionAxis.AGGRESSION, false)),
                new PreferZoneRule("Hold", 0.3)));
        RoleAssignment anchorAssignment = new RoleAssignment(anchor, Optional.of(new ZoneId("A_SITE")));
        var tactical = new TacticalAi(map, List.of(ct), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(ct.id(), anchorAssignment), Map.of(ct.id(), new ZoneId("MID")), Map.of());

        // If InjectZoneCandidateRule("Hold") were missing (Anchor's catalog entry never
        // needed one, since it only ever held a site), a rebind to MID with no inject
        // would leave MID never offered at all. This proves the merge added it.
        boolean sawMid = false;
        boolean sawWrongSidePushAtMid = false;
        boolean sawDisobedienceToASite = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(ct);
            List<ZoneId> holdZones = candidates.stream()
                    .filter(Hold.class::isInstance).map(c -> ((Hold) c).zone()).toList();
            if (holdZones.contains(new ZoneId("MID"))) sawMid = true;
            // Real, observable disobedience: a forbidden site Hold surviving the
            // AGGRESSION-governed roll (pull=1.0). Only reachable if dedup kept the
            // single AGGRESSION rule as-is - a duplicate INDEPENDENCE-governed rule
            // (pull=0) would gate this candidate behind a second, always-failing draw.
            if (holdZones.contains(new ZoneId("A_SITE")) || holdZones.contains(new ZoneId("B_SITE"))) {
                sawDisobedienceToASite = true;
            }
            // A CT-side player must only ever get Hold mechanic rules injected, never
            // Push (candidatesFor() never generates Push for a CT-side player at all) -
            // regression guard for the wrong-side mechanic-rule injection bug found in
            // task-1 review.
            if (candidates.stream().anyMatch(c -> c instanceof Push p && p.zone().equals(new ZoneId("MID")))) {
                sawWrongSidePushAtMid = true;
            }
        }
        assertTrue(sawMid, "Anchor's own rules had no InjectZoneCandidateRule for a non-site zone; the merge must add one");
        assertFalse(sawWrongSidePushAtMid,
                "a CT-side player must never get a Push candidate injected for their gameplan objective");
        assertTrue(sawDisobedienceToASite,
                "a forbidden site Hold must survive at least once in 200 trials under pull=1.0 - if it never does, "
                        + "dedup is adding a second, always-compliant duplicate rule instead of rebinding the "
                        + "Anchor's own conditional ForbidElsewhereRule");
    }

    @Test
    void aPlayerWithNoF6RoleGetsASyntheticGameplanCallRole() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), new Rng(1L),
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        boolean sawMid = false;
        boolean sawWrongSideHoldAtMid = false;
        for (int i = 0; i < 200; i++) {
            List<TacticalAction> candidates = tactical.candidatesForTesting(t);
            List<ZoneId> pushZones = candidates.stream()
                    .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
            if (pushZones.contains(new ZoneId("MID"))) sawMid = true;
            // A T-side player must only ever get Push mechanic rules injected, never
            // Hold (candidatesFor() never generates Hold for a T-side player at all) -
            // regression guard for the wrong-side mechanic-rule injection bug found in
            // task-1 review.
            if (candidates.stream().anyMatch(c -> c instanceof Hold h && h.zone().equals(new ZoneId("MID")))) {
                sawWrongSideHoldAtMid = true;
            }
        }
        assertTrue(sawMid, "a gameplan-bound player with no F6 role must still get the objective injected as a candidate");
        assertFalse(sawWrongSideHoldAtMid,
                "a T-side player must never get a Hold candidate injected for their gameplan objective");
    }

    @Test
    void anUnboundPlayerStillGetsBothHardcodedSites() {
        GridMap map = arena01();
        Player t = player(map, 1, Side.T, new ZoneId("T_SPAWN"));
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        List<ZoneId> pushZones = candidates.stream()
                .filter(Push.class::isInstance).map(c -> ((Push) c).zone()).toList();
        assertEquals(List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")), pushZones);
    }

    @Test
    void aBoundPlayerStoppedAtTheirNonSiteObjectiveZoneIsEligibleToReposition() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng,
                Map.of(), Map.of(t.id(), new ZoneId("MID")), Map.of());

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertTrue(candidates.stream().anyMatch(Reposition.class::isInstance),
                "a player stopped at their own non-site gameplan objective must be eligible to reposition");
    }

    @Test
    void anUnboundPlayerStoppedInMidIsNotEligibleToRepositionThere() {
        GridMap map = arena01();
        var midCells = map.walkableCellsInZone(new ZoneId("MID"));
        Mover mover = new Mover(map, map.cellCenter(midCells.getFirst()), 200);
        Player t = new Player(new PlayerId(1), Side.T, mover, Attributes.AVERAGE);
        Rng rng = new Rng(1L);
        var tactical = new TacticalAi(map, List.of(t), new ZoneId("A_SITE"), new ZoneId("B_SITE"), weights(), rng);

        List<TacticalAction> candidates = tactical.candidatesForTesting(t);

        assertFalse(candidates.stream().anyMatch(Reposition.class::isInstance),
                "an unbound player standing in MID (not a site) must not be eligible to reposition there");
    }
}
