package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Loads gate 2's map-agnostic {@link GameplanTemplate} JSON (roadmap gate 2, §3.1),
 * mirroring {@code GameplanLoader}'s exact schema conventions (unknown fields
 * rejected). Unlike {@code GameplanLoader}, this performs no map-relative
 * validation — a template has no map yet; {@code TemplateInstantiator} (Task 15)
 * validates the *result* of resolving it against one.
 */
public final class TemplateJson {

    private TemplateJson() {
    }

    /**
     * Loads a UTF-8 template from an explicit path.
     *
     * @param path JSON data file
     * @return the decoded template
     * @throws NullPointerException     if {@code path} is null
     * @throws UncheckedIOException     if the file cannot be read
     * @throws IllegalArgumentException if the JSON or template schema is invalid
     */
    public static GameplanTemplate load(Path path) {
        try {
            return decode(JsonParser.parse(Files.readString(path)));
        } catch (IOException e) {
            throw new UncheckedIOException("failed to read template file: " + path, e);
        }
    }

    /**
     * Decodes a template from already-parsed JSON.
     *
     * @param value parsed JSON (from {@link JsonParser#parse})
     * @return the decoded template
     * @throws IllegalArgumentException for malformed content, an unsupported
     *                                  schema version, or an unknown field/enum value
     */
    public static GameplanTemplate decode(Object value) {
        Map<?, ?> root = object(value);
        fields(root, "schemaVersion", "id", "side", "perSite", "tags", "startPhaseId", "phases");
        if (integer(root, "schemaVersion") != 1) {
            throw new IllegalArgumentException("Unsupported template schemaVersion");
        }
        Side side = Side.valueOf(string(root, "side"));
        Set<TacticArchetype> tags = new LinkedHashSet<>();
        for (Object tag : list(root, "tags")) {
            tags.add(TacticArchetype.valueOf((String) tag));
        }
        List<TemplatePhase> phases = new ArrayList<>();
        for (Object rawPhase : list(root, "phases")) {
            phases.add(phase(object(rawPhase)));
        }
        return new GameplanTemplate(string(root, "id"), side, bool(root, "perSite"), tags, phases,
                string(root, "startPhaseId"));
    }

    private static TemplatePhase phase(Map<?, ?> value) {
        fields(value, "id", "slotGroups", "transitions");
        List<TemplateSlotGroup> groups = new ArrayList<>();
        for (Object raw : list(value, "slotGroups")) {
            groups.add(slotGroup(object(raw)));
        }
        List<TemplateTransition> transitions = new ArrayList<>();
        for (Object raw : list(value, "transitions")) {
            transitions.add(transition(object(raw)));
        }
        return new TemplatePhase(string(value, "id"), groups, transitions);
    }

    private static TemplateSlotGroup slotGroup(Map<?, ?> value) {
        fields(value, "size", "target", "utility");
        int size = integer(value, "size");
        TemplateZoneRef target = zoneRef(object(value.get("target")));
        Optional<TemplateUtility> utility = value.containsKey("utility")
                ? Optional.of(utility(object(value.get("utility")))) : Optional.empty();
        return new TemplateSlotGroup(size, target, utility);
    }

    private static TemplateUtility utility(Map<?, ?> value) {
        fields(value, "kind", "target");
        UtilityKind kind = UtilityKind.valueOf(string(value, "kind"));
        if (kind == UtilityKind.MOLOTOV) {
            throw new IllegalArgumentException("Molotov utility targets are not supported yet");
        }
        return new TemplateUtility(kind, zoneRef(object(value.get("target"))));
    }

    private static TemplateTransition transition(Map<?, ?> value) {
        fields(value, "target", "kind", "predicate");
        return new TemplateTransition(string(value, "target"), TransitionKind.valueOf(string(value, "kind")),
                templatePredicate(object(value.get("predicate")), 0));
    }

    /**
     * The site-independent predicate types decode straight through {@link
     * TacticsJson}'s existing switch, wrapped in {@link TemplatePredicate.Literal};
     * the zone-ref-bearing ones ({@code bombPlantedAt}, {@code enemyConfidence},
     * {@code resistance}) and their {@code all}/{@code any} combinators are
     * template-specific and decoded here instead.
     */
    private static TemplatePredicate templatePredicate(Map<?, ?> value, int depth) {
        if (depth > 4) {
            throw new IllegalArgumentException("Predicate nesting exceeds four levels");
        }
        String type = string(value, "type");
        return switch (type) {
            case "bombPlantedAt" -> {
                fields(value, "type", "zone");
                yield new TemplatePredicate.BombPlantedAt(zoneRef(object(value.get("zone"))));
            }
            case "enemyConfidence" -> {
                fields(value, "type", "zone", "threshold");
                yield new TemplatePredicate.EnemyConfidenceAtLeast(zoneRef(object(value.get("zone"))),
                        ((Number) value.get("threshold")).doubleValue());
            }
            case "resistance" -> {
                fields(value, "type", "zone", "alternatives", "level");
                yield new TemplatePredicate.ResistanceAtMost(zoneRef(object(value.get("zone"))),
                        list(value, "alternatives").stream().map(z -> zoneRef(object(z))).toList(),
                        ResistanceLevel.valueOf(string(value, "level")));
            }
            case "all", "any" -> {
                fields(value, "type", "children");
                var children = list(value, "children").stream()
                        .map(c -> templatePredicate(object(c), depth + 1)).toList();
                yield type.equals("all") ? new TemplatePredicate.AllOf(children) : new TemplatePredicate.AnyOf(children);
            }
            default -> new TemplatePredicate.Literal(TacticsJson.predicate(value, depth));
        };
    }

    private static TemplateZoneRef zoneRef(Map<?, ?> value) {
        String kind = string(value, "kind");
        return switch (kind) {
            case "site" -> { fields(value, "kind"); yield new TemplateZoneRef.Site(); }
            case "otherSite" -> { fields(value, "kind"); yield new TemplateZoneRef.OtherSite(); }
            case "entry" -> { fields(value, "kind", "index"); yield new TemplateZoneRef.Entry(integer(value, "index")); }
            case "staging" -> { fields(value, "kind", "entryIndex"); yield new TemplateZoneRef.Staging(integer(value, "entryIndex")); }
            case "ctApproach" -> { fields(value, "kind"); yield new TemplateZoneRef.CtApproach(); }
            case "controlPoint" -> { fields(value, "kind"); yield new TemplateZoneRef.ControlPoint(); }
            case "spawn" -> { fields(value, "kind", "side"); yield new TemplateZoneRef.Spawn(Side.valueOf(string(value, "side"))); }
            case "controlPointOrRotationMidpoint" -> { fields(value, "kind"); yield new TemplateZoneRef.ControlPointOrRotationMidpoint(); }
            case "literalZone" -> { fields(value, "kind", "zoneId"); yield new TemplateZoneRef.LiteralZone(string(value, "zoneId")); }
            case "opposingEntry" -> { fields(value, "kind", "index"); yield new TemplateZoneRef.OpposingEntry(integer(value, "index")); }
            default -> throw new IllegalArgumentException("Unknown zone ref kind: " + kind);
        };
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static List<?> list(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof List<?> l)) throw new IllegalArgumentException("Expected array: " + key);
        return l;
    }

    private static String string(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof String s)) throw new IllegalArgumentException("Expected string: " + key);
        return s;
    }

    private static boolean bool(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Boolean b)) throw new IllegalArgumentException("Expected boolean: " + key);
        return b;
    }

    private static int integer(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || n.doubleValue() != (int) n.doubleValue()) {
            throw new IllegalArgumentException("Expected integer: " + key);
        }
        return n.intValue();
    }

    private static void fields(Map<?, ?> v, String... keys) {
        for (var k : v.keySet()) {
            if (!List.of(keys).contains(k)) {
                throw new IllegalArgumentException("Unknown field: " + k);
            }
        }
    }
}
