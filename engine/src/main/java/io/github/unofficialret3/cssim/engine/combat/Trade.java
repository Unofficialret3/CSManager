package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.LineOfSight;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;

import java.util.ArrayList;
import java.util.List;

/**
 * The trade mechanic (roadmap 1.6/C4): after a kill, a victim's living teammates who
 * are in range with line of sight get an engagement chance against the killer, who is
 * now in a post-fight state.
 *
 * <p><b>Eligibility is a snapshot, not a search.</b> {@link #isEligible} checks range
 * and LOS at the instant of the kill — a teammate who isn't already positioned for it
 * doesn't get a trade chance. Deciding whether to <em>reposition</em> for a future trade
 * is a decision, not this mechanic: that's F1's {@code Trade(mate)} action (Block F).
 *
 * <p><b>Two deliberate buffs/debuffs, not left to the caller to remember</b> (unlike
 * plain {@link DuelModel#resolve}, where every input is caller-supplied): a trader's
 * {@link Combatant#expectation()} is forced to {@link #TRADER_EXPECTATION} — the death
 * notification tells them exactly where to look, so they don't need to discover the
 * target the way a normal engagement would. The killer's is forced down toward
 * {@link #postFightKillerExpectation}, scaled by their own {@code gameSense} rather than
 * a flat number: a player with strong game sense re-checks angles and half-expects a
 * trade coming, a player with none doesn't. Combined with the killer's reduced
 * {@link Combatant#health()} after each survived engagement, this is what makes trading
 * easier without being guaranteed — {@link DuelModel}'s noise can still let the killer
 * win. <b>Not yet accounted for:</b> the "perfect info" buff assumes the trader can see
 * the kill happen; once smoke exists (Block H) this needs to be withheld or reduced when
 * the killer's position was obscured. Flagged in roadmap.md for then.
 *
 * <p><b>Multikills fall out of chaining, not special-cased logic.</b> If the killer
 * survives one trader, {@link #resolveChain} tries the next with the killer's health
 * already reduced — however many teammates were eligible get their chance, in order,
 * until the killer dies or the list runs out.
 */
public final class Trade {

    /** How close (and LOS-connected) a teammate must be to get a trade chance. */
    private static final double TRADE_RANGE_UNITS = 1200.0;

    static final double TRADER_EXPECTATION = 1.0;

    /** Killer's post-fight expectation floor, at zero {@code gameSense}. */
    private static final double POST_FIGHT_KILLER_EXPECTATION_FLOOR = 0.1;

    /**
     * How much {@code gameSense} can raise the killer's post-fight expectation above
     * the floor — capped below {@link #TRADER_EXPECTATION} on purpose: even a killer
     * with perfect game sense can't be as certain a trade is coming as the trader, who
     * is actively choosing this exact moment to engage.
     */
    private static final double POST_FIGHT_KILLER_EXPECTATION_GAMESENSE_BONUS = 0.65;

    private Trade() {
    }

    /**
     * Returns whether a teammate at {@code traderPosition} could trade a killer at
     * {@code killerPosition} right now.
     *
     * @param map             the map being played, for cell lookups
     * @param killerPosition  the killer's position
     * @param traderPosition  the candidate trader's position
     * @param blockers        sight blockers for the LOS check (roadmap B5)
     * @return {@code true} if within {@link #TRADE_RANGE_UNITS} and has LOS
     */
    public static boolean isEligible(
            GridMap map, Position killerPosition, Position traderPosition, List<SightBlocker> blockers) {
        double dx = traderPosition.x() - killerPosition.x();
        double dy = traderPosition.y() - killerPosition.y();
        if (StrictMath.hypot(dx, dy) > TRADE_RANGE_UNITS) {
            return false;
        }
        return LineOfSight.isVisible(
                map.gridPositionOf(traderPosition), map.gridPositionOf(killerPosition), blockers);
    }

    /**
     * Attempts to trade a killer against each eligible teammate in turn, stopping the
     * moment the killer dies.
     *
     * @param killer          the killer, at whatever health they have entering the first
     *                        trade attempt (typically {@link Combatant#FULL_HEALTH}
     *                        minus whatever the original victim managed to deal — see
     *                        {@link DuelResult#winnerHealthRemaining()})
     * @param eligibleTraders each eligible teammate, in the order they should attempt
     *                        the trade (e.g. by proximity or a fixed player order — the
     *                        caller decides; this method doesn't reorder them)
     * @param rng             the match's single RNG instance
     * @return the full chain's outcome
     */
    public static TradeChainResult resolveChain(Combatant killer, List<Combatant> eligibleTraders, Rng rng) {
        List<DuelResult> engagements = new ArrayList<>();
        Combatant currentKiller = withExpectation(killer, postFightKillerExpectation(killer));

        for (Combatant traderInput : eligibleTraders) {
            Combatant trader = withExpectation(traderInput, TRADER_EXPECTATION);
            DuelResult result = DuelModel.resolve(trader, currentKiller, rng);
            engagements.add(result);

            if (result.aWon()) {
                return new TradeChainResult(List.copyOf(engagements), true, 0.0);
            }
            Combatant woundedKiller = withHealth(currentKiller, result.winnerHealthRemaining());
            currentKiller = withExpectation(woundedKiller, postFightKillerExpectation(woundedKiller));
        }

        return new TradeChainResult(List.copyOf(engagements), false, currentKiller.health());
    }

    /**
     * Resolves one visible trader's attempt, retaining the trade expectation rules.
     * The caller checks the trader's cone, range and LOS; the killer may return fire
     * only if its own directed sight check passes.
     * @param killer current killer, including wounds from earlier engagements
     * @param trader living trader who sees the killer
     * @param killerCanFire whether the killer currently sees the trader
     * @param rng match RNG, trader draw before killer draw
     * @return result with trader as combatant a and exactly one survivor
     */
    public static DuelResult resolveEngagement(Combatant killer, Combatant trader, boolean killerCanFire, Rng rng) {
        return DuelModel.resolve(withExpectation(trader, TRADER_EXPECTATION),
                withExpectation(killer, postFightKillerExpectation(killer)), rng, true, killerCanFire);
    }

    /**
     * The killer's post-fight expectation: a floor plus a bonus scaled by their own
     * {@code gameSense} — a more game-sense-aware player half-expects a trade and resets
     * accordingly, rather than everyone sharing one flat vulnerability.
     *
     * @param killer the killer, for their {@code gameSense}
     * @return expectation in {@code [POST_FIGHT_KILLER_EXPECTATION_FLOOR, FLOOR + BONUS]}
     */
    static double postFightKillerExpectation(Combatant killer) {
        double gameSenseFraction = killer.attributes().gameSense() / 100.0;
        return POST_FIGHT_KILLER_EXPECTATION_FLOOR + POST_FIGHT_KILLER_EXPECTATION_GAMESENSE_BONUS * gameSenseFraction;
    }

    /** Package-private for direct testing, same reason {@code DuelModel.tReact} is. */
    static Combatant withExpectation(Combatant c, double expectation) {
        return new Combatant(c.attributes(), c.weapon(), c.distance(), c.movementState(), expectation, c.armored(),
                c.health(), c.flashPenalty(), c.designatedIgl());
    }

    /** Package-private for direct testing, same reason {@code DuelModel.tReact} is. */
    static Combatant withHealth(Combatant c, double health) {
        return new Combatant(c.attributes(), c.weapon(), c.distance(), c.movementState(), c.expectation(), c.armored(),
                health, c.flashPenalty(), c.designatedIgl());
    }
}
