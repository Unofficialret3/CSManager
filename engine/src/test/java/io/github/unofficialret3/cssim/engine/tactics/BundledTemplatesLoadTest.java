package io.github.unofficialret3.cssim.engine.tactics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BundledTemplatesLoadTest {

    private static final Path TEMPLATES_DIR =
            Path.of(System.getProperty("cssim.dataDir", "../data"), "tactics", "templates");

    @ParameterizedTest
    @ValueSource(strings = {"t-push", "t-split", "t-default", "ct-heavy", "ct-heavy-mid", "ct-explore", "ct-retake"})
    void everyBundledTemplateLoads(String id) {
        GameplanTemplate template = TemplateJson.load(TEMPLATES_DIR.resolve(id + ".json"));
        assertEquals(id, template.id());
    }

    @Test
    void perSiteFlagsMatchTheTacticSetDecision() {
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("t-push.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("t-split.json")).perSite());
        assertFalse(TemplateJson.load(TEMPLATES_DIR.resolve("t-default.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-heavy.json")).perSite());
        assertFalse(TemplateJson.load(TEMPLATES_DIR.resolve("ct-heavy-mid.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-explore.json")).perSite());
        assertTrue(TemplateJson.load(TEMPLATES_DIR.resolve("ct-retake.json")).perSite());
    }
}
