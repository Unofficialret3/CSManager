package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.data.JsonParser;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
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

/** Strict typed projection of the frozen snapshot's "rating" section (J-08, roadmap J5
 * &#167;10.1): a transparent, versioned project rating — explicit weights and reference
 * values, never an invented or incompletely known formula labeled as a real HLTV-style
 * rating. Independently loaded from the same snapshot as {@link
 * io.github.unofficialret3.cssim.engine.economy.EconomyRules} and {@link VetoRules},
 * each validating only its own section (matches their shared precedent).
 */
public final class RatingRules {
    private final String id;
    private final double killWeight, damageWeight, survivalWeight;
    private final double killReference, damageReference, survivalReference;
    private final String contentHash;

    private RatingRules(String id, double killWeight, double damageWeight, double survivalWeight,
            double killReference, double damageReference, double survivalReference, String contentHash) {
        this.id = id; this.killWeight = killWeight; this.damageWeight = damageWeight; this.survivalWeight = survivalWeight;
        this.killReference = killReference; this.damageReference = damageReference; this.survivalReference = survivalReference;
        this.contentHash = contentHash;
    }

    /** Reads a snapshot from disk.
     * @param path UTF-8 JSON snapshot
     * @return validated rating rules
     * @throws IOException if reading fails
     * @throws NullPointerException if path is null
     * @throws IllegalArgumentException if fields are invalid
     */
    public static RatingRules load(Path path) throws IOException {
        return load(Files.readString(path));
    }

    /** Decodes and validates the rating section.
     * @param json complete rules snapshot
     * @return immutable typed rating rules with an actual-content fingerprint
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for invalid fields or bounds
     */
    public static RatingRules load(String json) {
        Objects.requireNonNull(json);
        var root = fields(JsonParser.parse(json), "schemaVersion", "id", "status", "lifecycle", "economy",
                "equipment", "veto", "rating", "provenance");
        if (integer(root.get("schemaVersion")) != 1) throw bad("Unknown schema");
        for (String section : List.of("lifecycle", "economy", "equipment", "veto", "provenance")) object(root.get(section));
        var r = fields(root.get("rating"), "id", "killWeight", "damageWeight", "survivalWeight",
                "killReference", "damageReference", "survivalReference", "zeroRounds");
        String id = string(r.get("id"));
        if (id.isBlank()) throw bad("Empty rating ID");
        double killWeight = nonnegative(r.get("killWeight"));
        double damageWeight = nonnegative(r.get("damageWeight"));
        double survivalWeight = nonnegative(r.get("survivalWeight"));
        if (Math.abs(killWeight + damageWeight + survivalWeight - 1.0) > 1e-9) throw bad("Component weights must sum to 1");
        double killReference = positive(r.get("killReference"));
        double damageReference = positive(r.get("damageReference"));
        double survivalReference = positive(r.get("survivalReference"));
        expect(r, "zeroRounds", "UNAVAILABLE");
        String canonical = JsonWriter.write(canonical(root));
        return new RatingRules(id, killWeight, damageWeight, survivalWeight, killReference, damageReference, survivalReference, hash(canonical));
    }

    /** Returns the rating formula's revision label.
     * @return rating ID, e.g. {@code "project-rating-v1"}
     */
    public String id() { return id; }
    /** Returns the kill-per-round component weight.
     * @return nonnegative weight
     */
    public double killWeight() { return killWeight; }
    /** Returns the damage-per-round component weight.
     * @return nonnegative weight
     */
    public double damageWeight() { return damageWeight; }
    /** Returns the survival-rate component weight.
     * @return nonnegative weight
     */
    public double survivalWeight() { return survivalWeight; }
    /** Returns the kill-per-round value that scores exactly 1.0 on that component.
     * @return positive reference value
     */
    public double killReference() { return killReference; }
    /** Returns the average-damage-per-round value that scores exactly 1.0 on that component.
     * @return positive reference value
     */
    public double damageReference() { return damageReference; }
    /** Returns the survival-rate value that scores exactly 1.0 on that component.
     * @return positive reference value in (0, 1]
     */
    public double survivalReference() { return survivalReference; }
    /** Returns a hash of actual rating-section content.
     * @return SHA-256 hex fingerprint
     */
    public String contentHash() { return contentHash; }

    /** Computes the rating from already-aggregated per-scope numerators/denominators —
     * never from averaged per-round percentages (roadmap J5 &#167;10.1: "Never average map
     * percentages to get a series rate; aggregate numerators and denominators").
     * @param enemyKills total enemy kills across {@code roundsPlayed}
     * @param enemyDamage total enemy health damage across {@code roundsPlayed}
     * @param survivedRounds rounds this player survived to the terminal boundary
     * @param roundsPlayed total rounds actually played (completed, non-aborted only)
     * @return the rating, or empty for zero rounds played ({@code zeroRounds: UNAVAILABLE})
     * @throws IllegalArgumentException if any count is negative or survivedRounds exceeds roundsPlayed
     */
    public java.util.Optional<Double> rating(int enemyKills, double enemyDamage, int survivedRounds, int roundsPlayed) {
        if (enemyKills < 0 || enemyDamage < 0 || survivedRounds < 0 || roundsPlayed < 0 || survivedRounds > roundsPlayed)
            throw bad("Invalid rating inputs");
        if (roundsPlayed == 0) return java.util.Optional.empty();
        double kpr = (double) enemyKills / roundsPlayed;
        double adr = enemyDamage / roundsPlayed;
        double survivalRate = (double) survivedRounds / roundsPlayed;
        double value = killWeight * (kpr / killReference) + damageWeight * (adr / damageReference)
                + survivalWeight * (survivalRate / survivalReference);
        return java.util.Optional.of(value);
    }

    private static double nonnegative(Object value) {
        double d = number(value);
        if (d < 0) throw bad("Weight must be nonnegative");
        return d;
    }
    private static double positive(Object value) {
        double d = number(value);
        if (!(d > 0)) throw bad("Reference value must be positive");
        return d;
    }
    private static double number(Object value) {
        if (!(value instanceof Number n)) throw bad("Expected number");
        double d = n.doubleValue();
        if (!Double.isFinite(d)) throw bad("Non-finite number");
        return d;
    }
    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> m) {
            var sorted = new TreeMap<String, Object>();
            m.forEach((k, v) -> sorted.put(string(k), canonical(v)));
            return sorted;
        }
        if (value instanceof List<?> list) return list.stream().map(RatingRules::canonical).toList();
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
