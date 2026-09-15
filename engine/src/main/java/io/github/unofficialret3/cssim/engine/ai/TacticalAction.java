package io.github.unofficialret3.cssim.engine.ai;

/**
 * One player's currently-committed tactical decision (roadmap F1's Action-Set),
 * evaluated and chosen once per decision cycle by {@link TacticalAi}. A value type only
 * — {@link TacticalAi} owns all execution (movement, mechanic calls, multi-tick
 * lifecycles); an action here just names what was decided and why, the same split
 * {@code engine.core.BombState} and its own permitted records already use.
 */
public sealed interface TacticalAction
        permits Hold, Push, Rotate, Fallback, Trade, Peek, Reposition, Plant, Defuse, PickupBomb,
        ThrowSmoke, ThrowFlash {
}
