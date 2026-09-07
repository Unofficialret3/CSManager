package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Per-player counters for one independently simulated round.
 * @param id engine player ID
 * @param team stable A or B team key
 * @param name roster name
 * @param side round side
 * @param kills kills
 * @param deaths deaths
 * @param assists damage-based assists
 * @param damage actual enemy health damage
 * @param survived alive at round end
 * @param tradedDeath killer eliminated by a teammate within the trade window
 * @param openingKills first kill participation as winner
 * @param openingDeaths first kill participation as victim
 */
public record PlayerRound(int id, String team, String name, Side side, int kills, int deaths, int assists, double damage, boolean survived, boolean tradedDeath, int openingKills, int openingDeaths) {}
