package io.github.unofficialret3.cssim.manager.ranking;
/** Result of applying one official BO; duplicate application returns the unchanged table.
 * @param table resulting ranking
 * @param winnerBefore winner's previous value
 * @param winnerAfter winner's new value
 * @param loserBefore loser's previous value
 * @param loserAfter loser's new value
 */
public record RankingUpdate(RankingTable table,int winnerBefore,int winnerAfter,int loserBefore,int loserAfter) { }
