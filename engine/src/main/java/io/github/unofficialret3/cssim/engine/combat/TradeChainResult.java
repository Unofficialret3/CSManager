package io.github.unofficialret3.cssim.engine.combat;

import java.util.List;

/**
 * The outcome of attempting to trade a killer against however many teammates were
 * eligible (roadmap C4), in order, until the killer either dies or runs out of
 * opponents.
 *
 * @param engagements       each resolved {@link DuelResult}, one per attempted trader,
 *                          in the order they were attempted; trader is always {@code a},
 *                          killer is always {@code b}
 * @param killerTraded      {@code true} if some trader eventually killed the killer
 * @param finalKillerHealth the killer's health after the last resolved engagement —
 *                          meaningful only when {@code killerTraded} is {@code false}
 *                          (a dead killer's remaining health isn't a real quantity)
 */
public record TradeChainResult(List<DuelResult> engagements, boolean killerTraded, double finalKillerHealth) {
}
