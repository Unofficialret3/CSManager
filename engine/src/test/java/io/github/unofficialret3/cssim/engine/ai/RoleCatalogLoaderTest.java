package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Integration and rejection checks for roadmap F6's role catalog JSON. */
class RoleCatalogLoaderTest {

    @Test
    void loadsTheRealCatalogsAnchorRole() {
        Path path = Path.of(System.getProperty("cssim.dataDir"), "roles.json");
        RoleCatalog catalog = RoleCatalogLoader.load(path);
        assertEquals("f6-skeleton-v1", catalog.revision());
        Role anchor = catalog.require("Anchor");
        assertEquals(2, anchor.rules().size());
        assertInstanceOf(ForbidElsewhereRule.class, anchor.rules().get(0));
        ForbidElsewhereRule forbid = (ForbidElsewhereRule) anchor.rules().get(0);
        assertEquals("Hold", forbid.actionName());
        assertEquals(DispositionAxis.AGGRESSION, forbid.governedBy());
        assertInstanceOf(PreferZoneRule.class, anchor.rules().get(1));
        PreferZoneRule prefer = (PreferZoneRule) anchor.rules().get(1);
        assertEquals("Hold", prefer.actionName());
        assertEquals(0.3, prefer.maxBonus());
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
