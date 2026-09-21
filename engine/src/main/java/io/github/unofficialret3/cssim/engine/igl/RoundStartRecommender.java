package io.github.unofficialret3.cssim.engine.igl;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.tactics.GameplanDefinition;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Generates each side's {@link Recommendation} exactly once per {@code RoundStart}
 * decision point, in the stable {@link Side#T}-then-{@link Side#CT} order roadmap
 * I §3.2 requires — structurally enforced by iterating a fixed order internally,
 * not left to caller discipline. Callers reuse the match's own single {@link Rng}
 * instance (typically {@code engine.state().rng()}), never a second one — unlike
 * {@code batch.Scenario#toRoundSetup(Rng)}'s pre-{@code Engine} bypass, which this
 * slice does not touch or replace, only supersede as the production wiring point a
 * later slice migrates to.
 */
public final class RoundStartRecommender {

    private RoundStartRecommender() {
    }

    /**
     * One side's recommendation inputs — absent for a side with no designated IGL
     * or no compatible candidates, in which case that side gets no recommendation
     * (see {@link #recommend}).
     *
     * @param designatedIglProfile the designated IGL's profile
     * @param leadership           the designated IGL's Leadership attribute, {@code [0, 100]}
     * @param candidates           every compatible {@link GameplanDefinition}, in the
     *                             exact order RNG is consumed (never re-sorted) —
     *                             typically {@code GameplanCatalog.load(...)}'s output
     * @param orderedPlayers       this side's five players, slot order
     * @param opponentTendency      the opponent's learned site-commitment tendency,
     *                              if any - see {@link TeamPlanEvaluator#recommend}
     *                              for how it's used and validated
     */
    public record SideInput(IglProfile designatedIglProfile, double leadership,
            List<GameplanDefinition> candidates, List<PlayerId> orderedPlayers,
            Optional<SiteCommitmentTendency> opponentTendency) {

        /**
         * Validates a side input.
         *
         * @throws NullPointerException if any argument, or any element of {@code
         *                              candidates}/{@code orderedPlayers}, is null
         */
        public SideInput {
            Objects.requireNonNull(designatedIglProfile, "designatedIglProfile");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
            orderedPlayers = List.copyOf(Objects.requireNonNull(orderedPlayers, "orderedPlayers"));
            Objects.requireNonNull(opponentTendency, "opponentTendency");
        }
    }

    /**
     * Recommends a gameplan for every side present in {@code perSide}, T then CT.
     *
     * @param perSide inputs for each side that has a designated IGL and candidates;
     *                a side absent from this map is skipped entirely — zero RNG
     *                draws consumed for it, and it is absent from the result too
     * @param rng     the match's single RNG instance
     * @return one {@link Recommendation} per side present in {@code perSide}
     * @throws NullPointerException     if {@code perSide} or {@code rng} is null
     * @throws IllegalArgumentException if {@link TeamPlanEvaluator#recommend}
     *                                  rejects any present side's inputs (empty
     *                                  candidates, mismatched side, out-of-range
     *                                  leadership, etc.)
     */
    public static Map<Side, Recommendation> recommend(Map<Side, SideInput> perSide, Rng rng) {
        Objects.requireNonNull(perSide, "perSide");
        Objects.requireNonNull(rng, "rng");
        Map<Side, Recommendation> results = new EnumMap<>(Side.class);
        for (Side side : List.of(Side.T, Side.CT)) {
            SideInput input = perSide.get(side);
            if (input == null) {
                continue;
            }
            results.put(side, TeamPlanEvaluator.recommend(input.designatedIglProfile(), input.leadership(),
                    input.candidates(), input.orderedPlayers(), side, rng, input.opponentTendency()));
        }
        return results;
    }
}
