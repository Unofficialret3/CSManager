package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.DummyController;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentObserver;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTendency;
import io.github.unofficialret3.cssim.engine.igl.SiteCommitmentTracker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Runs several fresh, dependent rounds against one fixed scenario (roadmap I,
 * P9/§11.3): fixed rosters/map for the whole run, fresh round state each round,
 * {@link SiteCommitmentTendency} carried forward round to round. Matches {@code
 * BatchRunner}'s shape (static entry point, immutable report record) - this class adds
 * no decision logic of its own, it composes {@link SiteCommitmentObserver} and {@link
 * SiteCommitmentTracker} around an otherwise ordinary sequence of {@code Engine} runs.
 */
public final class SequenceRunner {

    private SequenceRunner() {
    }

    /**
     * One round's contribution to a sequence.
     *
     * @param roundIndex   this round's position within this {@link #run} call, 0-based
     * @param seed         this round's own seed ({@code run}'s {@code seed + roundIndex})
     * @param observedSite the site committed to this round, if any
     * @param selectedCtPlan actual CT selection after applying carried memory
     * @param tendencyAfter the tendency immediately after folding this round's
     *                      observation in - unchanged from the prior entry's tendency
     *                      when {@code observedSite} is empty
     */
    public record SequenceRoundEntry(int roundIndex, long seed, Optional<ZoneId> observedSite,
            SiteCommitmentTendency tendencyAfter, Optional<String> selectedCtPlan) {

        /**
         * Validates and defensively copies a round entry.
         *
         * @throws NullPointerException if {@code observedSite} or {@code tendencyAfter}
         *                              is null
         */
        public SequenceRoundEntry {
            Objects.requireNonNull(selectedCtPlan, "selectedCtPlan");
            Objects.requireNonNull(observedSite, "observedSite");
            Objects.requireNonNull(tendencyAfter, "tendencyAfter");
        }
    }

    /**
     * A full sequence run's result.
     *
     * @param rounds        one entry per round, in round order
     * @param finalTendency always {@code rounds.getLast().tendencyAfter()} - kept as
     *                      its own field for caller convenience
     */
    public record SequenceReport(List<SequenceRoundEntry> rounds, SiteCommitmentTendency finalTendency) {

        /**
         * Validates and defensively copies a sequence report.
         *
         * @throws NullPointerException     if either argument, or any element of
         *                                  {@code rounds}, is null
         * @throws IllegalArgumentException if {@code rounds} is empty
         */
        public SequenceReport {
            rounds = List.copyOf(Objects.requireNonNull(rounds, "rounds"));
            Objects.requireNonNull(finalTendency, "finalTendency");
            if (rounds.isEmpty()) {
                throw new IllegalArgumentException("rounds must not be empty");
            }
        }
    }

    /**
     * Runs {@code roundCount} fresh, dependent rounds against one fixed scenario.
     * Round indices passed to {@link SiteCommitmentTracker#observe} continue from
     * {@code startingTendency.lastUpdatedRound() + 1} (0 for a fresh {@link
     * SiteCommitmentTendency#initial}), so resuming a sequence with a different
     * observed pattern never trips {@code observe}'s strictly-increasing validation.
     * Resuming callers must also advance {@code seed} by at least the prior call's
     * {@code roundCount} - two calls with overlapping seed ranges would silently
     * replay identical rounds and fold the same observation in twice, as if it were
     * independent evidence.
     *
     * @param scenario         fixed rosters/map/weapon/weights for every round in this
     *                         run; {@code Side.CT} must have a non-blank designated
     *                         IGL, whose {@code IglProfile#adaptability()} drives every
     *                         fold
     * @param startingTendency the tendency to continue from; {@code
     *                         startingTendency.observedSide()} must be {@code Side.T} -
     *                         {@code BombPlanted} (the only signal {@link
     *                         SiteCommitmentObserver} can read) can only ever be
     *                         produced by the T side ({@code RoundState.startPlant}
     *                         requires a T planter), so a CT-observed tendency is not
     *                         obtainable from real rounds through this harness
     * @param roundCount       how many rounds to run, at least 1
     * @param seed             this run's own seed; round {@code i} (0-based within
     *                         this call) uses {@code seed + i}
     * @return one report entry per round, in order, plus the resulting tendency
     * @throws NullPointerException     if {@code scenario} or {@code startingTendency}
     *                                  is null
     * @throws IllegalArgumentException if {@code roundCount} is less than 1, if {@code
     *                                  startingTendency.observedSide()} is not {@code
     *                                  Side.T}, if {@code Side.CT} has no designated
     *                                  IGL, or if {@code scenario.map().mapId()} does
     *                                  not equal {@code startingTendency.map()}
     */
    public static SequenceReport run(Scenario scenario, SiteCommitmentTendency startingTendency,
            int roundCount, long seed) {
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(startingTendency, "startingTendency");
        if (roundCount < 1) {
            throw new IllegalArgumentException("roundCount must be at least 1, was " + roundCount);
        }
        if (!scenario.map().mapId().equals(startingTendency.map())) {
            throw new IllegalArgumentException("scenario map " + scenario.map().mapId()
                    + " does not match startingTendency map " + startingTendency.map());
        }
        if (startingTendency.observedSide() != Side.T) {
            throw new IllegalArgumentException("startingTendency must observe Side.T - BombPlanted "
                    + "(the only site-commitment signal SiteCommitmentObserver can read) can only ever "
                    + "be produced by the T side, so a " + startingTendency.observedSide()
                    + "-observed tendency is not obtainable from real rounds through this harness");
        }

        Side observingSide = Side.CT;
        Roster observingRoster = observingSide == scenario.aSide() ? scenario.a() : scenario.b();
        if (observingRoster.iglName().isBlank()) {
            throw new IllegalArgumentException("Side " + observingSide + " has no designated IGL to track with");
        }
        Roster.Member iglMember = observingRoster.players().stream()
                .filter(member -> member.name().equals(observingRoster.iglName())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Roster " + observingRoster.name()
                        + "'s iglName " + observingRoster.iglName() + " matches no member"));
        double adaptability = iglMember.iglProfile().adaptability();

        List<SequenceRoundEntry> outcomes = new ArrayList<>();
        SiteCommitmentTendency tendency = startingTendency;
        int nextTendencyRoundIndex = startingTendency.lastUpdatedRound() + 1;
        for (int i = 0; i < roundCount; i++) {
            long roundSeed = seed + i;
            var base = scenario.toRoundSetup();
            var setup = new io.github.unofficialret3.cssim.engine.core.RoundSetup(base.map(), base.weapon(), base.players(), base.roleAssignments(), base.aiWeights(), base.gameplanZoneObjectives(), scenario.tactics(Optional.of(tendency)));
            Engine engine = new Engine(setup, roundSeed);
            engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
            var roundStart = engine.advanceToNextDecisionPoint();
            var controller = new DummyController();
            engine.submit(Side.T, controller.decide(roundStart));
            engine.submit(Side.CT, controller.decide(roundStart));
            while (!engine.isFinished()) {
                engine.advanceOneTick();
            }
            Optional<ZoneId> observedSite = SiteCommitmentObserver.deriveObservedSite(engine.state().eventStream());
            if (observedSite.isPresent()) {
                tendency = SiteCommitmentTracker.observe(tendency, observedSite.get(), adaptability, nextTendencyRoundIndex);
                nextTendencyRoundIndex++;
            }
            outcomes.add(new SequenceRoundEntry(i, roundSeed, observedSite, tendency, Optional.ofNullable(engine.recommendations().get(Side.CT)).map(r -> r.selected().id())));
        }
        return new SequenceReport(List.copyOf(outcomes), tendency);
    }
}
