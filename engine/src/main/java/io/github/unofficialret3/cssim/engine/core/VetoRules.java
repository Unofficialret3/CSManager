package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.MapId;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Strict typed projection of the frozen snapshot's "veto" section (J-07, roadmap J4
 * &#167;9): pool size and the BO1/BO3/BO5 scripts. Independently loaded from the same
 * snapshot file as {@link io.github.unofficialret3.cssim.engine.economy.EconomyRules},
 * mirroring its own note that other sections are validated by their future consumer —
 * this is that consumer for "veto". No parsing operation consumes RNG or mutates state.
 */
public final class VetoRules {
    /** Which declared actor chooses the unpicked remaining map's starting side — a
     * transparent simulator convention (roadmap J4 &#167;9), never a tournament-rule claim. */
    public enum Actor {
        /** {@link FullMatchSetup#teamA()}. */ A,
        /** {@link FullMatchSetup#teamB()}. */ B
    }

    private final String revision;
    private final int poolSize;
    private final List<VetoAction> bo1;
    private final List<VetoAction> bo3;
    private final List<VetoAction> bo5;
    private final Actor remainingMapSideChooser;
    private final String contentHash;

    private VetoRules(String revision, int poolSize, List<VetoAction> bo1, List<VetoAction> bo3,
            List<VetoAction> bo5, Actor remainingMapSideChooser, String contentHash) {
        this.revision = revision; this.poolSize = poolSize;
        this.bo1 = List.copyOf(bo1); this.bo3 = List.copyOf(bo3); this.bo5 = List.copyOf(bo5);
        this.remainingMapSideChooser = remainingMapSideChooser; this.contentHash = contentHash;
    }

    /** Reads a snapshot from disk.
     * @param path UTF-8 JSON snapshot
     * @return validated veto rules
     * @throws IOException if reading fails
     * @throws NullPointerException if path is null
     * @throws IllegalArgumentException if fields or scripts are invalid
     */
    public static VetoRules load(Path path) throws IOException {
        return load(Files.readString(path));
    }

    /** Decodes and validates the veto section and every script's legality.
     * @param json complete rules snapshot
     * @return immutable typed veto rules with an actual-content fingerprint
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for invalid fields, bounds or illegal scripts
     */
    public static VetoRules load(String json) {
        Objects.requireNonNull(json);
        // Same snapshot file as EconomyRules, which owns the full top-level field list;
        // every section besides "veto" is retained for the content hash and structurally
        // checked, but validated by its own consumer (matches EconomyRules's own note).
        var root = fields(JsonParser.parse(json), "schemaVersion", "id", "status", "lifecycle", "economy", "equipment", "veto", "rating", "provenance");
        if (integer(root.get("schemaVersion")) != 1) throw bad("Unknown schema");
        String id = string(root.get("id"));
        if (id.isBlank()) throw bad("Empty rules ID");
        string(root.get("status"));
        for (String section : List.of("lifecycle", "economy", "equipment", "rating", "provenance")) object(root.get(section));
        var v = fields(root.get("veto"), "poolSize", "BO1", "BO3", "BO5", "pickedMapSideChooser", "remainingMapSideChooser");
        int poolSize = integer(v.get("poolSize"));
        if (poolSize < 1) throw bad("Invalid pool size");
        var bo1 = script(v.get("BO1"), poolSize, 1);
        var bo3 = script(v.get("BO3"), poolSize, 3);
        var bo5 = script(v.get("BO5"), poolSize, 5);
        expect(v, "pickedMapSideChooser", "NON_PICKER");
        Actor chooser = Actor.valueOf(string(v.get("remainingMapSideChooser")));
        String canonical = JsonWriter.write(canonical(root));
        return new VetoRules(id, poolSize, bo1, bo3, bo5, chooser, hash(canonical));
    }

    /** Decodes and validates one format's script: exactly one action per team per ban/
     * pick pair, ending in {@link VetoAction#REMAINING}, consuming exactly {@code
     * poolSize} maps total (one per explicit action plus the automatic remaining one),
     * and leaving exactly {@code bestOf} maps actually played (picks plus remaining). */
    private static List<VetoAction> script(Object value, int poolSize, int bestOf) {
        var actions = list(value).stream().map(v2 -> VetoAction.valueOf(string(v2))).toList();
        if (actions.isEmpty() || actions.get(actions.size() - 1) != VetoAction.REMAINING)
            throw bad("Script must end with REMAINING");
        if (actions.stream().filter(a -> a == VetoAction.REMAINING).count() != 1)
            throw bad("Script must contain exactly one REMAINING");
        int explicit = actions.size() - 1;
        if (explicit != poolSize - 1) throw bad("Script must consume exactly poolSize-1 explicit actions");
        long picks = actions.stream().filter(a -> a == VetoAction.A_PICK || a == VetoAction.B_PICK).count();
        if (picks + 1 != bestOf) throw bad("Script's picks plus REMAINING must equal bestOf");
        return actions;
    }

    /** Returns the revision label, not a content-integrity substitute.
     * @return rules revision
     */
    public String revision() { return revision; }
    /** Returns the frozen map-pool size every veto script assumes.
     * @return positive pool size
     */
    public int poolSize() { return poolSize; }
    /** Returns which declared actor chooses the remaining map's starting side.
     * @return the deterministic simulator convention, not a tournament-rule claim
     */
    public Actor remainingMapSideChooser() { return remainingMapSideChooser; }
    /** Resolves the validated script for a series format.
     * @param bestOf 1, 3 or 5
     * @return immutable ordered script
     * @throws IllegalArgumentException if bestOf is unsupported
     */
    public List<VetoAction> script(int bestOf) {
        return switch (bestOf) { case 1 -> bo1; case 3 -> bo3; case 5 -> bo5; default -> throw bad("Unsupported bestOf: " + bestOf); };
    }
    /** Returns a hash of actual veto-section content.
     * @return SHA-256 hex fingerprint
     */
    public String contentHash() { return contentHash; }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> m) {
            var sorted = new TreeMap<String, Object>();
            m.forEach((k, v) -> sorted.put(string(k), canonical(v)));
            return sorted;
        }
        if (value instanceof List<?> list) return list.stream().map(VetoRules::canonical).toList();
        return value;
    }
    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static Map<?, ?> object(Object value) { if (!(value instanceof Map<?, ?> map)) throw bad("Expected object"); return map; }
    private static Map<?, ?> fields(Object value, String... keys) {
        var m = object(value);
        if (m.size() != keys.length) throw bad("Unexpected fields");
        for (String k : keys) if (!m.containsKey(k)) throw bad("Missing " + k);
        return m;
    }
    private static List<?> list(Object value) { if (!(value instanceof List<?> l)) throw bad("Expected array"); return l; }
    private static String string(Object value) { if (!(value instanceof String s)) throw bad("Expected string"); return s; }
    private static int integer(Object value) {
        if (!(value instanceof Number n)) throw bad("Expected integer");
        double d = n.doubleValue();
        if (!Double.isFinite(d) || d < 0 || d > Integer.MAX_VALUE || d != Math.rint(d)) throw bad("Invalid integer");
        return (int) d;
    }
    private static void expect(Map<?, ?> m, String key, Object value) { if (!value.equals(m.get(key))) throw bad("Unsupported policy: " + key); }
    private static IllegalArgumentException bad(String text) { return new IllegalArgumentException(text); }
}
