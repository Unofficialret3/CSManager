package io.github.unofficialret3.cssim.engine.tactics;

/**
 * One typed phase-transition condition (roadmap I, P6/§7.1) — a small, closed
 * vocabulary; "reject arbitrary expressions or executable strings" is satisfied
 * structurally, since nothing outside this sealed interface's permitted types can
 * ever be constructed as a predicate.
 */
public sealed interface CallPredicate
        permits ElapsedRoundTicksAtLeast, OwnSurvivorCount, BombStateIs, TeammateReady,
        EnemyConfidenceInZoneAtLeast, EstimatedResistanceAtMost, AllOf, AnyOf, UtilityEffectReady,
        EnemyUtilityObserved, BombPlantedInZone {

    /**
     * Evaluates this predicate against the current tick's evidence.
     *
     * @param view                  this tick's restricted evidence snapshot
     * @param activePhaseAssignment the current phase's player-to-slot binding, for
     *                              predicates that reference a slot (e.g. {@link
     *                              TeammateReady})
     * @return the evaluation result
     */
    TriState evaluate(RestrictedRoundView view, GameplanAssignment activePhaseAssignment);
}
