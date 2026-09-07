package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Player metrics across the sampled rounds.
 * @param id engine ID
 * @param team stable A or B key
 * @param name roster name
 * @param killsPerRound kills per sampled round
 * @param deathsPerRound deaths per sampled round
 * @param assistsPerRound assists per sampled round
 * @param adr damage per sampled round
 * @param kast KAST fraction
 * @param openingAttemptRate opening participations per round
 * @param openingWinRate opening wins per participation, NaN if none
 */
public record PlayerSummary(int id, String team, String name, double killsPerRound, double deathsPerRound, double assistsPerRound, double adr, double kast, double openingAttemptRate, double openingWinRate) {}
