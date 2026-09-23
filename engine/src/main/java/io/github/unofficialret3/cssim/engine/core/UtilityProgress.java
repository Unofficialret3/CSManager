package io.github.unofficialret3.cssim.engine.core;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
/** Immutable physical history of one friendly grenade; throw IDs are round-local.
 * @param id stable physical throw identity
 * @param thrower owner
 * @param kind grenade kind
 * @param zone landing zone, possibly null for unzoned cells
 * @param thrownTick actual throw tick
 * @param effectTick actual bloom/detonation tick, or -1 while airborne
 */
public record UtilityProgress(int id, PlayerId thrower, UtilityKind kind, ZoneId zone, int thrownTick, int effectTick) { }
