package io.github.unofficialret3.cssim.engine.core;

/**
 * The bomb's current state (roadmap C1). Sealed, like {@link Event}/{@link Decision}: a
 * new state must be added to {@code permits}, forcing every exhaustive switch (e.g.
 * {@link Bomb#advanceOneTick()}) to handle it instead of silently ignoring it.
 */
public sealed interface BombState
        permits Carried, Dropped, Planting, Planted, Defusing, Defused, Exploded {
}
