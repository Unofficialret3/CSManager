package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Team metrics; ADR and KAST denominators are player-rounds.
 * @param team stable A or B key
 * @param wins round wins
 * @param winRate win estimate and interval
 * @param killsPerRound team kills divided by rounds
 * @param adr damage per player-round
 * @param kast fraction of player-rounds with kill, assist, survival or traded death
 * @param openingRate fraction of rounds with an opening duel
 * @param openingWinRate wins among opening duels, NaN if none
 * @param plantRate fraction of rounds in which this team planted
 */
public record TeamSummary(String team, int wins, Interval winRate, double killsPerRound, double adr, double kast, double openingRate, double openingWinRate, double plantRate) {}
