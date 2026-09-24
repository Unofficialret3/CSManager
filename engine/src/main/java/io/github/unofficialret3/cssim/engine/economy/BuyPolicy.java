package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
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

/** Versioned, explicit buy-mode thresholds and package priorities for {@link BuyPlanner}
 * (J-05, roadmap J2 &#167;7). Mode selection, tiers and budgets are declared here so they
 * can be tuned or recalibrated without touching planner code; every value is an explicit
 * simulator design choice, not a fitted or verified professional buy policy.
 */
public final class BuyPolicy {
    private final String revision;
    private final double fullBuyMinPlayerFraction;
    private final double forceMinPlayerFraction;
    private final double saveMinPlayerFraction;
    private final double riskToleranceForceSpread;
    private final int ecoPerPlayerBudget;
    private final int ecoReserveTarget;
    private final List<WeaponCategory> weaponTierFullBuy;
    private final List<WeaponCategory> weaponTierForceBuy;
    private final int utilityFullSmoke;
    private final int utilityFullFlash;
    private final int utilityForceSmoke;
    private final int utilityForceFlash;
    private final boolean kitFullBuy;
    private final boolean kitForceBuy;
    private final boolean sniperGiftEnabled;
    private final String contentHash;

    /** Loader-only construction prevents bypassing field validation. */
    private BuyPolicy(String revision, double fullBuyMinPlayerFraction, double forceMinPlayerFraction,
            double saveMinPlayerFraction, double riskToleranceForceSpread, int ecoPerPlayerBudget, int ecoReserveTarget,
            List<WeaponCategory> weaponTierFullBuy, List<WeaponCategory> weaponTierForceBuy,
            int utilityFullSmoke, int utilityFullFlash, int utilityForceSmoke, int utilityForceFlash,
            boolean kitFullBuy, boolean kitForceBuy, boolean sniperGiftEnabled, String contentHash) {
        this.revision = revision;
        this.fullBuyMinPlayerFraction = fullBuyMinPlayerFraction;
        this.forceMinPlayerFraction = forceMinPlayerFraction;
        this.saveMinPlayerFraction = saveMinPlayerFraction;
        this.riskToleranceForceSpread = riskToleranceForceSpread;
        this.ecoPerPlayerBudget = ecoPerPlayerBudget;
        this.ecoReserveTarget = ecoReserveTarget;
        this.weaponTierFullBuy = List.copyOf(weaponTierFullBuy);
        this.weaponTierForceBuy = List.copyOf(weaponTierForceBuy);
        this.utilityFullSmoke = utilityFullSmoke;
        this.utilityFullFlash = utilityFullFlash;
        this.utilityForceSmoke = utilityForceSmoke;
        this.utilityForceFlash = utilityForceFlash;
        this.kitFullBuy = kitFullBuy;
        this.kitForceBuy = kitForceBuy;
        this.sniperGiftEnabled = sniperGiftEnabled;
        this.contentHash = contentHash;
    }

    /** Reads a policy snapshot from disk.
     * @param path UTF-8 JSON snapshot
     * @return validated policy
     * @throws IOException if reading fails
     * @throws NullPointerException if path is null
     * @throws IllegalArgumentException if fields or policy tokens are invalid
     */
    public static BuyPolicy load(Path path) throws IOException {
        return load(Files.readString(path));
    }

    /** Decodes and validates every buy-policy field.
     * @param json complete policy snapshot
     * @return immutable typed policy with an actual-content fingerprint
     * @throws NullPointerException if json is null
     * @throws IllegalArgumentException for invalid fields, bounds or unknown categories
     */
    public static BuyPolicy load(String json) {
        Objects.requireNonNull(json);
        var root = fields(JsonParser.parse(json), "schemaVersion", "id", "status", "provenance", "policy");
        if (integer(root.get("schemaVersion")) != 1) throw bad("Unknown schema");
        String id = string(root.get("id"));
        if (id.isBlank()) throw bad("Empty policy ID");
        string(root.get("status"));
        object(root.get("provenance"));
        var p = fields(root.get("policy"), "fullBuyMinPlayerFraction", "forceMinPlayerFraction", "saveMinPlayerFraction",
                "riskToleranceForceSpread", "ecoPerPlayerBudget", "ecoReserveTarget", "weaponTierFullBuy", "weaponTierForceBuy",
                "utilityFullBuy", "utilityForceBuy", "kitFullBuy", "kitForceBuy", "sniperGiftEnabled");
        double fullFraction = fraction(p.get("fullBuyMinPlayerFraction"));
        double forceFraction = fraction(p.get("forceMinPlayerFraction"));
        double saveFraction = fraction(p.get("saveMinPlayerFraction"));
        double riskSpread = fraction(p.get("riskToleranceForceSpread"));
        int ecoBudget = integer(p.get("ecoPerPlayerBudget"));
        int ecoReserve = integer(p.get("ecoReserveTarget"));
        var fullTiers = categories(p.get("weaponTierFullBuy"));
        var forceTiers = categories(p.get("weaponTierForceBuy"));
        if (fullTiers.isEmpty() || forceTiers.isEmpty()) throw bad("Empty weapon tier list");
        var fullUtility = fields(p.get("utilityFullBuy"), "smoke", "flash");
        var forceUtility = fields(p.get("utilityForceBuy"), "smoke", "flash");
        boolean kitFull = bool(p.get("kitFullBuy"));
        boolean kitForce = bool(p.get("kitForceBuy"));
        boolean sniperGift = bool(p.get("sniperGiftEnabled"));
        String canonical = JsonWriter.write(canonical(root));
        return new BuyPolicy(id, fullFraction, forceFraction, saveFraction, riskSpread, ecoBudget, ecoReserve,
                fullTiers, forceTiers, integer(fullUtility.get("smoke")), integer(fullUtility.get("flash")),
                integer(forceUtility.get("smoke")), integer(forceUtility.get("flash")), kitFull, kitForce, sniperGift,
                hash(canonical));
    }

    /** Returns the revision label, not a content-integrity substitute.
     * @return policy revision
     */
    public String revision() { return revision; }
    /** Returns the minimum fraction of self-sufficient players required to call FULL.
     * @return fraction in [0,1]
     */
    public double fullBuyMinPlayerFraction() { return fullBuyMinPlayerFraction; }
    /** Returns the minimum fraction of force-capable players required to call FORCE.
     * @return fraction in [0,1]
     */
    public double forceMinPlayerFraction() { return forceMinPlayerFraction; }
    /** Returns the minimum fraction of already-rifled players required to call SAVE.
     * @return fraction in [0,1]
     */
    public double saveMinPlayerFraction() { return saveMinPlayerFraction; }
    /** Returns how far a designated IGL's risk tolerance may shift the FORCE threshold.
     * @return spread in [0,1]
     */
    public double riskToleranceForceSpread() { return riskToleranceForceSpread; }
    /** Returns the bounded per-player spend cap during ECO.
     * @return nonnegative money amount
     */
    public int ecoPerPlayerBudget() { return ecoPerPlayerBudget; }
    /** Returns the reported ECO reserve target, for explanation only; not enforced as a hard floor.
     * @return nonnegative money amount
     */
    public int ecoReserveTarget() { return ecoReserveTarget; }
    /** Returns the ordered weapon-category tiers tried during FULL buys.
     * @return immutable ordered categories
     */
    public List<WeaponCategory> weaponTierFullBuy() { return weaponTierFullBuy; }
    /** Returns the ordered weapon-category tiers tried during FORCE buys.
     * @return immutable ordered categories
     */
    public List<WeaponCategory> weaponTierForceBuy() { return weaponTierForceBuy; }
    /** Returns the per-player smoke target during FULL buys.
     * @return nonnegative count
     */
    public int utilityFullSmoke() { return utilityFullSmoke; }
    /** Returns the per-player flash target during FULL buys.
     * @return nonnegative count
     */
    public int utilityFullFlash() { return utilityFullFlash; }
    /** Returns the per-player smoke target during FORCE buys.
     * @return nonnegative count
     */
    public int utilityForceSmoke() { return utilityForceSmoke; }
    /** Returns the per-player flash target during FORCE buys.
     * @return nonnegative count
     */
    public int utilityForceFlash() { return utilityForceFlash; }
    /** Returns whether CT kits are purchased for affordable players during FULL buys.
     * @return policy flag
     */
    public boolean kitFullBuy() { return kitFullBuy; }
    /** Returns whether CT kits are purchased for affordable players during FORCE buys.
     * @return policy flag
     */
    public boolean kitForceBuy() { return kitForceBuy; }
    /** Returns whether the designated sniper may receive a single-payer team gift.
     * @return policy flag
     */
    public boolean sniperGiftEnabled() { return sniperGiftEnabled; }
    /** Returns a hash of actual policy content.
     * @return SHA-256 hex fingerprint
     */
    public String contentHash() { return contentHash; }

    private static List<WeaponCategory> categories(Object value) {
        return list(value).stream().map(v -> WeaponCategory.valueOf(string(v))).toList();
    }
    private static double fraction(Object value) {
        if (!(value instanceof Number n)) throw bad("Expected number");
        double d = n.doubleValue();
        if (!Double.isFinite(d) || d < 0 || d > 1) throw bad("Fraction out of [0,1]");
        return d;
    }
    private static boolean bool(Object value) {
        if (!(value instanceof Boolean b)) throw bad("Expected boolean");
        return b;
    }
    /** Canonical object keys preserve list order and numeric values from the shared parser. */
    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> m) {
            var sorted = new TreeMap<String, Object>();
            m.forEach((k, v) -> sorted.put(string(k), canonical(v)));
            return sorted;
        }
        if (value instanceof List<?> list) return list.stream().map(BuyPolicy::canonical).toList();
        return value;
    }
    /** SHA-256 exists on every supported JVM. */
    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
    private static Map<?, ?> object(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw bad("Expected object");
        return map;
    }
    private static Map<?, ?> fields(Object value, String... keys) {
        var m = object(value);
        if (m.size() != keys.length) throw bad("Unexpected fields");
        for (String k : keys) if (!m.containsKey(k)) throw bad("Missing " + k);
        return m;
    }
    private static List<?> list(Object value) {
        if (!(value instanceof List<?> l)) throw bad("Expected array");
        return l;
    }
    private static String string(Object value) {
        if (!(value instanceof String s)) throw bad("Expected string");
        return s;
    }
    private static int integer(Object value) {
        if (!(value instanceof Number n)) throw bad("Expected integer");
        double d = n.doubleValue();
        if (!Double.isFinite(d) || d < 0 || d > Integer.MAX_VALUE || d != Math.rint(d)) throw bad("Invalid integer");
        return (int) d;
    }
    private static IllegalArgumentException bad(String text) { return new IllegalArgumentException(text); }
}
