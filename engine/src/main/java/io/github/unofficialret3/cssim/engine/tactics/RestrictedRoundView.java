package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;

import java.util.List;
import java.util.Objects;

/**
 * The information a designated IGL is permitted to read this tick (roadmap I, P6/§7.2):
 * their own direct/comms-relayed enemy beliefs, plus explicitly public own-team and
 * bomb facts. Deliberately excludes {@code RoundState}, any mutable {@code Player}
 * reference, or the opponent's decisions — an immutable snapshot that makes a
 * forbidden read impossible through its API, built fresh every tick, never cached.
 *
 * @param utilityReadiness actual progress for the active received requests
 * @param enemyUtility direct observed enemy spending
 * @param side              which team this view was built for
 * @param globalTick        absolute tick used to age timestamped evidence
 * @param roundTick         the current round-relative tick
 * @param observerGameSense the designated IGL's own {@code GameSense}, for belief
 *                          decay — see {@code BeliefState#decayedConfidence}
 * @param bombState         the bomb's current coarse, publicly-known state
 * @param teammateStatuses  every own-team player's coarse status this tick
 * @param enemyBeliefs      the designated IGL's own tracked enemy beliefs, exactly as
 *                          their {@code BeliefState} holds them — read-only
 */
public record RestrictedRoundView(Side side, int roundTick, double observerGameSense,
        BombStateSummary bombState, List<TeammateStatus> teammateStatuses, List<EnemyBelief> enemyBeliefs, List<UtilityReadiness> utilityReadiness,
        List<io.github.unofficialret3.cssim.engine.perception.EnemyUtilityBelief> enemyUtility, int globalTick) {

    /** Compatibility view for a round whose global origin is zero.
     * @param side team
     * @param roundTick elapsed and absolute tick
     * @param observerGameSense observer skill
     * @param bombState public bomb state
     * @param teammateStatuses own statuses
     * @param enemyBeliefs positional evidence
     * @param utilityReadiness own utility progress
     * @param enemyUtility observed spending
     */
    public RestrictedRoundView(Side side, int roundTick, double observerGameSense,
            BombStateSummary bombState, List<TeammateStatus> teammateStatuses,
            List<EnemyBelief> enemyBeliefs, List<UtilityReadiness> utilityReadiness,
            List<io.github.unofficialret3.cssim.engine.perception.EnemyUtilityBelief> enemyUtility) {
        this(side, roundTick, observerGameSense, bombState, teammateStatuses, enemyBeliefs,
                utilityReadiness, enemyUtility, roundTick);
    }

    /** Compatibility view without utility observations.
 * @param side team
     * @param roundTick tick
     * @param observerGameSense observer skill
     * @param bombState public bomb state
     * @param teammateStatuses own statuses
     * @param enemyBeliefs received positional evidence
     */
    public RestrictedRoundView(Side side,int roundTick,double observerGameSense,BombStateSummary bombState,
            List<TeammateStatus> teammateStatuses,List<EnemyBelief> enemyBeliefs) {
        this(side,roundTick,observerGameSense,bombState,teammateStatuses,enemyBeliefs,List.of(),List.of());
    }
    /**
     * Validates and defensively copies a view.
     *
     * @throws NullPointerException     if any argument, or any element of {@code
     *                                  teammateStatuses}/{@code enemyBeliefs}, is null
     * @throws IllegalArgumentException if {@code roundTick} is negative, global time precedes it, or {@code
     *                                  observerGameSense} is non-finite or outside
     *                                  {@code [0, 100]}
     */
    public RestrictedRoundView {
        utilityReadiness=List.copyOf(utilityReadiness); enemyUtility=List.copyOf(enemyUtility);
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(bombState, "bombState");
        teammateStatuses = List.copyOf(Objects.requireNonNull(teammateStatuses, "teammateStatuses"));
        enemyBeliefs = List.copyOf(Objects.requireNonNull(enemyBeliefs, "enemyBeliefs"));
        if (roundTick < 0 || globalTick < roundTick) {
            throw new IllegalArgumentException("roundTick must be nonnegative, was " + roundTick);
        }
        if (!Double.isFinite(observerGameSense) || observerGameSense < 0 || observerGameSense > 100) {
            throw new IllegalArgumentException("observerGameSense must be in [0, 100], was " + observerGameSense);
        }
    }
}
