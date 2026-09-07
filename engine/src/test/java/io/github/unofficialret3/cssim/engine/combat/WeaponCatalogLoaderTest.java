package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Integration and rejection checks for C2 data, restricted to test scope. */
class WeaponCatalogLoaderTest {
    private static final String ROW = """
            {"id":"ak_47","name":"AK-47","category":"RIFLE","purchaseSides":["T"],
             "price":2700,"baseDamage":36,"armorPenetration":0.775,"rangeModifier":0.98,
             "headshotMultiplier":4,"roundsPerMinute":600}
            """;
    private static final String JSON = "{\"schemaVersion\":1,\"revision\":\"test-v1\",\"weapons\":[" + ROW + "]}";

    /** Checks source snapshot coverage and the values most vulnerable to unit/HS mistakes. */
    @Test
    void loadsRealCatalogInSourceOrderWithDistinctHeadshotAndRangeData() {
        Path path = Path.of(System.getProperty("cssim.dataDir"), "weapons.json");
        var catalog = WeaponCatalogLoader.load(path);
        assertEquals(catalog, WeaponCatalogLoader.load(path));
        assertEquals("cs2-community-2026-07-20-v1", catalog.revision());
        assertEquals(28, catalog.weapons().size());
        assertEquals("glock_18", catalog.weapons().getFirst().id());
        assertEquals("scar_20", catalog.weapons().getLast().id());
        assertEquals(10, count(catalog, WeaponCategory.PISTOL));
        assertEquals(7, count(catalog, WeaponCategory.SMG));
        assertEquals(7, count(catalog, WeaponCategory.RIFLE));
        assertEquals(4, count(catalog, WeaponCategory.SNIPER));
        var ak = catalog.require("ak_47");
        assertEquals(36, ak.baseDamage());
        assertEquals(0.775, ak.armorPenetration());
        assertEquals(0.98, ak.rangeModifier());
        assertEquals(List.of(Side.T), ak.purchaseSides());
        assertEquals(2700, ak.price());
        assertEquals(600, ak.roundsPerMinute());
        assertEquals(3.475, catalog.require("m4a1_s").headshotMultiplier());
        assertEquals(3.9, catalog.require("desert_eagle").headshotMultiplier());
        assertEquals(0.94, catalog.require("m4a1_s").rangeModifier());
        assertEquals(4, catalog.require("m4a4").headshotMultiplier());
        assertEquals(List.of(Side.CT), catalog.require("m4a4").purchaseSides());
        assertEquals(115, catalog.require("awp").baseDamage());
        assertEquals(0.99, catalog.require("awp").rangeModifier());
        assertEquals(List.of(Side.T, Side.CT), catalog.require("awp").purchaseSides());
        assertEquals(1, catalog.require("sg_553").armorPenetration());
        assertEquals(400, catalog.require("glock_18").roundsPerMinute());
        assertEquals(120, catalog.require("r8_revolver").roundsPerMinute());
    }

    /** External mutation must not alter a definition or the table after setup. */
    @Test
    void defensivelyCopiesDataAndFailsForUnknownIds() {
        var sides = new ArrayList<>(List.of(Side.T));
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, sides,
                100, 30, .7, .9, 4, 600);
        sides.clear();
        var weapons = new ArrayList<>(List.of(weapon));
        var catalog = new WeaponCatalog("v1", weapons);
        weapons.clear();
        assertEquals(1, catalog.weapons().size());
        assertEquals(List.of(Side.T), weapon.purchaseSides());
        assertThrows(UnsupportedOperationException.class, () -> catalog.weapons().clear());
        assertThrows(UnsupportedOperationException.class, () -> weapon.purchaseSides().clear());
        assertThrows(IllegalArgumentException.class, () -> catalog.require("typo"));
        assertThrows(NullPointerException.class, () -> catalog.require(null));
    }

    /** Wrong versions, missing fields and misspellings cannot silently become defaults. */
    @Test
    void rejectsInvalidSchemaAndDuplicateIds() {
        for (String bad : List.of(
                JSON.replace("\"schemaVersion\":1", "\"schemaVersion\":2"),
                JSON.replace("\"schemaVersion\":1", "\"schemaVersion\":1.5"),
                JSON.replace("\"revision\":\"test-v1\"", "\"revision\":\" \""),
                JSON.replace("\"price\":2700,", ""),
                JSON.replace("\"price\"", "\"prize\""),
                JSON.replace("\"RIFLE\"", "\"TYPO\""),
                JSON.replace("[\"T\"]", "[\"T\",\"T\"]"),
                JSON.replace("[\"T\"]", "[\"BOTH\"]"),
                JSON.replace("[\"T\"]", "[null]"),
                JSON.replace("[\"T\"]", "[]"),
                JSON.replace(ROW, ROW + "," + ROW),
                JSON.replace(ROW, "null"),
                JSON.replace(ROW, ""),
                JSON.replace("\"id\":\"ak_47\"", "\"id\":\"AK 47\""),
                JSON.replace("\"name\":\"AK-47\"", "\"name\":null"))) {
            assertThrows(IllegalArgumentException.class, () -> WeaponCatalogLoader.load(bad), bad);
        }
    }

    /** Numeric parsing must not truncate prices or confuse percentages with fractions. */
    @Test
    void rejectsOutOfRangeAndWrongTypeNumbers() {
        for (String replacement : List.of("-1", "1.5", "2147483648", "\"2700\"", "null", "1e999")) {
            assertThrows(IllegalArgumentException.class,
                    () -> WeaponCatalogLoader.load(JSON.replace("\"price\":2700", "\"price\":" + replacement)));
        }
        for (String field : List.of("baseDamage", "headshotMultiplier", "roundsPerMinute")) {
            assertThrows(IllegalArgumentException.class,
                    () -> WeaponCatalogLoader.load(JSON.replaceAll("\"" + field + "\":[0-9.]+", "\"" + field + "\":0")));
        }
        assertThrows(IllegalArgumentException.class,
                () -> WeaponCatalogLoader.load(JSON.replace("0.775", "77.5")));
        assertThrows(IllegalArgumentException.class,
                () -> WeaponCatalogLoader.load(JSON.replace("0.98", "1.1")));
        assertThrows(IllegalArgumentException.class,
                () -> WeaponCatalogLoader.load(JSON.replace("0.98", "0")));
        assertThrows(IllegalArgumentException.class, () -> new WeaponDefinition("bad", "Bad",
                WeaponCategory.PISTOL, List.of(Side.T), 0, Double.NaN, .5, .9, 4, 400));
        assertThrows(IllegalArgumentException.class, () -> new WeaponDefinition("bad", "Bad",
                WeaponCategory.PISTOL, List.of(Side.T), 0, 30, .5, .9, 4, Double.POSITIVE_INFINITY));
    }

    /** Explicit path failures surface as I/O errors instead of empty catalogs. */
    @Test
    void reportsMissingFiles(@TempDir Path directory) {
        assertThrows(UncheckedIOException.class, () -> WeaponCatalogLoader.load(directory.resolve("missing.json")));
    }

    /** Source annotations cannot change the gameplay projection or iteration order. */
    @Test
    void acceptsAnnotationMetadataAndKeepsWeaponOrder() {
        String second = ROW.replace("ak_47", "second");
        String json = JSON.replace(ROW, ROW + "," + second);
        var catalog = WeaponCatalogLoader.load(json);
        assertEquals(List.of("ak_47", "second"), catalog.weapons().stream().map(WeaponDefinition::id).toList());
        assertEquals(catalog, WeaponCatalogLoader.load(json.replace("\"schemaVersion\":1",
                "\"metadata\":{\"note\":\"unverified\"},\"schemaVersion\":1")));
    }

    private static long count(WeaponCatalog catalog, WeaponCategory category) {
        return catalog.weapons().stream().filter(weapon -> weapon.category() == category).count();
    }
}
