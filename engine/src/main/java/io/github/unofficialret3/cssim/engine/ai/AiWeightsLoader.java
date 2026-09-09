package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads F2's version-one AI-weights JSON without external libraries, mirroring
 * {@code WeaponCatalogLoader}'s exact schema conventions and rigor (unknown fields
 * rejected to catch misspellings) for a new kind of versioned content.
 */
public final class AiWeightsLoader {
    private AiWeightsLoader() {
    }

    /**
     * Loads a UTF-8 weights table from an explicit path.
     *
     * @param path JSON data file
     * @return validated immutable weights
     * @throws NullPointerException if path is null
     * @throws UncheckedIOException if the file cannot be read
     * @throws IllegalArgumentException if the JSON or weights schema is invalid
     */
    public static AiWeights load(Path path) {
        try {
            return load(Files.readString(path));
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read AI weights file: " + path, error);
        }
    }

    /**
     * Decodes a table. Optional top-level metadata is annotation only and is ignored by
     * simulation; unknown fields, unknown action names, and unknown consideration names
     * under a known action are all rejected.
     *
     * @param json complete JSON document with schemaVersion, revision and weights
     * @return validated immutable weights
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for malformed JSON, unsupported versions, or
     *                                  unknown/invalid fields
     */
    public static AiWeights load(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), "root");
        fields(root, List.of("schemaVersion", "revision", "metadata", "weights"));
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("unsupported AI weights schemaVersion; expected 1");
        }
        if (root.containsKey("metadata")) {
            object(root.get("metadata"), "metadata");
        }
        Map<?, ?> weightsByAction = object(root.get("weights"), "weights");
        Set<String> knownActions = ConsiderationRegistry.actionNames();
        Map<String, Map<String, Double>> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> actionEntry : weightsByAction.entrySet()) {
            String actionName = (String) actionEntry.getKey();
            if (!knownActions.contains(actionName)) {
                throw new IllegalArgumentException("unknown action in weights: " + actionName);
            }
            Set<String> knownConsiderations = ConsiderationRegistry.considerationsFor(actionName).stream()
                    .map(Consideration::name).collect(java.util.stream.Collectors.toUnmodifiableSet());
            Map<?, ?> considerationWeights = object(actionEntry.getValue(), "weights." + actionName);
            Map<String, Double> parsed = new LinkedHashMap<>();
            for (Map.Entry<?, ?> considerationEntry : considerationWeights.entrySet()) {
                String considerationName = (String) considerationEntry.getKey();
                if (!knownConsiderations.contains(considerationName)) {
                    throw new IllegalArgumentException(
                            "unknown consideration \"" + considerationName + "\" for action " + actionName);
                }
                parsed.put(considerationName, number(considerationWeights, considerationName));
            }
            result.put(actionName, parsed);
        }
        return new AiWeights(string(root, "revision"), result);
    }

    private static Map<?, ?> object(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) throw new IllegalArgumentException(field + " must be an object");
        return map;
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
