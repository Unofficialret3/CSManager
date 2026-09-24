package io.github.unofficialret3.cssim.engine.core;

/**
 * Common contract for everything the engine emits (roadmap 1.2: the engine is a pure
 * function {@code (MatchSetup, Seed) -> EventStream}; it renders nothing itself).
 *
 * Sealed on purpose: every new event type must be added to the {@code permits} list,
 * which forces an exhaustive {@code switch} at every consumer (e.g. the round-log
 * formatter) to be updated too — the compiler rejects a build that silently ignores a
 * new event type instead of failing at runtime or, worse, not at all.
 */
public sealed interface Event permits CombatActivity, Tick, Kill, RoundEnded, Damage, BombPlanted,
        UtilityThrown, UtilityActive, PlayerBlinded, FireDamage, FireKill, TacticEvent, RoundLifecycle, EconomyAdjusted {
}
