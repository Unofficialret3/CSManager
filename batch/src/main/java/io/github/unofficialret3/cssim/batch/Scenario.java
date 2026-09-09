package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * Read-only inputs shared across independent round runs.
 * @param a team A roster
 * @param b team B roster
 * @param map map with T_SPAWN, CT_SPAWN, A_SITE and B_SITE zones
 * @param weapons versioned weapon catalog
 * @param weaponId shared C5 weapon for every player
 * @param aSide side held by team A for every sample
 */
public record Scenario(Roster a, Roster b, GridMap map, WeaponCatalog weapons, String weaponId, Side aSide) {
    /**
     * Validates inputs before workers start.
     * @param a team A
     * @param b team B
     * @param map spatial input
     * @param weapons weapon catalog
     * @param weaponId shared weapon ID
     * @param aSide team A side
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if a weapon or required walkable zone is missing
     */
    public Scenario {
        Objects.requireNonNull(a); Objects.requireNonNull(b); Objects.requireNonNull(map);
        Objects.requireNonNull(weapons); Objects.requireNonNull(aSide);
        weapons.require(weaponId);
        if (zoneCells(map, "T_SPAWN").size() < 5 || zoneCells(map, "CT_SPAWN").size() < 5
                || zoneCells(map, "A_SITE").isEmpty() || zoneCells(map, "B_SITE").isEmpty()) {
            throw new IllegalArgumentException("Map needs 5 walkable cells in each spawn and walkable A_SITE/B_SITE zones");
        }
    }

    /**
     * Creates one sweep variation for all five team A members, leaving team B fixed.
     * @param skill attribute to replace
     * @param value new skill value
     * @return independent immutable scenario
     * @throws IllegalArgumentException if value is outside [0, 100]
     * @throws NullPointerException if skill is null
     */
    public Scenario varying(Skill skill, double value) {
        var members = a.players().stream().map(member -> new Roster.Member(member.name(), skill.replace(member.attributes(), value))).toList();
        return new Scenario(new Roster(a.name(), members), b, map, weapons, weaponId, aSide);
    }

    /**
     * Fingerprints setup content, not file paths or object identities. Retain the original
     * files and code revision as well; a hash alone cannot reconstruct a replay.
     * @return SHA-256 of roster, geometry, weapon and scenario-policy inputs
     */
    public String fingerprint() {
        StringBuilder text = new StringBuilder("F6-v1-skeleton;commands=T-first-CT-second;speed=200;combat=ongoing;target=retain-nearest-visible;fire-order=time-player-id;expectation=belief;movement=actual;facing=knowledge-based;decision=scored-considerations-with-noise-hysteresis-disposition-and-roles;commit=30-ticks;armor=false;spawn=spread-row-major;rules=1150,32,100,400\n");
        text.append(Inputs.aiWeights("")).append('\n');
        text.append(a).append('\n').append(b).append('\n').append(aSide).append('\n');
        text.append(weapons.revision()).append('\n').append(weapons.require(weaponId)).append('\n');
        text.append(map.mapId()).append(':').append(map.cellSize()).append(':').append(map.width()).append(':').append(map.height()).append('\n');
        for (int y = 0; y < map.height(); y++) for (int x = 0; x < map.width(); x++) text.append(map.cellAt(x,y)).append('\n');
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    /** Thin wrapper kept for this class's own call sites - the real scan is {@code GridMap.walkableCellsInZone}, shared with the map editor's completeness check. */
    static List<GridPosition> zoneCells(GridMap map, String zone) {
        return map.walkableCellsInZone(new ZoneId(zone));
    }
}
