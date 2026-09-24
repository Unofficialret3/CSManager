package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;

/**
 * Tunable timings and bomb-site zones for a round (roadmap C1). Default tick counts are
 * commonly cited CS values, not yet calibrated against real reference data — that's
 * Block D6/G3's job; these are reasonable placeholders, not tuned balance parameters.
 *
 * @param roundTimeTicks pre-plant round timer, in ticks
 * @param plantTicks     how long planting takes, in ticks
 * @param defuseTicks    fallback defuse duration for unequipped diagnostic players;
 *                       economic players use their kit-dependent duration
 * @param bombFuseTicks  fuse duration after planting, in ticks
 * @param bombSites      the zones a player can plant on
 */
public record RoundRules(
        int roundTimeTicks, int plantTicks, int defuseTicks, int bombFuseTicks, List<ZoneId> bombSites) {

    /** 115 seconds. */
    public static final int DEFAULT_ROUND_TIME_TICKS = 1150;

    /** 3.2 seconds. */
    public static final int DEFAULT_PLANT_TICKS = 32;

    /** 10.0 seconds — no defuse kit. */
    public static final int DEFAULT_DEFUSE_TICKS = 100;

    /** 40 seconds. */
    public static final int DEFAULT_BOMB_FUSE_TICKS = 400;

    /**
     * Returns whether a zone is a bomb site under these rules.
     *
     * @param zone the zone to check
     * @return {@code true} if {@code zone} is one of {@link #bombSites()}
     */
    public boolean isBombSite(ZoneId zone) {
        return bombSites.contains(zone);
    }
}
