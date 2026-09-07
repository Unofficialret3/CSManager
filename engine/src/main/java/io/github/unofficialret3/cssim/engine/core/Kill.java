package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;

/**
 * A player was killed (roadmap 1.2).
 *
 * @param tickIndex the tick this happened on
 * @param killer    the killing player
 * @param victim    the player who died
 * @param weapon    the weapon the kill was made with
 * @param wasTrade  whether this kill was a trade (roadmap C4) rather than the original
 *                  engagement that started it
 */
public record Kill(int tickIndex, PlayerId killer, PlayerId victim, WeaponDefinition weapon, boolean wasTrade)
        implements Event {
}
