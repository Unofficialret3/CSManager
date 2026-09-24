package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.security.*;
import java.util.*;

/** Strict typed projection of the frozen snapshot's economy/equipment sections.
 * Other sections are retained in the content hash but validated by their future consumers.
 * No parsing operation changes simulation state or consumes RNG.
 */
public final class EconomyRules {
    private final String revision;
    private final Money money;
    private final Equipment equipment;
    private final WeaponCatalog weapons;
    private final Map<String,Integer> weaponRewards;
    private final Map<WeaponCategory,Integer> categoryRewards;
    private final String contentHash;

    /** Loader-only construction prevents bypassing policy-token and catalog validation. */
    private EconomyRules(String revision, Money money, Equipment equipment, WeaponCatalog weapons,
            Map<String,Integer> weaponRewards, Map<WeaponCategory,Integer> categoryRewards, String hash) {
        this.revision=revision; this.money=money; this.equipment=equipment; this.weapons=weapons;
        this.weaponRewards=Map.copyOf(weaponRewards); this.categoryRewards=Map.copyOf(categoryRewards);
        this.contentHash=hash;
    }

    /** Monetary values after strict snapshot validation.
     * @param start initial/regulation reset grant
     * @param cap maximum balance
     * @param overtime overtime-half reset grant
     * @param losses loss awards indexed before increment
     * @param initialLossIndex initial/reset loss tier
     * @param wins awards by outcome reason
     * @param plant personal completed-plant award
     * @param defuse personal completed-defuse award
     * @param plantedLoss extra team award after losing a planted round
     * @param defaultKill fallback firearm reward
     * @param teamKillPenalty nonnegative teamkill debit magnitude
     * @param fireKill explicit enemy fire reward, not permission to enable fire AI
     */
    public record Money(int start,int cap,int overtime,List<Integer> losses,int initialLossIndex,
            Map<RoundEndReason,Integer> wins,int plant,int defuse,int plantedLoss,int defaultKill,
            int teamKillPenalty,int fireKill) {
        /** Copies collections; only validated loader values are used by EconomyRules.
         * @throws NullPointerException if a collection or element is null
         */
        public Money { losses=List.copyOf(losses); wins=Map.copyOf(wins); }
    }

    /** Supported purchase prices and capacities; armor damage remains a J-04 concern.
     * @param armorMax full armor quantity
     * @param kevlar initial armor price
     * @param helmetPackage full armor and helmet price
     * @param helmetUpgrade helmet price with full existing armor
     * @param armorRefill armor refill price
     * @param kit kit price
     * @param defuseWithoutKit defuse ticks without kit
     * @param defuseWithKit defuse ticks with kit
     * @param defaultPistols free reset sidearm IDs by side
     * @param grenadeLimit total grenade capacity
     * @param smokePrice smoke cost
     * @param smokeLimit smoke capacity
     * @param flashPrice flash cost
     * @param flashLimit flash capacity
     */
    public record Equipment(int armorMax,int kevlar,int helmetPackage,int helmetUpgrade,int armorRefill,
            int kit,int defuseWithoutKit,int defuseWithKit,Map<Side,String> defaultPistols,
            int grenadeLimit,int smokePrice,int smokeLimit,int flashPrice,int flashLimit) {
        /** Copies the sidearm table.
         * @throws NullPointerException if the table or an entry is null
         */
        public Equipment { defaultPistols=Map.copyOf(defaultPistols); }
    }

    /** Reads a snapshot from disk.
     * @param path UTF-8 JSON snapshot
     * @param weapons frozen firearm catalog
     * @return validated rule projection
     * @throws IOException if reading fails
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if supported fields or policies are invalid
     */
    public static EconomyRules load(Path path, WeaponCatalog weapons) throws IOException {
        return load(Files.readString(path),weapons);
    }

    /** Decodes and validates every economy/equipment field and supported policy token.
     * @param json complete rules snapshot
     * @param weapons catalog whose prices, categories and sides purchases use
     * @return immutable typed rules with actual-content fingerprint
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException for invalid fields, policies, bounds or referenced weapons
     */
    public static EconomyRules load(String json, WeaponCatalog weapons) {
        Objects.requireNonNull(json); Objects.requireNonNull(weapons);
        var root=fields(JsonParser.parse(json),"schemaVersion","id","status","lifecycle","economy","equipment","veto","rating","provenance");
        if(integer(root.get("schemaVersion"))!=1) throw bad("Unknown schema");
        String id=string(root.get("id")); if(id.isBlank()) throw bad("Empty rules ID");
        string(root.get("status"));
        for(String section:List.of("lifecycle","veto","rating","provenance")) object(root.get(section));
        var m=fields(root.get("economy"),"startMoney","maxMoney","overtimeStartMoney","lossAwards","initialLossIndex",
                "lossIndexUpdate","winLossIndexUpdate","winAwards","plantPersonalAward","defusePersonalAward","plantedLossTeamAward",
                "killAwardDefault","killAwardByWeapon","killAwardByCategory","teamKillPenalty","suicideAward","environmentKillAward",
                "fireEnemyKillAward","timeoutSurvivingT","deathLossState","settlementOrder","moneyClamp","resetAt","resetEquipment","resetLossIndex");
        expect(m,"lossIndexUpdate","AWARD_CURRENT_THEN_INCREMENT_CAPPED"); expect(m,"winLossIndexUpdate","DECREMENT_FLOORED_ZERO");
        expect(m,"timeoutSurvivingT","NO_LOSS_AWARD");expect(m,"deathLossState","TEAM_RESULT_ONLY");
        expect(m,"moneyClamp","EACH_LEDGER_ENTRY_TO_ZERO_AND_CAP");expect(m,"resetEquipment",true);
        expect(m,"settlementOrder",List.of("KILL_FACTS_EVENT_ORDER","OBJECTIVE_FACTS_EVENT_ORDER","WIN_OR_LOSS_AWARD","PLANTED_LOSS_TEAM_AWARD"));
        expect(m,"resetAt",List.of("MAP_START","REGULATION_HALFTIME","EVERY_OVERTIME_HALF"));
        if(integer(m.get("suicideAward"))!=0||integer(m.get("environmentKillAward"))!=0) throw bad("Unsupported death award policy");
        var loss=list(m.get("lossAwards")).stream().map(EconomyRules::integer).toList();
        if(loss.isEmpty()) throw bad("Empty loss ladder");
        for(int i=1;i<loss.size();i++) if(loss.get(i)<loss.get(i-1)) throw bad("Loss awards must not decrease");
        int initial=integer(m.get("initialLossIndex"));
        if(initial>=loss.size()||integer(m.get("resetLossIndex"))!=initial) throw bad("Invalid reset loss tier");
        var wins=fields(m.get("winAwards"),"ELIMINATION","TIME_EXPIRED","BOMB_EXPLODED","BOMB_DEFUSED");
        var winValues=new EnumMap<RoundEndReason,Integer>(RoundEndReason.class);
        for(var reason:RoundEndReason.values()) winValues.put(reason,integer(wins.get(reason.name())));
        var money=new Money(integer(m.get("startMoney")),integer(m.get("maxMoney")),integer(m.get("overtimeStartMoney")),loss,initial,
                winValues,integer(m.get("plantPersonalAward")),integer(m.get("defusePersonalAward")),integer(m.get("plantedLossTeamAward")),
                integer(m.get("killAwardDefault")),integer(m.get("teamKillPenalty")),integer(m.get("fireEnemyKillAward")));
        if(money.cap()==0||money.start()>money.cap()||money.overtime()>money.cap()) throw bad("Invalid cash cap/grants");
        var byWeapon=new TreeMap<String,Integer>();
        for(var entry:object(m.get("killAwardByWeapon")).entrySet()) {
            String weapon=string(entry.getKey()); weapons.require(weapon); byWeapon.put(weapon,integer(entry.getValue()));
        }
        var byCategory=new EnumMap<WeaponCategory,Integer>(WeaponCategory.class);
        for(var entry:object(m.get("killAwardByCategory")).entrySet())
            byCategory.put(WeaponCategory.valueOf(string(entry.getKey())),integer(entry.getValue()));
        var e=fields(root.get("equipment"),"armorMax","kevlarPrice","kevlarHelmetPrice","helmetUpgradeWithFullArmorPrice","armorRefillPrice",
                "kitPrice","kitSide","defuseTicksWithoutKit","defuseTicksWithKit","defaultPistol","grenadeTotalLimit","smoke","flash",
                "automaticUtility","unsupportedPurchases","weaponPrices","weaponReplacement","partialArmorHelmetUpgrade","roundEndCarry","groundPickup","postRoundCombat");
        expect(e,"kitSide","CT"); expect(e,"automaticUtility",List.of("SMOKE","FLASH"));
        expect(e,"unsupportedPurchases",List.of("HE","DECOY","MOLOTOV","INCENDIARY"));
        expect(e,"weaponPrices","existing weapons.json snapshot");expect(e,"weaponReplacement","DISCARD_OLD_NO_REFUND");
        expect(e,"partialArmorHelmetUpgrade","BUY_FULL_KEVLAR_HELMET_PACKAGE");expect(e,"roundEndCarry","LIVING_AT_TERMINAL_BOUNDARY_ONLY");
        expect(e,"groundPickup",false);expect(e,"postRoundCombat",false);
        var pistols=fields(e.get("defaultPistol"),"T","CT");var defaults=new EnumMap<Side,String>(Side.class);
        for(Side side:Side.values()) {
            String weapon=string(pistols.get(side.name()));var w=weapons.require(weapon);
            if(w.category()!=WeaponCategory.PISTOL||!w.purchaseSides().contains(side)) throw bad("Invalid default sidearm");
            defaults.put(side,weapon);
        }
        var smoke=fields(e.get("smoke"),"price","carryLimit");var flash=fields(e.get("flash"),"price","carryLimit");
        var equipment=new Equipment(integer(e.get("armorMax")),integer(e.get("kevlarPrice")),integer(e.get("kevlarHelmetPrice")),
                integer(e.get("helmetUpgradeWithFullArmorPrice")),integer(e.get("armorRefillPrice")),integer(e.get("kitPrice")),
                integer(e.get("defuseTicksWithoutKit")),integer(e.get("defuseTicksWithKit")),defaults,integer(e.get("grenadeTotalLimit")),
                integer(smoke.get("price")),integer(smoke.get("carryLimit")),integer(flash.get("price")),integer(flash.get("carryLimit")));
        if(equipment.armorMax()==0||equipment.defuseWithKit()==0||equipment.defuseWithoutKit()<equipment.defuseWithKit()
                ||equipment.smokeLimit()>equipment.grenadeLimit()||equipment.flashLimit()>equipment.grenadeLimit()) throw bad("Invalid equipment capacity/timing");
        String canonical=JsonWriter.write(canonical(root))+"\n"+weapons;
        return new EconomyRules(id,money,equipment,weapons,byWeapon,byCategory,hash(canonical));
    }

    /** Returns the revision label, not a content-integrity substitute.
     * @return rules revision
     */
    public String revision() { return revision; }
    /** Returns monetary rule values.
     * @return immutable money rules
     */
    public Money money() { return money; }
    /** Returns supported equipment purchase rules.
     * @return immutable equipment rules
     */
    public Equipment equipment() { return equipment; }
    /** Returns the frozen firearm table.
     * @return catalog
     */
    public WeaponCatalog weapons() { return weapons; }
    /** Returns a hash of actual rules and firearm content, including retained snapshot sections.
     * @return SHA-256 hex fingerprint
     */
    public String contentHash() { return contentHash; }
    /** Resolves override, then category, then default enemy firearm kill reward.
     * @param weaponId catalog firearm ID
     * @return nonnegative award
     * @throws NullPointerException if weaponId is null
     * @throws IllegalArgumentException if weaponId is unknown
     */
    public int killReward(String weaponId) {
        var weapon=weapons.require(weaponId);
        return weaponRewards.getOrDefault(weaponId,categoryRewards.getOrDefault(weapon.category(),money.defaultKill()));
    }
    /** Canonical object keys preserve list order and numeric values from the shared parser. */
    private static Object canonical(Object value) {
        if(value instanceof Map<?,?> m) {
            var sorted=new TreeMap<String,Object>();
            m.forEach((k,v)->sorted.put(string(k),canonical(v)));return sorted;
        }
        if(value instanceof List<?> list) return list.stream().map(EconomyRules::canonical).toList();
        return value;
    }
    /** SHA-256 exists on every supported JVM. */
    private static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Strict shape helpers keep malformed data from leaking ClassCastException. */
    private static Map<?,?> object(Object value) {
        if(!(value instanceof Map<?,?> map)) throw bad("Expected object");return map;
    }
    /** Required field equality rejects unknown as well as missing gameplay keys. */
    private static Map<?,?> fields(Object value,String... keys) {
        var m=object(value);if(m.size()!=keys.length) throw bad("Unexpected fields");
        for(String k:keys) if(!m.containsKey(k)) throw bad("Missing "+k);return m;
    }
    /** Lists retain declared policy order. */
    private static List<?> list(Object value) { if(!(value instanceof List<?> l)) throw bad("Expected array");return l; }
    /** Identity and policy fields never coerce other JSON types. */
    private static String string(Object value) { if(!(value instanceof String s)) throw bad("Expected string");return s; }
    /** Currency and capacity values are exact nonnegative integers, never fractional doubles. */
    private static int integer(Object value) {
        if(!(value instanceof Number n)) throw bad("Expected integer");double d=n.doubleValue();
        if(!Double.isFinite(d)||d<0||d>Integer.MAX_VALUE||d!=Math.rint(d)) throw bad("Invalid integer");return (int)d;
    }
    /** Rejects policy variants without an implemented interpretation. */
    private static void expect(Map<?,?> m,String key,Object value) { if(!value.equals(m.get(key))) throw bad("Unsupported policy: "+key); }
    /** Consistent domain errors for loader callers. */
    private static IllegalArgumentException bad(String text) { return new IllegalArgumentException(text); }
}
