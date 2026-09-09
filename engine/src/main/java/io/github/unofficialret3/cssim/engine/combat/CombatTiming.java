package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Rng;

/** Reuses the analytical C3 curves without preselecting a duel winner. */
public final class CombatTiming {
    /** Utility-only API; acquisition state belongs to the round scheduler. */
    private CombatTiming() { }

    /**
     * Samples one acquisition's timing; callers retain this sample until contact ends.
     * @param combatant shooter at acquisition, with pre-contact expectation
     * @param rng match RNG; exactly one Gaussian draw
     * @return reaction duration clamped to at least one millisecond, and aim duration
     * @throws NullPointerException if combatant or rng is null
     */
    public static Acquisition acquire(Combatant combatant, Rng rng) {
        return new Acquisition(Math.max(1, DuelModel.tReact(combatant)
                + rng.nextGaussian() * DuelModel.sigma(combatant.attributes().consistency())),
                DuelModel.tAim(combatant));
    }

    /**
     * Returns expected landed-hit spacing, including the current movement/miss cost.
     * @param shooter current shooter
     * @return positive milliseconds between firing quanta
     * @throws NullPointerException if shooter is null
     */
    public static double intervalMs(Combatant shooter) { return DuelModel.effectiveIntervalMs(shooter); }

    /**
     * Returns expected damage for one landed-hit quantum at the current distance.
     * @param shooter current shooter
     * @param target current target, including armor
     * @return expected hit damage before capping at remaining health
     * @throws NullPointerException if shooter or target is null
     */
    public static double damage(Combatant shooter, Combatant target) {
        return DuelModel.effectiveDamagePerShot(shooter, target);
    }

    /**
     * Sampled timing for one target acquisition.
     * @param reactionMs reaction duration in simulated milliseconds
     * @param aimMs aim duration after reaction, in simulated milliseconds
     */
    public record Acquisition(double reactionMs, double aimMs) { }
}
