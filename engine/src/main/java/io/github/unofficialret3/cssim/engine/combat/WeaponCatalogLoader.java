package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads C2's version-one weapon JSON without external libraries or simulation side effects. */
public final class WeaponCatalogLoader {
    private WeaponCatalogLoader() { }

    /**
     * Loads a UTF-8 weapon table from an explicit path.
     * @param path JSON data file
     * @return validated immutable catalog in file order
     * @throws NullPointerException if path is null
     * @throws UncheckedIOException if the file cannot be read
     * @throws IllegalArgumentException if the JSON or weapon schema is invalid
     */
    public static WeaponCatalog load(Path path) {
        try {
            return load(Files.readString(path));
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read weapon file: " + path, error);
        }
    }

    /**
     * Decodes a table. Optional top-level metadata is annotation only and is ignored
     * by simulation; unknown gameplay fields are rejected to catch misspellings.
     * @param json complete JSON document with schemaVersion, revision and weapons
     * @return validated immutable catalog in source order
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for malformed JSON, unsupported versions, missing,
     *                                  unknown or invalid gameplay fields, or duplicate IDs
     */
    public static WeaponCatalog load(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), "root");
        fields(root, List.of("schemaVersion", "revision", "metadata", "weapons"));
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("unsupported weapon schemaVersion; expected 1");
        }
        if (root.containsKey("metadata")) object(root.get("metadata"), "metadata");
        List<?> entries = array(root.get("weapons"), "weapons");
        List<WeaponDefinition> weapons = new ArrayList<>();
        for (int index = 0; index < entries.size(); index++) {
            try {
                Map<?, ?> row = object(entries.get(index), "weapon");
                fields(row, List.of("id", "name", "category", "purchaseSides", "price", "baseDamage",
                        "armorPenetration", "rangeModifier", "headshotMultiplier", "roundsPerMinute"));
                List<Side> sides = new ArrayList<>();
                for (Object side : array(row.get("purchaseSides"), "purchaseSides")) {
                    if (!(side instanceof String text)) {
                        throw new IllegalArgumentException("purchaseSides entries must be strings");
                    }
                    sides.add(Side.valueOf(text));
                }
                weapons.add(new WeaponDefinition(string(row, "id"), string(row, "name"),
                        WeaponCategory.valueOf(string(row, "category")), sides, integer(row, "price"),
                        number(row, "baseDamage"), number(row, "armorPenetration"), number(row, "rangeModifier"),
                        number(row, "headshotMultiplier"), number(row, "roundsPerMinute")));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("weapons[" + index + "]: " + error.getMessage(), error);
            }
        }
        return new WeaponCatalog(string(root, "revision"), weapons);
    }

    private static Map<?, ?> object(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException(field + " must be an object");
        return map;
    }

    private static List<?> array(Object value, String field) {
        if (!(value instanceof List<?> list)) throw new IllegalArgumentException(field + " must be an array");
        return list;
    }

    private static void fields(Map<?, ?> map, List<String> allowed) {
        for (Object key : map.keySet()) {
            if (!allowed.contains(key)) throw new IllegalArgumentException("unknown field: " + key);
        }
    }

    private static String string(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof String text)) throw new IllegalArgumentException(field + " must be a string");
        return text;
    }

    private static double number(Map<?, ?> map, String field) {
        if (!(map.get(field) instanceof Double value) || !Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be a finite number");
        }
        return value;
    }

    private static int integer(Map<?, ?> map, String field) {
        double value = number(map, field);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE || value != StrictMath.rint(value)) {
            throw new IllegalArgumentException(field + " must be a 32-bit integer");
        }
        return (int) value;
    }
}
