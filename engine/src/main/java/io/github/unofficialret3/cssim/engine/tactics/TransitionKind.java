package io.github.unofficialret3.cssim.engine.tactics;

/** Whether a {@link PhaseTransition} continues to fire once the designated IGL is
 *  dead (roadmap I, P6/§7.3): {@link #PRE_AGREED} transitions (timers/objectives the
 *  team already agreed to) keep evaluating; {@link #CALLER_ISSUED} ones (representing
 *  a live judgment call) stop. Authored per-transition, independent of which
 *  predicate it uses. */
public enum TransitionKind { PRE_AGREED, CALLER_ISSUED }
