package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Integration and rejection checks for roadmap F6's role catalog JSON. */
class RoleCatalogLoaderTest {

    private static RoleCatalog loadRealCatalog() {
        return RoleCatalogLoader.load(Path.of(System.getProperty("cssim.dataDir"), "roles.json"));
    }

    @Test
    void loadsTheRealCatalogsAnchorRoleWithItsForbidRuleConditionallyGated() {
        RoleCatalog catalog = loadRealCatalog();
        Role anchor = catalog.require("Anchor");
        assertInstanceOf(ConditionalRule.class, anchor.rules().get(0));
        ConditionalRule gated = (ConditionalRule) anchor.rules().get(0);
        assertInstanceOf(ForbidElsewhereRule.class, gated.rule());
        ForbidElsewhereRule forbid = (ForbidElsewhereRule) gated.rule();
        assertEquals("Hold", forbid.actionName());
        assertEquals(DispositionAxis.AGGRESSION, forbid.governedBy());
        assertFalse(forbid.invert(), "invert defaults to false when omitted");
        // gated.condition() is a negated BombPlantedElsewhere - RoundCondition#negate()
        // returns an opaque lambda, so the actual negation semantics are proven
        // behaviorally in ConditionalRuleTest instead of introspected here; this test's
        // job is the JSON parsing/wiring, not condition semantics.
        assertInstanceOf(PreferZoneRule.class, anchor.rules().get(1));
        PreferZoneRule prefer = (PreferZoneRule) anchor.rules().get(1);
        assertEquals("Hold", prefer.actionName());
        assertEquals(0.3, prefer.maxBonus());
        assertInstanceOf(PreferActionRule.class, anchor.rules().get(2));
        PreferActionRule discouragePeek = (PreferActionRule) anchor.rules().get(2);
        assertEquals("Peek", discouragePeek.actionName());
        assertEquals(-0.2, discouragePeek.maxBonus());
        // Roadmap H4: "uses utility to buy time when pressured" - PressureConsideration
        // supplies the situational judgment, this is just the role's own extra lean.
        assertEquals(4, anchor.rules().size());
        PreferActionRule preferThrowSmoke = (PreferActionRule) anchor.rules().get(3);
        assertEquals("ThrowSmoke", preferThrowSmoke.actionName());
        assertEquals(0.3, preferThrowSmoke.maxBonus());
    }

    @Test
    void loadsTheRealCatalogsEntryRole() {
        RoleCatalog catalog = loadRealCatalog();
        List<RoleRule> rules = catalog.require("Entry").rules();
        ConditionalRule entryGated = (ConditionalRule) rules.get(0);
        PreferZoneRule entry = (PreferZoneRule) entryGated.rule();
        assertEquals("Push", entry.actionName());
        assertEquals(new TeammatesNearby(1), entryGated.condition());
        // Roadmap H4: "uses utility fast for map control, because he's more likely to die".
        assertEquals(2, rules.size());
        PreferActionRule preferThrowFlash = (PreferActionRule) rules.get(1);
        assertEquals("ThrowFlash", preferThrowFlash.actionName());
        assertEquals(0.3, preferThrowFlash.maxBonus());
    }

    @Test
    void clearWasRemovedAndIsNoLongerInTheCatalog() {
        RoleCatalog catalog = loadRealCatalog();
        assertThrows(IllegalArgumentException.class, () -> catalog.require("Clear"),
                "removed by user decision (2026-09-10) - see DECISIONS.md 'F6 catalog: Clear removed, Lurker pass 1'");
    }

    @Test
    void loadsTheRealCatalogsLurkerRole() {
        RoleCatalog catalog = loadRealCatalog();
        Role lurker = catalog.require("Lurker");
        assertEquals(4, lurker.rules().size());
        PreferActionRule preferPeek = (PreferActionRule) lurker.rules().get(0);
        assertEquals("Peek", preferPeek.actionName());
        assertEquals(0.2, preferPeek.maxBonus());
        PreferActionRule discouragePush = (PreferActionRule) lurker.rules().get(1);
        assertEquals("Push", discouragePush.actionName());
        assertEquals(-0.15, discouragePush.maxBonus());
        // Roadmap H4: "don't throw utility when unknown" - forbidden unless a fight has
        // already given the lurker away (see AlreadyEngagedTest for the condition itself).
        ConditionalRule forbidSmoke = (ConditionalRule) lurker.rules().get(2);
        assertInstanceOf(ForbidRule.class, forbidSmoke.rule());
        assertEquals("ThrowSmoke", ((ForbidRule) forbidSmoke.rule()).actionName());
        ConditionalRule forbidFlash = (ConditionalRule) lurker.rules().get(3);
        assertInstanceOf(ForbidRule.class, forbidFlash.rule());
        assertEquals("ThrowFlash", ((ForbidRule) forbidFlash.rule()).actionName());
    }

    @Test
    void loadsTheRealCatalogsSupportRole() {
        RoleCatalog catalog = loadRealCatalog();
        List<RoleRule> rules = catalog.require("Support").rules();
        assertEquals(5, rules.size());
        PreferActionRule trade = (PreferActionRule) rules.get(0);
        assertEquals("Trade", trade.actionName());
        assertEquals(0.3, trade.maxBonus());
        PreferActionRule pickupBomb = (PreferActionRule) rules.get(1);
        assertEquals("PickupBomb", pickupBomb.actionName());
        assertEquals(0.2, pickupBomb.maxBonus());
        PreferActionRule discouragePush = (PreferActionRule) rules.get(2);
        assertEquals("Push", discouragePush.actionName());
        assertEquals(-0.15, discouragePush.maxBonus());
        // Roadmap H4: "offers utility for fights" - the Trade rule above only covers the
        // after-the-fact half of Support's job; this is the set-up-a-duel half.
        PreferActionRule preferThrowSmoke = (PreferActionRule) rules.get(3);
        assertEquals("ThrowSmoke", preferThrowSmoke.actionName());
        assertEquals(0.2, preferThrowSmoke.maxBonus());
        PreferActionRule preferThrowFlash = (PreferActionRule) rules.get(4);
        assertEquals("ThrowFlash", preferThrowFlash.actionName());
        assertEquals(0.2, preferThrowFlash.maxBonus());
    }

    @Test
    void loadsTheRealCatalogsRotationRole() {
        RoleCatalog catalog = loadRealCatalog();
        List<RoleRule> rules = catalog.require("Rotation").rules();
        assertEquals(1, rules.size());
        PreferBelievedEnemyZoneRule rule = (PreferBelievedEnemyZoneRule) rules.get(0);
        assertEquals("Hold", rule.actionName());
        assertEquals(0.4, rule.maxBonus());
    }

    @Test
    void loadsTheRealCatalogsMapControlRoleWithInjection() {
        RoleCatalog catalog = loadRealCatalog();
        List<RoleRule> rules = catalog.require("MapControl").rules();
        assertEquals(5, rules.size());
        InjectZoneCandidateRule inject = (InjectZoneCandidateRule) rules.get(0);
        assertEquals("Push", inject.actionName());
        ConditionalRule gated = (ConditionalRule) rules.get(1);
        assertInstanceOf(ForbidElsewhereRule.class, gated.rule());
        assertEquals("Push", ((ForbidElsewhereRule) gated.rule()).actionName());
        PreferZoneRule preferZone = (PreferZoneRule) rules.get(2);
        assertEquals("Push", preferZone.actionName());
        PreferActionRule preferPeek = (PreferActionRule) rules.get(3);
        assertEquals("Peek", preferPeek.actionName());
        assertEquals(0.2, preferPeek.maxBonus(), "opposite of Anchor's Peek discouragement");
        PreferActionRule preferFallback = (PreferActionRule) rules.get(4);
        assertEquals("Fallback", preferFallback.actionName());
        assertEquals(0.3, preferFallback.maxBonus());
    }

    @Test
    void loadsTheRealCatalogsAWPerRole() {
        RoleCatalog catalog = loadRealCatalog();
        List<RoleRule> rules = catalog.require("AWPer").rules();
        assertEquals(2, rules.size());
        PreferActionRule discourageReposition = (PreferActionRule) rules.get(0);
        assertEquals("Reposition", discourageReposition.actionName());
        assertEquals(-0.2, discourageReposition.maxBonus());
        PreferActionRule discouragePush = (PreferActionRule) rules.get(1);
        assertEquals("Push", discouragePush.actionName());
        assertEquals(-0.15, discouragePush.maxBonus());
    }

    @Test
    void loadsAConditionalRuleWithTeammatesNearby() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Gated":{"rules":[
                    {"type":"preferAction","action":"Trade","bonus":0.2,
                     "if":{"condition":"teammatesNearby","minCount":2}}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        ConditionalRule gated = (ConditionalRule) catalog.require("Gated").rules().get(0);
        assertEquals(new TeammatesNearby(2), gated.condition());
        assertInstanceOf(PreferActionRule.class, gated.rule());
    }

    @Test
    void loadsAConditionalRuleWithAlreadyEngaged() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Gated":{"rules":[
                    {"type":"forbid","action":"ThrowSmoke","axis":"UTILITY_FOCUS",
                     "if":{"condition":"alreadyEngaged","negate":true}}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        ConditionalRule gated = (ConditionalRule) catalog.require("Gated").rules().get(0);
        assertInstanceOf(ForbidRule.class, gated.rule());
        // negate:true was requested - with no simulator attached, plain AlreadyEngaged
        // reads false (see AlreadyEngagedTest), so the negated condition must read true.
        var map = GridMapLoader.load("""
                {"mapId":"x","cellSize":32,"width":1,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false}},
                "cells":["."],"zoneLegend":{".":null},"zones":["."]}
                """);
        Player p = new Player(new PlayerId(1), Side.T, new Mover(map, map.cellCenter(new GridPosition(0, 0)), 100.0), Attributes.AVERAGE);
        TacticalContext noSimulator = new TacticalContext(p, null, map, null, 0);
        assertTrue(gated.condition().holds(noSimulator, null));
    }

    @Test
    void rejectsUnknownCondition() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"preferAction","action":"Trade","bonus":0.2,
                     "if":{"condition":"notARealCondition"}}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownFieldInsideAnIfObject() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"preferAction","action":"Trade","bonus":0.2,
                     "if":{"condition":"bombPlantedElsewhere","typo":1}}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsNonBooleanNegate() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"preferAction","action":"Trade","bonus":0.2,
                     "if":{"condition":"bombPlantedElsewhere","negate":"yes"}}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void unknownRoleThrows() {
        Path path = Path.of(System.getProperty("cssim.dataDir"), "roles.json");
        RoleCatalog catalog = RoleCatalogLoader.load(path);
        assertThrows(IllegalArgumentException.class, () -> catalog.require("NoSuchRole"));
    }

    @Test
    void rejectsUnsupportedSchemaVersion() {
        String json = """
                {"schemaVersion":2,"revision":"x","roles":{}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownTopLevelField() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{},"extra":1}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownRuleType() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"notARealType","action":"Hold"}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownAction() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"forbidElsewhere","action":"NotAnAction","axis":"AGGRESSION"}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownAxis() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"forbidElsewhere","action":"Hold","axis":"NOT_AN_AXIS"}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsUnknownFieldInsideARule() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"forbidElsewhere","action":"Hold","axis":"AGGRESSION","typo":1}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void rejectsNonBooleanInvert() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"forbid","action":"Trade","axis":"INDEPENDENCE","invert":"yes"}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void loadsAPreferActionOnlyRoleWithoutError() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Simple":{"rules":[
                    {"type":"preferAction","action":"Trade","bonus":0.2}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        assertInstanceOf(PreferActionRule.class, catalog.require("Simple").rules().get(0));
    }

    @Test
    void loadsAForbidOnlyRoleWithoutError() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Simple":{"rules":[
                    {"type":"forbid","action":"Trade","axis":"INDEPENDENCE"}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        ForbidRule rule = (ForbidRule) catalog.require("Simple").rules().get(0);
        assertFalse(rule.invert());
    }

    @Test
    void loadsAPreferZoneOnlyRoleWithoutError() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Simple":{"rules":[
                    {"type":"preferZone","action":"Push","bonus":0.2}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        Role simple = catalog.require("Simple");
        assertEquals(1, simple.rules().size());
        assertInstanceOf(PreferZoneRule.class, simple.rules().get(0));
    }

    @Test
    void loadsAnInjectZoneCandidateOnlyRoleWithoutError() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Simple":{"rules":[
                    {"type":"injectZoneCandidate","action":"Hold"}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        InjectZoneCandidateRule rule = (InjectZoneCandidateRule) catalog.require("Simple").rules().get(0);
        assertEquals("Hold", rule.actionName());
    }

    @Test
    void rejectsUnknownFieldInsideAnInjectZoneCandidateRule() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Bad":{"rules":[
                    {"type":"injectZoneCandidate","action":"Hold","typo":1}
                ]}}}
                """;
        assertThrows(IllegalArgumentException.class, () -> RoleCatalogLoader.load(json));
    }

    @Test
    void loadsAConditionallyGatedPreferBelievedEnemyZoneRule() {
        String json = """
                {"schemaVersion":1,"revision":"x","roles":{"Gated":{"rules":[
                    {"type":"preferBelievedEnemyZone","action":"Hold","bonus":0.3,
                     "if":{"condition":"teammatesNearby","minCount":1}}
                ]}}}
                """;
        RoleCatalog catalog = RoleCatalogLoader.load(json);
        ConditionalRule gated = (ConditionalRule) catalog.require("Gated").rules().get(0);
        assertInstanceOf(PreferBelievedEnemyZoneRule.class, gated.rule());
        assertEquals(new TeammatesNearby(1), gated.condition());
    }
}
