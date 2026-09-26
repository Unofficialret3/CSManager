package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.data.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Loads {@link MidRoundWeights} from bundled or external JSON, mirroring the
 *  hand-rolled codec convention {@code TacticsJson}/{@code GameplanLoader} already use. */
public final class MidRoundWeightsLoader {

    private MidRoundWeightsLoader() {
    }

    /** Loads the bundled default weights from {@code data/ai/igl-caller-weights.json}. */
    public static MidRoundWeights loadBundled() {
        try (InputStream stream = MidRoundWeightsLoader.class.getResourceAsStream("/ai/igl-caller-weights.json")) {
            if (stream == null) throw new IllegalStateException("Missing bundled resource: /ai/igl-caller-weights.json");
            return decode(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Decodes weights from JSON text.
     *
     * @param json the JSON document
     * @return the decoded weights
     * @throws IllegalArgumentException for malformed content or an unsupported schema version
     */
    public static MidRoundWeights decode(String json) {
        Map<?, ?> root = object(JsonParser.parse(json));
        fields(root, "schemaVersion", "marginToCall", "keepCurrentBaseMagnitude", "minForcedCallTicks",
                "maxForcedCallTicks", "uncertaintyPenaltyMagnitude", "tagBonusMagnitude", "stickyBonusMagnitude",
                "noiseMagnitude");
        if (!Objects_equals(root.get("schemaVersion"), 1.0)) {
            throw new IllegalArgumentException("Unsupported igl-caller-weights schema");
        }
        return new MidRoundWeights(number(root, "marginToCall"), number(root, "keepCurrentBaseMagnitude"),
                (int) number(root, "minForcedCallTicks"), (int) number(root, "maxForcedCallTicks"),
                number(root, "uncertaintyPenaltyMagnitude"), number(root, "tagBonusMagnitude"),
                number(root, "stickyBonusMagnitude"), number(root, "noiseMagnitude"));
    }

    private static boolean Objects_equals(Object a, Object b) {
        return java.util.Objects.equals(a, b);
    }

    private static Map<?, ?> object(Object v) {
        if (!(v instanceof Map<?, ?> m)) throw new IllegalArgumentException("Expected object");
        return m;
    }

    private static double number(Map<?, ?> v, String key) {
        if (!(v.get(key) instanceof Number n) || !Double.isFinite(n.doubleValue())) {
            throw new IllegalArgumentException("Expected number: " + key);
        }
        return n.doubleValue();
    }

    private static void fields(Map<?, ?> v, String... keys) {
        for (var k : v.keySet()) {
            if (!List.of(keys).contains(k)) {
                throw new IllegalArgumentException("Unknown field: " + k);
            }
        }
    }
}
