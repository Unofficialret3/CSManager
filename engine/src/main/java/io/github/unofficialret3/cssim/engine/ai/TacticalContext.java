package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.map.GridMap;

/**
 * Everything a {@link Consideration} needs to read to score one candidate for one
 * player at one instant (roadmap F2) — bundled so scoring methods take one parameter
 * instead of five.
 *
 * @param player    the player a candidate is being scored for
 * @param round     the round being played
 * @param map       the map being played
 * @param simulator the round's simulator, for belief/combat-status reads — {@code null}
 *                  before {@code TacticalAi#attachSimulator} is called; a
 *                  {@link Consideration} that needs it returns a neutral score rather
 *                  than failing when it's absent
 * @param now       the current tick
 */
public record TacticalContext(Player player, RoundState round, GridMap map, RoundSimulator simulator, int now) {
}
