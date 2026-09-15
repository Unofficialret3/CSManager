package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads roadmap F6's version-one role catalog JSON without external libraries,
 * mirroring {@link AiWeightsLoader}'s exact schema conventions and rigor (unknown
 * fields rejected to catch misspellings). New {@link RoleRule} <em>types</em> need a
 * new {@code case} here (rare); new <em>roles</em> need only a new JSON entry —
 * roadmap F-E's whole point. Any rule entry may carry an optional {@code "if"} object
 * (roadmap F6 catalog, bucket 2) naming a {@link RoundCondition} — {@code
 * "condition": "bombPlantedElsewhere"}, {@code "teammatesNearby"} (with a
 * {@code minCount}), or {@code "alreadyEngaged"} (roadmap H4), plus an optional
 * {@code "negate": true} — wrapping the rule in a {@link ConditionalRule} so it only
 * applies while that condition holds.
 */
public final class RoleCatalogLoader {
    private RoleCatalogLoader() {
    }

    /**
     * Loads a UTF-8 role catalog from an explicit path.
     *
     * @param path JSON data file
     * @return validated immutable catalog
     * @throws NullPointerException if path is null
     * @throws UncheckedIOException if the file cannot be read
     * @throws IllegalArgumentException if the JSON or role schema is invalid
     */
    public static RoleCatalog load(Path path) {
        try {
            return load(Files.readString(path));
        } catch (IOException error) {
            throw new UncheckedIOException("failed to read role catalog file: " + path, error);
        }
    }

    /**
     * Decodes a catalog. Optional top-level metadata is annotation only and is ignored
     * by simulation; unknown fields, unknown rule types, unknown action names, and
     * unknown axis names are all rejected.
     *
     * @param json complete JSON document with schemaVersion, revision and roles
     * @return validated immutable catalog
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for malformed JSON, unsupported versions, or
     *                                  unknown/invalid fields
     */
    public static RoleCatalog load(String json) {
        Map<?, ?> root = object(JsonParser.parse(json), "root");
        fields(root, List.of("schemaVersion", "revision", "metadata", "roles"));
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("unsupported role catalog schemaVersion; expected 1");
        }
        if (root.containsKey("metadata")) {
            object(root.get("metadata"), "metadata");
        }
        Map<?, ?> rolesByName = object(root.get("roles"), "roles");
        Map<String, Role> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> roleEntry : rolesByName.entrySet()) {
            String roleName = (String) roleEntry.getKey();
            result.put(roleName, parseRole(roleName, object(roleEntry.getValue(), "roles." + roleName)));
        }
        return new RoleCatalog(string(root, "revision"), result);
    }

    private static Role parseRole(String roleName, Map<?, ?> roleObject) {
        fields(roleObject, List.of("rules"));
        List<?> rulesArray = array(roleObject.get("rules"), "roles." + roleName + ".rules");
        List<RoleRule> rules = new ArrayList<>();
        for (Object ruleValue : rulesArray) {
            rules.add(parseRule(roleName, object(ruleValue, "roles." + roleName + ".rules[]")));
        }
        return new Role(roleName, rules);
    }

    /** Every rule case additionally allows an optional {@code "if"} field (roadmap F6
     *  catalog, bucket 2): wraps whatever base rule the {@code type} builds in a
     *  {@link ConditionalRule}, so any rule type - present or future - can be gated
     *  behind a {@link RoundCondition} without its own case needing to know about it. */
    private static RoleRule parseRule(String roleName, Map<?, ?> ruleObject) {
        String context = "roles." + roleName + ".rules[]";
        String type = string(ruleObject, "type");
        RoleRule base = switch (type) {
            case "forbidElsewhere" -> {
                fields(ruleObject, List.of("type", "action", "axis", "invert", "if"));
                yield new ForbidElsewhereRule(actionName(ruleObject, context), axis(ruleObject, context), invert(ruleObject));
            }
            case "preferZone" -> {
                fields(ruleObject, List.of("type", "action", "bonus", "if"));
                yield new PreferZoneRule(actionName(ruleObject, context), number(ruleObject, "bonus"));
            }
            case "forbid" -> {
                fields(ruleObject, List.of("type", "action", "axis", "invert", "if"));
                yield new ForbidRule(actionName(ruleObject, context), axis(ruleObject, context), invert(ruleObject));
            }
            case "preferAction" -> {
                fields(ruleObject, List.of("type", "action", "bonus", "if"));
                yield new PreferActionRule(actionName(ruleObject, context), number(ruleObject, "bonus"));
            }
            case "preferBelievedEnemyZone" -> {
                fields(ruleObject, List.of("type", "action", "bonus", "if"));
                yield new PreferBelievedEnemyZoneRule(actionName(ruleObject, context), number(ruleObject, "bonus"));
            }
            case "injectZoneCandidate" -> {
                fields(ruleObject, List.of("type", "action", "if"));
                yield new InjectZoneCandidateRule(actionName(ruleObject, context));
            }
            default -> throw new IllegalArgumentException(context + ": unknown rule type " + type);
        };
        if (!ruleObject.containsKey("if")) {
            return base;
        }
        return new ConditionalRule(parseCondition(object(ruleObject.get("if"), context + ".if"), context + ".if"), base);
    }

    private static RoundCondition parseCondition(Map<?, ?> ifObject, String context) {
        String conditionName = string(ifObject, "condition");
        RoundCondition condition = switch (conditionName) {
            case "bombPlantedElsewhere" -> {
                fields(ifObject, List.of("condition", "negate"));
                yield new BombPlantedElsewhere();
            }
            case "teammatesNearby" -> {
                fields(ifObject, List.of("condition", "minCount", "negate"));
                yield new TeammatesNearby(integer(ifObject, "minCount"));
            }
            case "alreadyEngaged" -> {
                fields(ifObject, List.of("condition", "negate"));
                yield new AlreadyEngaged();
            }
            default -> throw new IllegalArgumentException(context + ": unknown condition " + conditionName);
        };
        return negate(ifObject) ? condition.negate() : condition;
    }

    /** {@code negate} is optional and defaults to {@code false}, same convention as
     *  {@link #invert}. */
    private static boolean negate(Map<?, ?> ifObject) {
        if (!ifObject.containsKey("negate")) {
            return false;
        }
        if (!(ifObject.get("negate") instanceof Boolean value)) {
            throw new IllegalArgumentException("negate must be a boolean");
        }
        return value;
    }

    private static String actionName(Map<?, ?> ruleObject, String context) {
        String action = string(ruleObject, "action");
        if (!ConsiderationRegistry.actionNames().contains(action)) {
            throw new IllegalArgumentException(context + ": unknown action " + action);
        }
        return action;
    }

    private static DispositionAxis axis(Map<?, ?> ruleObject, String context) {
        String axisName = string(ruleObject, "axis");
        try {
            return DispositionAxis.valueOf(axisName);
        } catch (IllegalArgumentException notFound) {
            throw new IllegalArgumentException(context + ": unknown axis " + axisName);
        }
    }

    /** {@code invert} is optional and defaults to {@code false} - most forbid rules are
     *  tempted by the named axis's positive pole (see {@link ForbidElsewhereRule}'s doc
     *  for the one case, {@code Lurker}, that needs {@code true}). */
    private static boolean invert(Map<?, ?> ruleObject) {
        if (!ruleObject.containsKey("invert")) {
            return false;
        }
        if (!(ruleObject.get("invert") instanceof Boolean value)) {
            throw new IllegalArgumentException("invert must be a boolean");
        }
        return value;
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
