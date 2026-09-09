package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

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
        assertEquals(2, anchor.rules().size());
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
    }

    @Test
    void loadsTheRealCatalogsEntryAndClearRoles() {
        RoleCatalog catalog = loadRealCatalog();
        ConditionalRule entryGated = (ConditionalRule) catalog.require("Entry").rules().get(0);
        PreferZoneRule entry = (PreferZoneRule) entryGated.rule();
        assertEquals("Push", entry.actionName());
        assertEquals(new TeammatesNearby(1), entryGated.condition());
        PreferZoneRule clear = (PreferZoneRule) catalog.require("Clear").rules().get(0);
        assertEquals("Hold", clear.actionName());
    }

    @Test
    void loadsTheRealCatalogsLurkerRoleWithInvertTrue() {
        RoleCatalog catalog = loadRealCatalog();
        Role lurker = catalog.require("Lurker");
        assertEquals(2, lurker.rules().size());
        ForbidRule forbid = (ForbidRule) lurker.rules().get(0);
        assertEquals("Trade", forbid.actionName());
        assertEquals(DispositionAxis.INDEPENDENCE, forbid.governedBy());
        assertTrue(forbid.invert(), "Lurker's no-trade rule is tempted by low, not high, independence");
        PreferActionRule preferPeek = (PreferActionRule) lurker.rules().get(1);
        assertEquals("Peek", preferPeek.actionName());
    }

    @Test
    void loadsTheRealCatalogsSupportRole() {
        RoleCatalog catalog = loadRealCatalog();
        PreferActionRule support = (PreferActionRule) catalog.require("Support").rules().get(0);
        assertEquals("Trade", support.actionName());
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
}
