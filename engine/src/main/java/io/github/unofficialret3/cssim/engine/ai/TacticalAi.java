package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Carried;
import io.github.unofficialret3.cssim.engine.core.BombState;
import io.github.unofficialret3.cssim.engine.core.Defusing;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.engine.core.Dropped;
import io.github.unofficialret3.cssim.engine.core.Planted;
import io.github.unofficialret3.cssim.engine.core.Planting;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.core.RoundDriver;
import io.github.unofficialret3.cssim.engine.core.RoundRules;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.SpatialSnapshot;
import io.github.unofficialret3.cssim.engine.core.HazardKnowledge;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.tactics.UtilityObjective;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import io.github.unofficialret3.cssim.engine.utility.FlashBang;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Pathfinder;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntry;
import io.github.unofficialret3.cssim.engine.map.analysis.SiteEntryComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlas;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasRepository;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialObjectives;
import io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.TravelTimeField;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.perception.Perception;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link RoundDriver} implementing roadmap F1/F2's full Action-Set: {@link Push},
 * {@link Hold}, {@link Rotate}, {@link Fallback}, {@link Trade}, {@link Peek},
 * {@link Reposition}, {@link Plant}, {@link Defuse}, {@link PickupBomb}. Replaces
 * {@code PlaceholderAi} and F1's own first-stage {@code DisengageAi} reflex in
 * production (both remain elsewhere: {@code PlaceholderAi} as a deliberately-dumb test
 * fixture for combat-mechanic tests unrelated to tactics; {@code DisengageAi} is
 * retired outright, its exact behavior now {@link Fallback}).
 *
 * <p>Every eligible action is a real, scored candidate every decision cycle — including
 * {@link Plant}/{@link Defuse}/{@link PickupBomb}, which F1 originally hard-priority-
 * gated as "always do this the instant it's legal." That was a modeling error the user
 * caught directly: whether to plant blind or clear a site first, defuse immediately or
 * hold an angle and bait a peek, grab a dropped bomb or leave it for a teammate who's
 * actually with the group — these are judgment calls, not automatic wins just because
 * they're legal. Eligibility (can this player do this at all right now) is still a hard
 * gate in {@link #candidatesFor}; *priority* among eligible candidates is always scored
 * via {@link Consideration}s, combined by a weighted geometric mean
 * ({@link #score}) so one near-zero factor can't be diluted away by an average — this
 * project's Approach B choice for F2 (DECISIONS.md, 2026-09-09): a Consideration's
 * response-curve *shape* is a small hardcoded Java formula (same spirit as
 * {@code engine.combat.DuelModel}'s own hardcoded curve constants), while its *weight*
 * per action comes from {@code data/ai_weights.json} via {@link AiWeights}.
 *
 * <p>A chosen action is held for at least {@link #COMMIT_TICKS} before being
 * reconsidered, unless a strong trigger (damage taken, a newly-acquired combat target,
 * a bomb-state change, or a fresh death-info belief) forces an earlier re-evaluation —
 * the roadmap's own "Praktische Falle" warns that switching actions with no commitment
 * at all causes constant flip-flopping. This temporal gate is still F1's original
 * hardcoded placeholder (a flat tick count plus a fixed trigger list, not attribute- or
 * confidence-modulated) — it decides *when* to re-run the decision. Roadmap F4 covers
 * the other half named in its own title, "Hysterese / Commitment": *how* a
 * reconsideration is decided, once it happens — see {@link #STICKY_BONUS} and
 * {@link #isCurrentCommitment}.
 *
 * <p>Needs the owning {@link RoundSimulator} for belief/combat-status reads (the same
 * two-phase construction as {@code KnowledgeBasedFacing}): build this driver first,
 * construct the simulator with it, then call {@link #attachSimulator} once before the
 * first tick.
 *
 * <p><b>Roadmap F3 — decision noise.</b> {@link #score} no longer returns the raw
 * weighted-geometric-mean value: a Gaussian draw is added on top, so the highest-scoring
 * candidate isn't always the one actually chosen. This is the same shape
 * {@code engine.combat.DuelModel} already uses for duel timing —
 * {@code base + rng.nextGaussian() * sigma(...)} — reused deliberately rather than
 * invented fresh, so the engine has one noise vocabulary, not two (three noise-injection
 * points were considered for F3: this one — additive noise on the final score, matching
 * the roadmap's own wording for {@code GameSense}, "Rauschen auf Utility-Scores"; noise
 * on individual {@link Consideration} factors instead, which is more mechanistically
 * realistic but bigger and harder to validate against the DoD sweep; and softmax/
 * probabilistic selection instead of noised argmax, which is cheaper in RNG draws but
 * forks the noise model away from {@code DuelModel}'s. See {@code DECISIONS.md},
 * 2026-09-09, for the full comparison). {@link #scoreNoiseSigma} folds in three factors:
 * {@code Consistency} sets the noise floor exactly like {@code DuelModel.sigma} does for
 * duels; {@code GameSense} scales it down further (better inference, less second-
 * guessing); J-09 adds bounded public match importance to the existing numerical
 * disadvantage signal via {@link #decisionPressureOf}. Composure controls only the
 * slope of that pressure term, with 50 preserving the former flat slope. Role rules
 * and utility preferences continue to read numeric {@link #pressureOf} alone.
 *
 * <p>Consuming this noise needs its own {@link Rng} draw per scored candidate, in
 * {@link #candidatesFor}'s enumeration order — deterministic for a given seed and round
 * state (roadmap 1.1), but no longer necessarily reproducible by reasoning about
 * enumeration order alone the way a pre-F3 tie was: a coincidental exact tie between two
 * real candidates (the kind {@code DECISIONS.md}'s F2 entry documents fixing via
 * enumeration order, e.g. a stale zone history floating {@link Fallback} up to
 * {@link Push}/{@link Hold}'s level) is now broken by the same noise that makes a
 * low-{@code GameSense}, high-pressure player's judgment wobble in the first place —
 * intentional, not a regression: once real decision noise exists, "which of two
 * equally-attractive options wins" is exactly the kind of call noise should be allowed
 * to unsettle.
 *
 * <p><b>Roadmap F4 — hysteresis.</b> F3 made near-ties genuinely dangerous: every
 * reconsideration draws fresh noise per candidate, so two closely-scored actions can
 * flip every time {@link #COMMIT_TICKS} elapses instead of just once. Measured on 500
 * `arena_01` rounds at default attributes, only 4.4% of non-trigger reconsiderations
 * actually changed the chosen action — F3's noise mostly sits well inside the existing
 * commit window's margin. At `GameSense = 10, Consistency = 10` (this project's own
 * worst case), that jumps to 49.3%: roughly half of all "stable" reconsiderations for a
 * low-skill player were pure coin flips, not situational responses. {@link #chooseAction}
 * now adds {@link #STICKY_BONUS} to whichever candidate is
 * {@link #isCurrentCommitment(TacticalAction, TacticalAction) the same physical
 * commitment} as the action already in effect, before comparing — a challenger has to
 * clear the incumbent by more than that margin to win, not just noise its way past it.
 * This is the "score-margin hysteresis" approach out of three the user compared (see
 * {@code DECISIONS.md}, 2026-09-09): an adaptive commit *duration* (replace the flat
 * {@link #COMMIT_TICKS} with one computed from how decisively the previous choice won)
 * delays flip-flopping rather than removing it, and still lets a persistent near-tie
 * flip via naked noisy argmax whenever its window does expire; a "K consecutive
 * reconsiderations must agree before switching" state machine is more statistically
 * robust but needs new per-player state and stacks latency on top of the existing
 * window. The bonus, by contrast, fixes the actual comparison, is cost-neutral (same
 * number of {@link #chooseAction} calls as before it existed — {@link #COMMIT_TICKS}
 * is untouched), and gives F6's `Discipline` a one-line future hook exactly like F3 did
 * for `Composure`: `STICKY_BONUS` becomes `BASE + Discipline-scaled term` once that
 * attribute is unlocked, no new mechanism required.
 *
 * <p><b>Roadmap F5 — disposition.</b> {@link #score} no longer reads {@link #weights}
 * directly: every (action, consideration) weight lookup goes through
 * {@link DispositionBias#effectiveWeight}, which biases the shared
 * {@code data/ai_weights.json} baseline by the scored player's {@link Disposition} — the
 * left half of F6's eventual {@code finalWeights = lerp(dispositionBias, roleTarget,
 * effectiveDiscipline)} (roadmap F-B); F6 only needs to add the second lerp operand once
 * `Role`/`Discipline` exist, not rebuild this layer. Chosen (user comparison, see
 * {@code DECISIONS.md}, 2026-09-09) over adding three new disposition-reading
 * {@link Consideration}s instead — a lower-risk, lower-effort option that satisfies F5's
 * own DoD just as well, but would leave {@link #weights} untouched and give F6 nothing
 * to build on, meaning F6 would need to invent this same per-player weight-bias
 * machinery from scratch anyway — and over a hard candidate-eligibility gate (e.g. a
 * low-aggression player never even offered {@link Push}), rejected as directly
 * contradicting this project's own established "eligibility is a hard gate, priority is
 * a judgment call" rule (see the F2 entry in {@code DECISIONS.md}): a fully passive team
 * could become structurally unable to ever approach a site, even when it's obviously the
 * right call. {@code Disposition.NEUTRAL} (the default for every {@code Player} that
 * doesn't explicitly supply one) reproduces {@link #score}'s pre-F5 output bit-for-bit —
 * {@link DispositionBias} biases a small, deliberately curated set of cells, never a
 * whole action's weight row uniformly, since a uniform per-action multiplier is
 * mathematically inert in a normalized weighted mean (see that class's own doc).
 *
 * <p><b>Roadmap F6 — roles.</b> Deliberately not a weight-space mechanism like F5's:
 * a {@link RoleAssignment} (looked up in {@link #chooseAction} via {@link
 * #roleAssignments}) carries a {@link Role}, a named bundle of {@link RoleRule}s that
 * act as real "core rules" for a round rather than another scored vote — see
 * {@code DECISIONS.md}, 2026-09-09 ("F6, redesigned"), for why the roadmap's own
 * abstract {@code lerp(dispositionBias, roleTarget, effectiveDiscipline)} formula
 * (F-B) didn't survive contact with "we need a lot of roles, and role adherence should
 * feel like an instruction, not a nudge" (direct user correction during planning).
 * Each rule runs in two places: {@link RoleRule#filterCandidates} narrows
 * {@link #candidatesFor}'s output *before* any F2–F5 scoring happens, so nothing
 * downstream needs to know a role exists; {@link RoleRule#preferenceBonus} adds a
 * {@code Discipline}-scaled nudge toward the role's intended action, summed by
 * {@link #roleBonus} using the same "additive bonus before argmax" shape as
 * {@link #STICKY_BONUS}. A forbidding rule is never an unconditional gate — see
 * {@link EffectiveDiscipline#disobeyChance} for the per-reconsideration roll (one more
 * {@link Rng} draw, same fixed per-player order as F3's noise) that keeps a strongly-
 * leaning player's own {@link Disposition} able to override the rule some of the time,
 * scaled down but never to exactly zero by {@code Discipline} — the same "eligibility
 * is a hard gate, priority is a judgment call" boundary F5 already established still
 * holds: a role only ever narrows the tactical/positional candidate space, never the
 * safety-critical eligibility gates (damage-driven {@link Fallback}, bomb-timer-driven
 * {@link Plant}/{@link Defuse}) that already exist independently of any role. This
 * skeleton ships one proof role ({@code Anchor}, in {@code data/roles.json}) and two
 * reusable rule types ({@link ForbidElsewhereRule}, {@link PreferZoneRule}); the full
 * catalog (Entry, Lurker, Support, Rotation, Map Control, ...) is a deliberately
 * separate follow-up.
 *
 * <p><b>Roadmap §2.1-C — spatial destination realization.</b> The action selector above
 * still owns <em>which</em> action is chosen (same candidates, same Gaussian draws in the
 * same order); a deterministic {@link SpatialEvaluator} now owns <em>where</em> a zone
 * action is realized. At the existing review cadence (every {@link #COMMIT_TICKS} or a
 * strong trigger, at most one spatial review per player per tick) Push/Hold/Rotate/
 * Fallback/Trade, Peek's outbound leg and a carrier's staging goal score at most 32
 * bounded-discovery candidates on normalized objective, cover, angle, support, escape,
 * role, travel and spacing terms, keep a still-legal commitment unless a challenger
 * clears {@link SpatialEvaluator#SWITCH_MARGIN}, and route through one shared four-query
 * {@link RouteBudget}. Completion is reaching the selected cell, not entering the zone.
 * Post-plant, CT holds at the bomb site use the RETAKE profile (guard the planted cell or
 * stage at CT {@code SiteEntry} hold/staging cells) and T pushes use BOMB_DEFENSE (sight
 * of the planted cell from range). Plant/defuse/pickup keep their exact targets and
 * locks. After ordinary scoring, a feasible defuse deterministically overrides the noisy
 * winner when it is urgent ({@link #DEFUSE_SAFETY_MARGIN_TICKS}) or uncontested (no
 * enemy alive, a public count); see {@code
 * applyObjectiveDeadline}. Every review is cached immutably for {@code SpatialSnapshot}
 * diagnostics and never recomputed on read.
 *
 * <p><b>Roadmap §2.1-D — route policy.</b> Every tactical movement — zone realization and
 * its re-paths, both Peek legs, Reposition, plant, defuse and pickup — plans its route
 * through one entry point ({@code planRoute}) backed by {@link RoutePolicy}: a direct
 * corridor and, when that corridor is exposed to the permitted threat reference, at most
 * one risk-aware corridor (cost = time + nonnegative static exposure), both drawn from the
 * same per-player four-query {@link RouteBudget}. The risk-aware corridor is used only if
 * it is meaningfully safer, a bounded detour and still meets the objective deadline
 * (fuse for CTs after a plant, round clock for the carrier); otherwise the direct one.
 * A followed route is retained until its destination changes or a review finds a
 * route-level invalidation (changed threat reference, or a deadline the risk-aware
 * corridor would now miss). No randomness, no variety detours, no hidden information.
 */
public final class TacticalAi implements RoundDriver {

    /** Minimum ticks a chosen action is held before being reconsidered, absent a strong
     *  trigger. Still F1's original placeholder — a flat count, not attribute- or
     *  confidence-modulated; F4's own contribution is {@link #STICKY_BONUS}, not this. */
    static final int COMMIT_TICKS = 30;
    /** How long a {@link Peek} holds at the neighboring zone's boundary before returning. */
    static final int PEEK_HOLD_TICKS = 20;
    /** Minimum ticks between two {@link Peek}s by the same player — an eligibility gate,
     *  not scored: physically not ready to peek again immediately. */
    static final int PEEK_COOLDOWN_TICKS = 60;
    /** Minimum ticks between two {@link Reposition}s by the same player — an eligibility
     *  gate, not scored, for the same reason as {@link #PEEK_COOLDOWN_TICKS}. */
    static final int REPOSITION_COOLDOWN_TICKS = 90;
    /** Score floor for any single {@link Consideration} factor in {@link #score}, so one
     *  weak-but-nonzero-weight consideration can't collapse an otherwise strong
     *  candidate to exactly zero — e.g. {@link Peek} having no specific belief lead
     *  (a common, unremarkable case) shouldn't be scored as if it were disqualified the
     *  way an actually-zero {@code informationUrgency} would be. Placeholder. */
    static final double MIN_FACTOR = 0.1;

    /** Score-noise σ floor at {@code Consistency = 100} — even a metronomic player
     *  retains some residual decision noise. Same role as {@code DuelModel.SIGMA_BASE_MS},
     *  own constant since the score scale (roughly {@link #MIN_FACTOR}–1.0) has nothing
     *  to do with duel timing's millisecond scale. Placeholder, pending D6/G3. */
    static final double SCORE_SIGMA_BASE = 0.02;
    /** Extra σ added at {@code Consistency = 0}, on top of {@link #SCORE_SIGMA_BASE} —
     *  same shape as {@code DuelModel.SIGMA_SCALE_MS}. Placeholder. */
    static final double SCORE_SIGMA_SCALE = 0.20;
    /** Same shape exponent as {@code DuelModel.SIGMA_EXPONENT}; kept separate in case the
     *  two curves ever need to diverge. Placeholder. */
    static final double SCORE_SIGMA_EXPONENT = 2.0;
    /** Multiplier floor on {@code Consistency}'s baseline σ at {@code GameSense = 100} —
     *  a flawless read still carries some judgment noise, it doesn't vanish. At
     *  {@code GameSense = 0} the multiplier is 1 (no reduction at all). Placeholder. */
    static final double GAME_SENSE_NOISE_FLOOR = 0.4;
    /** Neutral Composure's uncalibrated pressure slope; kept internal so all consumers
     * use the single score-noise formula rather than applying a second multiplier. */
    static final double PRESSURE_SIGMA_SLOPE = 0.15;
    /** Canonical decision-pressure behavior identity, including numerical policy content. */
    public static final String PRESSURE_POLICY = io.github.unofficialret3.cssim.engine.core.RoundPressureContext.POLICY
            + ";sigma=legacyBaseline+pressure*" + PRESSURE_SIGMA_SLOPE + "*(2-composure/50);draws=unchanged";
    /** Roadmap F4's hysteresis bonus: added to a candidate's noised score in
     *  {@link #chooseAction} when it matches the player's currently-committed action
     *  (see {@link #isCurrentCommitment}), so a challenger has to clear the incumbent by
     *  more than this margin to win, not just edge it out on a fresh noise draw. Sized to
     *  comfortably dominate F3's noise for a typical player (whose σ, see
     *  {@link #scoreNoiseSigma}, sits close to {@link #SCORE_SIGMA_BASE}) while still
     *  losing to the kind of real, decisive gap a genuine situational change produces —
     *  and, deliberately, to only partially dampen the most extreme low-{@code
     *  GameSense}/{@code Consistency} rosters, whose σ can exceed it: F3 exists so those
     *  players behave more erratically, and F4 should reduce needless flip-flopping
     *  without erasing that differentiation entirely. Placeholder, pending D6/G3. */
    static final double STICKY_BONUS = 0.15;

    /** Unsourced placeholder, pending Block D6/G3 calibration, matching this file's
     * existing constants' status (roadmap I, P4): the PreferZoneRule bonus a gameplan
     * call gets for a player whose F6 role doesn't already define one for this action. */
    private static final double CALL_PREFER_BONUS = 0.3;

    /** Placeholder per-round smoke carry limit (roadmap H4) — matches the carry limit
     *  already recorded, unverified, in {@code data/weapon-sources.md}; Block J's real
     *  economy/purchasing doesn't exist yet, so every player simply starts each round
     *  with this many, no buy decision involved. */
    static final int SMOKES_PER_ROUND = 1;
    /** Same placeholder treatment as {@link #SMOKES_PER_ROUND}, for flashbangs. */
    static final int FLASHES_PER_ROUND = 2;

    /** Roadmap §2.1-C objective deadline: extra ticks of slack an urgent-defuse check
     *  keeps beyond actual travel, defuse duration and the next-review window, so the
     *  last-chance review still leaves a small real margin. Placeholder, like this
     *  file's other timing constants. */
    static final int DEFUSE_SAFETY_MARGIN_TICKS = 10;
    /** Minimum straight-line distance (cells) a {@link Reposition} target keeps from the
     *  player's current cell when any such alternative exists — a reposition is a real
     *  change of angle, not a one-step shuffle. */
    static final double REPOSITION_MIN_CELLS = 3.0;
    /** A route finalist whose actual path is longer than this factor times its
     *  straight-line estimate (plus {@link #DETOUR_SLACK_CELLS}) triggers one runner-up
     *  route check within the shared four-query budget. */
    static final double DETOUR_FACTOR = 1.5;
    /** Absolute slack for {@link #DETOUR_FACTOR}, so short routes never count as detours. */
    static final double DETOUR_SLACK_CELLS = 2.0;
    /** Maximum retake critical anchors (CT {@code SiteEntry} hold/staging cells) kept per
     *  site — well under discovery's 32-candidate capacity. */
    static final int MAX_RETAKE_ANCHORS = 8;

    private enum PeekPhase { GOING_OUT, HOLDING, RETURNING }

    /** Mutable per-player runtime state; mirrors {@code RoundSimulator}'s own private
     *  {@code FireState} pattern — a value-type {@link TacticalAction} plus whatever
     *  bookkeeping executing it needs. */
    private static final class Execution {
        private TacticalAction action;
        private int committedAtTick;
        private PeekPhase peekPhase;
        private int peekHoldUntilTick;
        /** This tick's shared four-query route budget (roadmap §2.1 clarification). */
        private RouteBudget budget;
        private int budgetTick = Integer.MIN_VALUE;
        /** Coalesces spatial reviews: at most one per player per tick. */
        private int lastSpatialReviewTick = Integer.MIN_VALUE;
        /** The urgent-defuse deadline check's route, reused by this tick's defuse pursuit
         *  so the same path is not searched twice. */
        private List<GridPosition> defusePath;
        private int defusePathTick = Integer.MIN_VALUE;
    }

    /** A durable destination commitment, separate from movement state (the old {@link
     *  #destinations} map only tracks an in-flight path end). {@code key} is profile,
     *  zone and public objective version; a new key invalidates the commitment. */
    private record SpatialCommitment(String key, ZoneId zone, int cellId, int sinceTick, int stickyUntilTick) {
    }

    /** The cached, immutable result of one spatial review, retained for diagnostics and
     *  for reposition alternatives; never recomputed on read. */
    private record SpatialDecision(ZoneId zone, List<SpatialEvaluator.Scored> scored,
            List<SpatialSnapshot.Candidate> candidates, SpatialSnapshot.Review review) {
    }

    /** The outcome of one destination review: the chosen cell (or -1) and, when a route
     *  was already planned for it this review, that route-policy plan; {@code replanned}
     *  marks a route-level invalidation of an unchanged destination (roadmap §2.1-D),
     *  the only case where a fresh plan replaces a route the mover is already following. */
    private record ReviewOutcome(int cellId, RoutePolicy.Plan plan, boolean replanned) {
    }

    /** The route a player's mover is currently following (roadmap §2.1-D commitment):
     *  retained until its destination changes or a meaningful route-level invalidation
     *  (a changed permitted threat reference, a new own-team smoke over the remaining
     *  route, or an objective deadline the committed risk-aware corridor would now miss)
     *  — never re-searched merely because a review ran. {@code ownSmokes} are the throw
     *  ids of own-team smokes the committed plan already priced. */
    private record RouteCommitment(GridPosition destination, RoutePolicy.Kind kind, String threatKey,
            List<Integer> ownSmokes) {
    }

    /** A destination commitment whose last review found no legal routed destination:
     *  its key is kept so identical invalidations coalesce until the next ordinary review
     *  (roadmap §2.1 clarification), instead of re-reviewing every tick. */
    private static final int STOPPED = -1;

    /** Result of the §2.1-C urgent-defuse deadline check. */
    private record DefuseDeadline(boolean feasible, boolean urgent, String trace) {
    }

    private final GridMap map;
    private final List<Player> players;
    private final List<Player> ordered;
    private final ZoneId siteA;
    private final ZoneId siteB;
    private final AiWeights weights;
    private final Rng rng;
    private final Map<PlayerId, RoleAssignment> roleAssignments;
    // Lookup-only: iteration order is not guaranteed stable, do not rely on it.
    private final Map<PlayerId, UtilityObjective> gameplanUtilityObjectives;
    private final Map<PlayerId, RoleRule> utilityCallRules = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> receivedZoneGoals = new LinkedHashMap<>();
    private final Map<PlayerId, Execution> executions = new LinkedHashMap<>();
    private final Map<PlayerId, Double> facing = new LinkedHashMap<>();
    private final Map<PlayerId, Position> lastPosition = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> currentZone = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> previousZone = new LinkedHashMap<>();
    private final Map<PlayerId, ZoneId> lastSiteChoice = new LinkedHashMap<>();
    /** Teammate destinations avoid choosing identical stopping cells; no movement collision is implied. */
    private final Map<PlayerId, GridPosition> destinations = new LinkedHashMap<>();
    private final Map<PlayerId, Double> lastHealth = new LinkedHashMap<>();
    private final Map<PlayerId, Boolean> hadTargetLastTick = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastPeekTick = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> lastRepositionTick = new LinkedHashMap<>();
    /** Roadmap H4: how many smokes/flashes this player has left to throw this round -
     *  {@link #SMOKES_PER_ROUND}/{@link #FLASHES_PER_ROUND} at construction, decremented
     *  by {@link #executeThrowSmoke}/{@link #executeThrowFlash}, never replenished
     *  (no economy exists yet - Block J). */
    private final Map<PlayerId, Integer> smokesRemaining = new LinkedHashMap<>();
    private final Map<PlayerId, Integer> flashesRemaining = new LinkedHashMap<>();
    /** Current decision's expected resource value, separate from preference weights. */
    private final Map<TacticalAction, Double> utilityValues = new LinkedHashMap<>();
    /** Own-team executed throws suppress redundant spending, including during flight. */
    private final List<UtilityPlanner.Reservation> utilityReservations = new ArrayList<>();
    /** Immutable-map sample cache avoids scanning the full map on every decision. */
    private final Map<ZoneId, List<GridPosition>> utilityZoneSamples = new LinkedHashMap<>();
    private Class<? extends BombState> lastBombStateClass;
    private RoundSimulator simulator;
    /** Roadmap §2.1-C spatial state. Lazily resolved from the process-wide immutable
     *  atlas repository on first use (deterministic: a cache hit or a rebuild yield the
     *  same atlas), so constructing a driver stays cheap for callers that never move. */
    private SpatialEvaluator spatialEvaluator;
    private final Map<PlayerId, SpatialCommitment> spatialCommitments = new LinkedHashMap<>();
    private final Map<PlayerId, SpatialDecision> spatialDecisions = new LinkedHashMap<>();
    /** Roadmap §2.1-D route policy, created alongside {@link #spatialEvaluator}. */
    private RoutePolicy routePolicy;
    private final Map<PlayerId, RouteCommitment> routeCommitments = new LinkedHashMap<>();
    /** Latest route-policy plan per player, cached immutably for diagnostics only. */
    private final Map<PlayerId, SpatialSnapshot.RoutePlan> routePlans = new LinkedHashMap<>();
    /** This tick's objective-deadline override trace per player, kept apart from scores. */
    private final Map<PlayerId, String> objectiveOverrides = new LinkedHashMap<>();
    /** Process-wide bounded cache of CT retake anchors: pure static geometry, keyed by
     *  the atlas's canonical geometry hash and site, immutable values, deterministic
     *  eviction — a hit or miss never changes a result, only the work done. Guarded by
     *  its own monitor because batch runs independent matches in parallel. */
    private static final int RETAKE_ANCHOR_CACHE_LIMIT = 64;
    private static final LinkedHashMap<String, List<Integer>> RETAKE_ANCHOR_CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Integer>> eldest) {
            return size() > RETAKE_ANCHOR_CACHE_LIMIT;
        }
    };
    /** Test/diagnostic counter: the most route queries any single player-tick spent. */
    private int maxRouteQueriesObserved;

    /**
     * Creates the execution state every player needs.
     *
     * @param map     the map being played
     * @param players every player in the round, in any order
     * @param siteA   one bomb site zone
     * @param siteB   the other bomb site zone
     * @param weights per-action, per-{@link Consideration} weights (roadmap F2),
     *                typically loaded from {@code data/ai_weights.json}
     * @param rng     the match's single RNG instance (roadmap 1.1), used to draw this
     *                round's decision noise (roadmap F3, see {@link #score}) and each
     *                {@link RoleRule}'s disobedience roll (roadmap F6)
     * @throws NullPointerException if {@code rng} is null
     */
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB, AiWeights weights, Rng rng) {
        this(map, players, siteA, siteB, weights, rng, Map.of());
    }

    /**
     * Creates the execution state every player needs, with role assignments (roadmap
     * F6) — a player absent from {@code roleAssignments} plays with no role at all
     * (F5's {@link Disposition}-biased scoring only, unchanged from before F6).
     *
     * @param map             the map being played
     * @param players         every player in the round, in any order
     * @param siteA           one bomb site zone
     * @param siteB           the other bomb site zone
     * @param weights         per-action, per-{@link Consideration} weights (roadmap F2),
     *                        typically loaded from {@code data/ai_weights.json}
     * @param rng             the match's single RNG instance (roadmap 1.1)
     * @param roleAssignments this round's role assignments, keyed by player — supplied
     *                        externally (batch/viewer/tests today, {@code I6}'s IGL-AI
     *                        later, roadmap F-E); need not cover every player
     * @throws NullPointerException if {@code rng} or {@code roleAssignments} is null
     */
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB, AiWeights weights, Rng rng,
                       Map<PlayerId, RoleAssignment> roleAssignments) {
        this(map, players, siteA, siteB, weights, rng, roleAssignments, Map.of(), Map.of());
    }

    /**
     * Creates the execution state every player needs, with role assignments (roadmap
     * F6) and gameplan objectives (roadmap I, P3/P4) — a player absent from either map
     * plays exactly as before either existed.
     *
     * @param map                       the map being played
     * @param players                   every player in the round, in any order
     * @param siteA                     one bomb site zone
     * @param siteB                     the other bomb site zone
     * @param weights                   per-action, per-{@link Consideration} weights
     * @param rng                       the match's single RNG instance (roadmap 1.1)
     * @param roleAssignments           this round's role assignments, keyed by player
     * @param gameplanZoneObjectives    a bound player's fixed zone objective (roadmap
     *                                  I, P3/P4); merged into their effective {@link
     *                                  RoleAssignment} at construction — see {@link
     *                                  #applyGameplanZoneCall}, also callable again at
     *                                  runtime (roadmap I, P6) — so a call is a
     *                                  Discipline-gated judgment, not a hard rule;
     *                                  need not cover every player
     * @param gameplanUtilityObjectives a bound player's requested utility priority
     *                                  (roadmap I, §4.4); read by {@link
     *                                  #addUtilityCandidates} — need not cover every
     *                                  player
     * @throws NullPointerException if {@code rng}, {@code roleAssignments}, {@code
     *                                gameplanZoneObjectives} or {@code
     *                                gameplanUtilityObjectives} is null, or if
     *                                {@code roleAssignments} or {@code
     *                                gameplanUtilityObjectives} contains a null key
     *                                or value
     * @throws IllegalArgumentException if a {@code gameplanZoneObjectives} key is not
     *                                   one of {@code players}
     */
    public TacticalAi(GridMap map, List<Player> players, ZoneId siteA, ZoneId siteB, AiWeights weights, Rng rng,
                       Map<PlayerId, RoleAssignment> roleAssignments,
                       Map<PlayerId, ZoneId> gameplanZoneObjectives,
                       Map<PlayerId, UtilityObjective> gameplanUtilityObjectives) {
        this.map = map;
        this.players = players;
        this.ordered = players.stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        this.siteA = siteA;
        this.siteB = siteB;
        this.weights = weights;
        this.rng = Objects.requireNonNull(rng, "rng");
        this.roleAssignments = copyRejectingNulls(roleAssignments, "roleAssignments");
        this.gameplanUtilityObjectives = copyRejectingNulls(gameplanUtilityObjectives, "gameplanUtilityObjectives");
        // No RNG is consumed anywhere in this loop, and each entry's effect
        // (applyGameplanZoneCall mutates exactly one player's own roleAssignments
        // entry) is fully independent of every other entry's PlayerId key - so
        // iterating gameplanZoneObjectives in whatever order its caller happens to
        // supply is safe: no downstream result depends on cross-entry ordering.
        for (Map.Entry<PlayerId, ZoneId> entry : Objects.requireNonNull(gameplanZoneObjectives, "gameplanZoneObjectives").entrySet()) {
            applyGameplanZoneCall(entry.getKey(), entry.getValue());
        }
        for (Player player : players) {
            executions.put(player.id(), new Execution());
            facing.put(player.id(), 0.0);
            lastPosition.put(player.id(), player.mover().position());
            lastHealth.put(player.id(), player.health());
            hadTargetLastTick.put(player.id(), false);
            lastPeekTick.put(player.id(), Integer.MIN_VALUE / 2);
            lastRepositionTick.put(player.id(), Integer.MIN_VALUE / 2);
            smokesRemaining.put(player.id(), SMOKES_PER_ROUND);
            flashesRemaining.put(player.id(), FLASHES_PER_ROUND);
        }
        for (Player player : ordered) {
            var goal=this.gameplanUtilityObjectives.get(player.id());
            if(goal!=null) applyGameplanUtilityCall(player.id(),Optional.of(goal));
        }
    }

    /**
     * Copies {@code source} into a fresh, insertion-order-preserving {@link
     * LinkedHashMap}, eagerly rejecting a null key or value exactly like {@link
     * Map#copyOf} does — the constructor above switched these two fields from a
     * {@code Map.copyOf} view to a plain {@code LinkedHashMap} (so they can be
     * mutated later, e.g. by {@link #applyGameplanZoneCall}), which otherwise would
     * have silently dropped {@code Map.copyOf}'s eager null rejection and let a null
     * key/value construct successfully only to fail later, confusingly, at first use.
     *
     * @param source the map to copy
     * @param name   the parameter name to report in a thrown exception
     * @param <K>    the map's key type
     * @param <V>    the map's value type
     * @return a new, independent {@link LinkedHashMap} with {@code source}'s entries,
     *         in {@code source}'s own iteration order
     * @throws NullPointerException if {@code source}, or any key or value it
     *                               contains, is null
     */
    private static <K, V> Map<K, V> copyRejectingNulls(Map<K, V> source, String name) {
        Objects.requireNonNull(source, name);
        Map<K, V> copy = new LinkedHashMap<>();
        for (Map.Entry<K, V> entry : source.entrySet()) {
            copy.put(Objects.requireNonNull(entry.getKey(), () -> name + " must not contain a null key"),
                    Objects.requireNonNull(entry.getValue(), () -> name + " must not contain a null value"));
        }
        return copy;
    }

    /**
     * Applies a gameplan zone call to one player at runtime (roadmap I, P4/P6):
     * rebinds their effective {@link RoleAssignment}'s zone to {@code newZone} —
     * retargeting any of that role's own rules that read {@link RoleAssignment#zone()}
     * dynamically (e.g. an {@code Anchor}'s own {@link ForbidElsewhereRule}/{@link
     * PreferZoneRule}) — and ensures {@link InjectZoneCandidateRule}/{@link
     * ForbidElsewhereRule}/{@link PreferZoneRule} exist for whichever single action
     * ({@code Push} for a T-side player, {@code Hold} for a CT-side player — {@link
     * #candidatesFor} never generates the other for that side) the player's side
     * actually offers, added only if the role doesn't already define one for that
     * action. Called once per bound player at construction (roadmap I, P4/P5) and
     * again by {@code engine.ai.GameplanPhaseExecutor} on every call delivery
     * (roadmap I, P6) — the same merge either way.
     *
     * @param player  the player to rebind
     * @param newZone the zone to rebind them to
     * @throws NullPointerException     if either argument is null
     * @throws IllegalArgumentException if {@code player} is not in this round's
     *                                  player list
     */
    void applyGameplanZoneCall(PlayerId player, ZoneId newZone) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(newZone, "newZone");
        receivedZoneGoals.put(player,newZone);
        Side side = players.stream().filter(p -> p.id().equals(player)).findFirst().map(Player::side)
                .orElseThrow(() -> new IllegalArgumentException(player + " is not in this round's player list"));
        String actionName = side == Side.T ? "Push" : "Hold";
        RoleAssignment existing = roleAssignments.get(player);
        Role baseRole = existing != null ? existing.role() : new Role("GameplanCall", List.of());
        roleAssignments.put(player, new RoleAssignment(withCallMechanicRules(baseRole, actionName), Optional.of(newZone)));
        Execution exec=executions.get(player); if(exec!=null) exec.action=null;
    }

    /** Applies a received authored role and zone through the same call rules.
     * @param player recipient
     * @param slot received slot
     * @param catalog validated role content
     * @throws IllegalArgumentException for an unknown role/player
     */
    public void applyGameplanSlot(PlayerId player, io.github.unofficialret3.cssim.engine.tactics.GameplanSlot slot, RoleCatalog catalog) {
        if(!slot.role().isBlank()) roleAssignments.put(player,RoleAssignment.pinnedTo(catalog.require(slot.role()),slot.zoneObjective()));
        applyGameplanZoneCall(player,slot.zoneObjective());
        applyGameplanUtilityCall(player,slot.utilityObjective());
    }

    /**
     * Applies a gameplan utility call to one player at runtime (roadmap I, P6):
     * replaces their requested utility priority, or clears it if {@code newObjective}
     * is empty (a phase with no utility request for their slot).
     *
     * @param player       the player to update
     * @param newObjective the new utility priority, or {@link Optional#empty()} to
     *                     clear it
     * @throws NullPointerException if either argument is null
     */
    public void applyGameplanUtilityCall(PlayerId player, Optional<UtilityObjective> newObjective) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(newObjective, "newObjective");
        var assignment=roleAssignments.get(player);
        var rules=new ArrayList<RoleRule>(assignment==null ? List.of() : assignment.role().rules());
        var oldRule=utilityCallRules.remove(player);
        if(oldRule!=null) rules.removeIf(r -> r==oldRule);
        newObjective.ifPresent(goal -> {
            RoleRule rule=new PreferActionRule(goal.kind()==UtilityKind.SMOKE ? "ThrowSmoke" : "ThrowFlash",0.35);
            utilityCallRules.put(player,rule); rules.add(rule);
        });
        if(assignment!=null || !rules.isEmpty()) roleAssignments.put(player,new RoleAssignment(
                new Role(assignment==null ? "UtilityCall" : assignment.role().name(),rules),assignment==null ? Optional.empty() : assignment.zone()));
        Execution exec=executions.get(player);
        if(exec!=null) exec.action=null;
        if (newObjective.isPresent()) {
            gameplanUtilityObjectives.put(player, newObjective.get());
        } else {
            gameplanUtilityObjectives.remove(player);
        }
    }

    /**
     * Ensures {@code base}'s rule list carries {@link InjectZoneCandidateRule}/{@link
     * ForbidElsewhereRule}/{@link PreferZoneRule} for {@code actionName} alone (the one
     * action the bound player's side actually offers — see {@link
     * #applyGameplanZoneCall}), deduplicated by rule type and action name — a
     * role that already defines one for that action keeps its own (e.g. its own
     * governing {@link DispositionAxis} or bonus), never getting a second,
     * call-specific instance alongside it.
     *
     * @param base       the role to augment
     * @param actionName {@code "Push"} or {@code "Hold"} - the single action to ensure
     *                   mechanic rules for
     * @return a role with the same name and every original rule, plus whichever of the
     *         three call-mechanic rules for {@code actionName} were missing
     */
    private static Role withCallMechanicRules(Role base, String actionName) {
        List<RoleRule> rules = new ArrayList<>(base.rules());
        if (rules.stream().noneMatch(rule -> unwrap(rule) instanceof InjectZoneCandidateRule inject
                && inject.actionName().equals(actionName))) {
            rules.add(new InjectZoneCandidateRule(actionName));
        }
        if (rules.stream().noneMatch(rule -> unwrap(rule) instanceof ForbidElsewhereRule forbid
                && forbid.actionName().equals(actionName))) {
            rules.add(new ForbidElsewhereRule(actionName, DispositionAxis.INDEPENDENCE, false));
        }
        if (rules.stream().noneMatch(rule -> unwrap(rule) instanceof PreferZoneRule prefer
                && prefer.actionName().equals(actionName))) {
            rules.add(new PreferZoneRule(actionName, CALL_PREFER_BONUS));
        }
        return new Role(base.name(), rules);
    }

    /** Unwraps a {@link ConditionalRule} down to the rule it gates, so a dedup check by
     *  rule type still recognizes a role's own conditionally-gated rule (e.g. an
     *  {@code Anchor}'s conditional {@code forbidElsewhere}) as "already defined." */
    private static RoleRule unwrap(RoleRule rule) {
        return rule instanceof ConditionalRule conditional ? unwrap(conditional.rule()) : rule;
    }

    /**
     * Releases this round's static-geometry memo caches (spatial zone indexes and route
     * risk fields) once the round is over. The engine calls this after it observes the
     * round end; an ended round's driver is never ticked again, but it stays reachable
     * from its engine (after the match, for as long as the finished match is kept), so
     * without this its caches would stay in memory with it. Memory only: both caches
     * hold pure functions of immutable static data, so any later lookup rebuilds
     * identical values. Retained decisions, route plans and every other diagnostic are
     * kept; no RNG is consumed and no decision state changes. Safe to call more than once.
     */
    public void releaseRoundCaches() {
        if (spatialEvaluator != null) spatialEvaluator.clearIndexCache();
        if (routePolicy != null) routePolicy.clearRiskFields();
    }

    /**
     * Completes this driver's two-phase construction: supplies the {@link RoundSimulator}
     * that owns this round, so {@link #advanceOneTick} can read combat status and belief
     * state from it (needed for {@link Trade}, {@link Rotate}, {@link Peek}, and the
     * "just acquired a target" strong trigger). Must be called exactly once, after the
     * simulator is constructed with this driver and before the first
     * {@code advanceOneTick} call. Calling {@code advanceOneTick} beforehand is not an
     * error — those situational actions just never trigger until this is called.
     *
     * @param simulator the round's simulator
     * @throws NullPointerException if {@code simulator} is null
     */
    public void attachSimulator(RoundSimulator simulator) {
        this.simulator = Objects.requireNonNull(simulator, "simulator");
    }

    /**
     * {@inheritDoc}
     * @param playerId the player to look up
     * @return this player's movement-derived facing, in degrees — a fallback for
     *         whichever facing decorator wraps this driver, mirroring how
     *         {@code PlaceholderAi} derives its own
     */
    @Override
    public double facingDegrees(PlayerId playerId) {
        return facing.get(playerId);
    }

    /**
     * Re-evaluates and executes every living player's tactical action for one tick.
     *
     * @param round the round to act within
     */
    @Override
    public void advanceOneTick(RoundState round) {
        int now = simulator != null ? simulator.currentTick() : 0;
        PlayerId bombFetcher = designatedBombFetcher(round);
        BombState bombState = round.bomb().state();
        boolean bombStateChanged = lastBombStateClass != null && !lastBombStateClass.equals(bombState.getClass());
        lastBombStateClass = bombState.getClass();

        for (Player player : ordered) {
            if (!player.alive() && gameplanUtilityObjectives.containsKey(player.id())) {
                simulator.recordTactic(player.side(),player.id(),io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.REQUEST_CANCELLED,"thrower dead");
                applyGameplanUtilityCall(player.id(),Optional.empty());
            }
            if (!player.alive() || round.isImmobilized(player.id())) {
                // Real CS allows neither moving nor shooting while planting/defusing, and
                // neither can be voluntarily cancelled - there's nothing to decide or do
                // until it resolves (or death interrupts it, handled by RoundState itself).
                continue;
            }
            Execution exec = executions.get(player.id());
            if (!player.mover().isMoving()) destinations.remove(player.id());
            boolean strongTrigger = detectStrongTrigger(player, bombStateChanged, now);
            boolean dueForReview = exec.action == null || strongTrigger || now - exec.committedAtTick >= COMMIT_TICKS;
            if (dueForReview) {
                commit(exec, chooseAction(player, round, bombFetcher, now, exec.action), now);
            }
            execute(player, exec, round, now, dueForReview);
            player.mover().advanceOneTick();
        }

        for (Player player : ordered) {
            if (!player.alive()) {
                continue;
            }
            trackZone(player);
            updateFacing(player);
            lastHealth.put(player.id(), player.health());
            hadTargetLastTick.put(player.id(),
                    simulator != null && simulator.combatStatusOf(player.id()).target() != null);
        }
    }

    // ---- Decision --------------------------------------------------------------------

    private TacticalAction chooseAction(Player player, RoundState round, PlayerId bombFetcher, int now, TacticalAction committed) {
        List<TacticalAction> candidates = candidatesFor(player, round, bombFetcher, now);
        RoleAssignment assignment = roleAssignments.get(player.id());
        List<TacticalAction> beforeRules = List.copyOf(candidates);
        if (assignment != null) {
            TacticalContext ctx = new TacticalContext(player, round, map, simulator, now);
            for (RoleRule rule : assignment.role().rules()) {
                candidates = rule.filterCandidates(candidates, assignment, ctx, rng);
            }
        }
        TacticalAction best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (TacticalAction candidate : candidates) {
            double candidateScore = score(candidate, player, round, now);
            if (isCurrentCommitment(candidate, committed)) {
                candidateScore += STICKY_BONUS;
            }
            double preference = roleBonus(candidate, assignment, player, round, now);
            // A utility-focused role favors useful throws; it does not invent an opportunity.
            candidateScore += preference > 0 ? preference * utilityValues.getOrDefault(candidate, 1.0) : preference;
            if (candidateScore > bestScore) {
                bestScore = candidateScore;
                best = candidate;
            }
        }
        best = applyObjectiveDeadline(player, round, now, beforeRules, best);
        if (best instanceof Peek) {
            lastPeekTick.put(player.id(), now);
        }
        if (best instanceof Reposition reposition) {
            lastRepositionTick.put(player.id(), now);
            commitReposition(player, round, reposition.cell(), now);
        }
        traceUtilityDecision(player, beforeRules, candidates, best);
        return relabelIfSwitchingSites(player, best);
    }

    /**
     * Roadmap §2.1-C urgent-defuse rule, applied only after every existing candidate has
     * already been scored with its normal Gaussian draw (so RNG consumption is exactly
     * unchanged): when the already-legal {@link Defuse} candidate exists in the
     * pre-role-rule list (a received staging goal or role filter cannot veto it) and the
     * deadline test says this review is the last safe chance, Defuse deterministically
     * replaces the noisy winner. A finite score bonus would not do: Gaussian noise is
     * unbounded. No candidate is added, no draw is made and no review is scheduled; an
     * infeasible deadline is traced, not forced.
     *
     * <p>The same feasibility-gated replacement also applies, with an {@code
     * "uncontested-defuse"} trace, while the bomb is {@link Planted} and no enemy is alive
     * (the public living count: kill feed/scoreboard). Defuse's ordinary considerations
     * weigh the risk of committing to an uninterruptible defuse early ({@link
     * FuseUrgencyConsideration}: "there is still time to clear first"; {@link
     * TeammatesCoveringConsideration}: "nobody covers me") — judgments that only mean
     * something while an enemy can still interrupt. With none left, their floored
     * factors still capped Defuse far below a sticky retake Hold, so a lone CT could
     * stand next to the bomb until the deadline window (Map3-BO1, seed 210102). This is
     * a second trigger into the one override, not a second mechanism: it reuses the
     * deadline check (and its route, which the defuse pursuit reuses) and never
     * pre-empts the urgent trace.
     *
     * @param player      the deciding player
     * @param round       the round
     * @param now         the current tick
     * @param legal       the candidate list before role/call rule filtering
     * @param ordinary    the ordinary Gaussian-scored winner
     * @return {@code ordinary}, or the legal Defuse candidate under an urgent or
     *         uncontested override
     */
    private TacticalAction applyObjectiveDeadline(Player player, RoundState round, int now,
            List<TacticalAction> legal, TacticalAction ordinary) {
        objectiveOverrides.remove(player.id());
        if (ordinary instanceof Defuse) {
            return ordinary;
        }
        TacticalAction defuse = legal.stream().filter(Defuse.class::isInstance).findFirst().orElse(null);
        if (defuse == null) {
            return ordinary;
        }
        DefuseDeadline deadline = defuseDeadline(player, round, now);
        if (deadline.feasible() && deadline.urgent()) {
            objectiveOverrides.put(player.id(), "urgent-defuse over " + actionName(ordinary) + ": " + deadline.trace());
            return defuse;
        }
        if (deadline.feasible() && round.bomb().state() instanceof Planted && noEnemyAlive(player, round)) {
            objectiveOverrides.put(player.id(), "uncontested-defuse over " + actionName(ordinary)
                    + ": livingEnemies=0 " + deadline.trace());
            return defuse;
        }
        if (!deadline.feasible()) {
            objectiveOverrides.put(player.id(), "defuse-deadline-infeasible: " + deadline.trace());
        }
        return ordinary;
    }

    /** Whether the public living count shows no enemy of {@code player} left — the only
     *  information the uncontested-defuse trigger reads (no belief or hidden position). */
    private static boolean noEnemyAlive(Player player, RoundState round) {
        return round.livingPlayers(player.side() == Side.T ? Side.CT : Side.T).isEmpty();
    }

    /**
     * The urgent-defuse deadline test: actual continuous-position route travel to the
     * public planted cell (one A* through this tick's shared budget), plus this player's
     * own defuse duration and one start tick, must fit inside the remaining fuse
     * (feasible); it is urgent once waiting up to one more ordinary review ({@link
     * #COMMIT_TICKS}) plus {@link #DEFUSE_SAFETY_MARGIN_TICKS} could miss the deadline.
     *
     * <p>Travel uses the <em>direct</em> (time-only) corridor: feasibility asks whether the
     * objective can still be reached at all, so a safer detour must never make a feasible
     * defuse look infeasible (roadmap §2.1-D "select direct routes when safer
     * alternatives would fail"). Ordering invariant: this runs inside the action review,
     * before any execution-phase movement, so it is the player's first route query of
     * the tick and the fresh four-query budget cannot refuse it. A refusal is nevertheless
     * kept distinct from a genuine absence of route (Task 3 review finding): it is never
     * reported as infeasible, only estimated from atlas reachability and an octile travel
     * lower bound and treated as urgent, so an exhausted budget can only ever pull the
     * override earlier, never suppress it.
     */
    private DefuseDeadline defuseDeadline(Player player, RoundState round, int now) {
        if (!(round.bomb().state() instanceof Planted planted)) {
            return new DefuseDeadline(true, false, "not-planted");
        }
        GridPosition here = map.gridPositionOf(player.mover().position());
        int fuse = planted.fuseTicksRemaining();
        int defuse = player.expectedDefuseTicks(round.rules().defuseTicks());
        int travel = 0;
        if (!here.equals(planted.position())) {
            RouteBudget budget = budget(player, now);
            RouteBudget.Result result = budget.query(map, here, planted.position(), List.of());
            maxRouteQueriesObserved = Math.max(maxRouteQueriesObserved, budget.used());
            if (result.refused()) {
                SpatialAtlas atlas = spatial().atlas();
                int hereId = atlas.cellId(here);
                int bombId = atlas.cellId(planted.position());
                if (hereId < 0 || bombId < 0 || !atlas.reachable(hereId, bombId)) {
                    return new DefuseDeadline(false, false, "no-route(atlas) route-budget-refused fuse=" + fuse);
                }
                double unitsPerTick = unitsPerTick(player);
                int lowerBound = unitsPerTick > 0
                        ? (int) Math.floor(SpatialEvaluator.octile(here, planted.position()) * map.cellSize() / unitsPerTick)
                        : Integer.MAX_VALUE / 4;
                int need = lowerBound + defuse + 1;
                return new DefuseDeadline(need <= fuse, true, "route-budget-refused fuse=" + fuse
                        + " travel>=" + lowerBound + " defuse=" + defuse);
            }
            if (result.path().isEmpty()) {
                return new DefuseDeadline(false, false, "no-route fuse=" + fuse);
            }
            Execution exec = executions.get(player.id());
            exec.defusePath = result.path().get();
            exec.defusePathTick = now;
            travel = RoutePolicy.travelTicks(map, exec.defusePath, player.mover().position(), unitsPerTick(player));
        }
        int need = travel + defuse + 1;
        boolean feasible = need <= fuse;
        boolean urgent = fuse <= need + COMMIT_TICKS + DEFUSE_SAFETY_MARGIN_TICKS;
        return new DefuseDeadline(feasible, urgent, "fuse=" + fuse + " travel=" + travel + " defuse=" + defuse
                + " window=" + (COMMIT_TICKS + DEFUSE_SAFETY_MARGIN_TICKS));
    }

    /** Diagnostics inspect the existing decision; they never draw an extra obedience roll. */
    private void traceUtilityDecision(Player player, List<TacticalAction> eligible, List<TacticalAction> legal, TacticalAction best) {
        var goal=gameplanUtilityObjectives.get(player.id());
        if(goal==null || simulator==null) return;
        var requested=eligible.stream().filter(a -> matchesUtility(a,goal)).findFirst();
        io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind reason;
        int inventory=remainingUtility(player, goal.kind());
        if(inventory<=0) reason=io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_NO_INVENTORY;
        else if(requested.isEmpty() || utilityValues.getOrDefault(requested.get(),0.0)<=0) reason=io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_INFEASIBLE;
        else if(!legal.contains(requested.get())) reason=io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_DECLINED;
        else if(!matchesUtility(best,goal)) reason=io.github.unofficialret3.cssim.engine.core.TacticEvent.Kind.UTILITY_DELAYED;
        else return; // physical execution is recorded by RoundSimulator and readiness
        simulator.recordTactic(player.side(),player.id(),reason,goal.toString());
    }
    /** A matching request names both grenade kind and actual candidate zone. */
    private static boolean matchesUtility(TacticalAction action, UtilityObjective goal) {
        return action instanceof ThrowSmoke s && goal.kind()==UtilityKind.SMOKE && s.zone().equals(goal.zone())
                || action instanceof ThrowFlash f && goal.kind()==UtilityKind.FLASH && f.zone().equals(goal.zone());
    }

    /**
     * Roadmap F4's identity test for the hysteresis bonus: does {@code candidate}
     * represent the same physical commitment as {@code committed}, the player's
     * currently-committed action (possibly {@code null} on a player's first-ever
     * decision, which never matches anything)? {@link ZoneObjective} candidates
     * ({@link Push}, {@link Hold}, {@link Rotate}, {@link Fallback}, {@link Trade})
     * match purely on {@link ZoneObjective#zone()}, deliberately across those five
     * types: {@code committed} is frequently a {@link Rotate} (a post-hoc relabel, never
     * itself a raw candidate — see {@link #relabelIfSwitchingSites}) while the fresh
     * candidate being compared against it is a raw {@link Push}/{@link Hold}, and
     * "still headed to the same zone" is the same physical commitment regardless of
     * which of those labels either one carries. Every other action type matches on
     * class alone — there's exactly one instance of each in a given decision's
     * candidate list, so class identity is unambiguous.
     *
     * @param candidate one of this decision's scored candidates
     * @param committed the player's currently-committed action, or {@code null}
     * @return whether the bonus applies to {@code candidate}
     */
    private static boolean isCurrentCommitment(TacticalAction candidate, TacticalAction committed) {
        if (committed == null) {
            return false;
        }
        if (candidate instanceof ZoneObjective candidateZone && committed instanceof ZoneObjective committedZone) {
            return candidateZone.zone().equals(committedZone.zone());
        }
        return candidate.getClass().equals(committed.getClass());
    }

    /** Sums every one of this player's assigned role's {@link RoleRule#preferenceBonus}
     *  contributions for one candidate (roadmap F6) — {@code 0} for an unassigned
     *  player, exactly like an absent {@link #STICKY_BONUS} match. */
    private double roleBonus(TacticalAction candidate, RoleAssignment assignment, Player player, RoundState round, int now) {
        if (assignment == null) {
            return 0.0;
        }
        TacticalContext ctx = new TacticalContext(player, round, map, simulator, now);
        double bonus = 0.0;
        for (RoleRule rule : assignment.role().rules()) {
            bonus += rule.preferenceBonus(candidate, assignment, ctx);
        }
        return bonus;
    }

    /**
     * Enumerates every action this player is currently eligible for — eligibility (can
     * they do this at all) is a hard gate here; whether it's a *good* idea is entirely
     * {@link #score}'s job, not this method's.
     */
    private List<TacticalAction> candidatesFor(Player player, RoundState round, PlayerId bombFetcher, int now) {
        List<TacticalAction> candidates = new ArrayList<>();
        BombState bombState = round.bomb().state();
        if (player.side() == Side.CT && (bombState instanceof Planted
                || (bombState instanceof Defusing defusing && defusing.defuserId().equals(player.id())))) {
            candidates.add(new Defuse());
        }
        if (player.side() == Side.T && ((bombState instanceof Carried carried && carried.carrierId().equals(player.id()))
                || (bombState instanceof Planting planting && planting.planterId().equals(player.id())))) {
            candidates.add(new Plant());
        }
        if (player.side() == Side.T && player.id().equals(bombFetcher)) {
            candidates.add(new PickupBomb());
        }
        // Push/Hold enumerated before the situational overrides below: with all-zero or
        // tied weights, ties go to the first-enumerated candidate, and the safe default
        // (stay put / keep pushing) should win a tie over something as disruptive as
        // Fallback actually moving the player - Fallback/Trade need a real, positive
        // score to win, not just a bare eligibility check plus enumeration order.
        if (player.side() == Side.T) {
            candidates.add(new Push(siteA));
            candidates.add(new Push(siteB));
        } else {
            candidates.add(new Hold(siteA));
            candidates.add(new Hold(siteB));
        }
        ZoneId fallbackZone = previousZone.get(player.id());
        if (fallbackZone != null) {
            candidates.add(new Fallback(fallbackZone));
        }
        if (simulator != null) {
            freshDeathInfoZone(player, now).ifPresent(zone -> candidates.add(new Trade(zone)));
        }
        addUtilityCandidates(candidates, player, now);
        ZoneId myZone = Perception.zoneOf(map, player);
        // Only offer Peek/Reposition once actually on a site - both are things you do
        // from a held position, not detours on the way to one; without this, a player
        // still traveling toward their first site could get sidetracked into either
        // (and then sit behind its own cooldown) before ever arriving anywhere.
        // A player's own assigned zone counts as "arrived" too (roadmap I, P3/P4) -
        // otherwise a player parked at a non-site zone (a gameplan objective, or an F6
        // role's own non-site assignment) could never peek or reposition once there.
        // Reads the merged assignment (applyGameplanZoneCall already folded any
        // gameplan objective's zone in at construction), not a separate field.
        RoleAssignment ownAssignment = roleAssignments.get(player.id());
        ZoneId assignedZone = ownAssignment != null ? ownAssignment.zone().orElse(null) : null;
        boolean atDestination = myZone != null && (myZone.equals(siteA) || myZone.equals(siteB)
                || (assignedZone != null && myZone.equals(assignedZone)));
        if (atDestination && simulator != null && simulator.combatStatusOf(player.id()).target() == null
                && now - lastPeekTick.get(player.id()) >= PEEK_COOLDOWN_TICKS) {
            for (ZoneId neighbor : map.zoneNeighbors(myZone)) {
                candidates.add(new Peek(myZone, neighbor));
            }
        }
        if (atDestination && !player.mover().isMoving()
                && now - lastRepositionTick.get(player.id()) >= REPOSITION_COOLDOWN_TICKS) {
            pickRepositionCell(player, round, now).ifPresent(cell -> candidates.add(new Reposition(cell)));
        }
        return candidates;
    }

    /** Package-private test seam: exercises the same candidate generation and {@link
     * RoleRule} filtering {@link #chooseAction} uses, without needing a full
     * round/tick to drive it — reflects what {@link #chooseAction} would actually
     * score, including any gameplan-call Discipline/Disposition-gated filtering
     * (roadmap I, P4). */
    List<TacticalAction> candidatesForTesting(Player player) {
        RoundState round = new RoundState(
                new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                        RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                        List.of(siteA, siteB)),
                map, players, players.stream().filter(p -> p.side() == Side.T).findFirst()
                        .map(Player::id).orElse(player.id()));
        List<TacticalAction> candidates = candidatesFor(player, round, player.id(), 0);
        RoleAssignment assignment = roleAssignments.get(player.id());
        List<TacticalAction> beforeRules = List.copyOf(candidates);
        if (assignment != null) {
            TacticalContext ctx = new TacticalContext(player, round, map, simulator, 0);
            for (RoleRule rule : assignment.role().rules()) {
                candidates = rule.filterCandidates(candidates, assignment, ctx, rng);
            }
        }
        return candidates;
    }

    /** Package-private test seam: reads one player's current gameplan utility
     *  objective, exactly as {@link #applyGameplanUtilityCall} last set it. */
    Optional<UtilityObjective> utilityObjectiveForTesting(PlayerId player) {
        return Optional.ofNullable(gameplanUtilityObjectives.get(player));
    }

    /** Package-private test seam: exercises {@link #addUtilityCandidates} directly
     * (bypassing {@link #candidatesFor}'s zone/site candidates), so a test can inspect
     * the ThrowSmoke/ThrowFlash candidates a belief state actually produces without
     * driving a full round tick. Requires {@link #attachSimulator} to have already been
     * called, exactly like {@link #addUtilityCandidates} itself does.
     *
     * @param player the player to generate utility candidates for
     * @param now    the tick to evaluate at
     * @return this call's ThrowSmoke/ThrowFlash candidates, in kind-enumeration order
     */
    List<TacticalAction> utilityCandidatesForTesting(Player player, int now) {
        List<TacticalAction> candidates = new ArrayList<>();
        addUtilityCandidates(candidates, player, now);
        return candidates;
    }

    /** Builds local targets from knowledge only, leaving inventory eligibility and noisy judgment distinct. */
    private void addUtilityCandidates(List<TacticalAction> candidates, Player player, int now) {
        utilityValues.clear();
        if (simulator == null) return;
        int smokeCount = remainingUtility(player, UtilityKind.SMOKE);
        int flashCount = remainingUtility(player, UtilityKind.FLASH);
        if (smokeCount == 0 && flashCount == 0) return;
        utilityReservations.removeIf(reservation -> reservation.untilTick() <= now);
        List<UtilityPlanner.Threat> threats = new ArrayList<>();
        List<UtilityPlanner.Ally> allies = new ArrayList<>();
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        for (Player other : ordered) {
            if (other.side() == player.side()) {
                if (other.alive()) allies.add(new UtilityPlanner.Ally(other.mover().position(),
                        simulator.facingDegreesOf(other.id()), other.mover().isMoving()
                                || receivedZoneGoals.containsKey(other.id()) && !receivedZoneGoals.get(other.id()).equals(Perception.zoneOf(map,other))));
            } else {
                // Only public identity/side and this player's belief: no enemy position, facing or path.
                beliefs.beliefAbout(other.id()).ifPresent(belief -> {
                    List<GridPosition> cells = utilityZoneSamples.computeIfAbsent(belief.lastKnownZone(), zone -> {
                        List<GridPosition> all = map.walkableCellsInZone(zone);
                        int count = Math.min(5, all.size());
                        List<GridPosition> samples = new ArrayList<>();
                        for (int i = 0; i < count; i++) samples.add(all.get(i * all.size() / count));
                        return List.copyOf(samples);
                    });
                    double mass = BeliefState.decayedConfidence(belief, now, player.attributes().gameSense());
                    for (GridPosition cell : cells) threats.add(new UtilityPlanner.Threat(cell, mass / cells.size()));
                });
            }
        }
        GridPosition origin = map.gridPositionOf(player.mover().position());
        UtilityObjective utilityObjective = gameplanUtilityObjectives.get(player.id());
        for (UtilityKind kind : List.of(UtilityKind.SMOKE, UtilityKind.FLASH)) {
            int remaining = kind == UtilityKind.SMOKE ? smokeCount : flashCount;
            if (remaining == 0) continue;
            Optional<ZoneId> requestedZone = utilityObjective != null && utilityObjective.kind() == kind
                    ? Optional.of(utilityObjective.zone()) : Optional.empty();
            UtilityPlanner.Plan plan = UtilityPlanner.plan(map, origin, threats, allies,
                    simulator.liveBlockers(), utilityReservations, player.side(), kind, remaining, now, requestedZone,
                    simulator.mapKnowledgeOf(player.id()));
            ZoneId zone = map.cellAt(plan.target().x(), plan.target().y()).zoneId();
            if (zone == null) zone = nearestSiteTo(player);
            TacticalAction action = kind == UtilityKind.SMOKE
                    ? new ThrowSmoke(zone, plan.target()) : new ThrowFlash(zone, plan.target());
            candidates.add(action);
            utilityValues.put(action, plan.value());
        }
    }

    /** Weighted geometric mean of every {@link Consideration} configured for this
     *  candidate's action type — one near-zero factor pulls the whole score down
     *  instead of being diluted away, unlike a plain average — using this player's own
     *  effective weights (roadmap F5, {@link DispositionBias#effectiveWeight}: the
     *  shared {@link #weights} baseline, biased by this player's {@link Disposition}),
     *  plus roadmap F3's decision noise: one {@link Rng#nextGaussian()} draw per call,
     *  scaled by {@link #scoreNoiseSigma}. Draws happen in whatever order
     *  {@link #candidatesFor} enumerates candidates, itself deterministic for a given
     *  seed and round state, so this stays reproducible even though it's no longer pure.
     *  The returned value can fall outside {@code [MIN_FACTOR, 1]} once noise is added —
     *  callers only ever compare it, never assume that range. */
    private double score(TacticalAction candidate, Player player, RoundState round, int now) {
        List<Consideration> considerations = ConsiderationRegistry.considerationsFor(actionName(candidate));
        TacticalContext ctx = new TacticalContext(player, round, map, simulator, now);
        double weightedLogSum = 0;
        double totalWeight = 0;
        for (Consideration consideration : considerations) {
            double weight = DispositionBias.effectiveWeight(
                    weights, actionName(candidate), consideration.name(), player.disposition());
            if (weight <= 0) {
                continue;
            }
            double factor = Math.max(MIN_FACTOR, Math.min(1.0, consideration.score(ctx, candidate)));
            weightedLogSum += weight * StrictMath.log(factor);
            totalWeight += weight;
        }
        double base = totalWeight == 0 ? MIN_FACTOR : StrictMath.exp(weightedLogSum / totalWeight);
        // Expected resource outcome is not a preference vote: zero evidence can have
        // zero value without a spawn timer or hard eligibility gate. Noise still applies.
        Double utilityValue = utilityValues.get(candidate);
        if (utilityValue != null) {
            // Remove the generic score floor before combining independent preference
            // and opportunity. An unconfigured/zero preference must not get promoted
            // simply because sqrt(MIN_FACTOR) exceeds MIN_FACTOR.
            double preference = Math.max(0, (base - MIN_FACTOR) / (1 - MIN_FACTOR));
            base = MIN_FACTOR * utilityValue
                    + (1 - MIN_FACTOR) * StrictMath.sqrt(preference * utilityValue);
        }
        double sigma = scoreNoiseSigma(player.attributes(), decisionPressureOf(player, round));
        return base + rng.nextGaussian() * sigma;
    }

    /**
     * Roadmap F3's decision-noise standard deviation for one player's scores this tick:
     * {@code Consistency} sets the baseline (same curve shape as
     * {@code engine.combat.DuelModel.sigma}), {@code GameSense} scales that baseline down
     * further (better inference, less second-guessing, down to {@link
     * #GAME_SENSE_NOISE_FLOOR} of baseline at 100), and pressure adds a Composure-scaled
     * term. Neutral Composure 50 preserves the former slope of 0.15; 0 doubles it and
     * 100 removes only the pressure term. No extra random draw or duel change.
     *
     * @param attributes the scored player's attributes
     * @param pressure   this player's combined decision pressure, see {@link #decisionPressureOf}
     * @return the Gaussian standard deviation to draw this player's score noise from
     */
    static double scoreNoiseSigma(Attributes attributes, double pressure) {
        double consistencyFraction = attributes.consistency() / 100.0;
        double baseline = SCORE_SIGMA_BASE + SCORE_SIGMA_SCALE * StrictMath.pow(1 - consistencyFraction, SCORE_SIGMA_EXPONENT);
        double gameSenseFraction = attributes.gameSense() / 100.0;
        double gameSenseFactor = GAME_SENSE_NOISE_FLOOR + (1 - GAME_SENSE_NOISE_FLOOR) * (1 - gameSenseFraction);
        return baseline * gameSenseFactor + pressure * PRESSURE_SIGMA_SLOPE * (2 - attributes.composure() / 50.0);
    }

    /** Combines public round importance with the existing numeric deficit, only for
     * decision noise. Role adherence and utility preferences retain their tactical
     * numeric signal so J-09 does not silently retune those independent mechanics.
     * @param player scored actor
     * @param round current round
     * @return bounded pressure in [0, 1]
     * @throws NullPointerException if an argument is null
     */
    public static double decisionPressureOf(Player player, RoundState round) {
        double numeric = pressureOf(player, round);
        return numeric + (1 - numeric) * round.pressureContext().importance();
    }

    /**
     * Roadmap F3's "Druck" (pressure) proxy: how outnumbered {@code player}'s team
     * currently is, as a fraction of the living enemy team — {@code 0} at even numbers or
     * a numeric advantage, approaching (but never reaching) {@code 1} in a lopsided
     * clutch. The only pressure signal available this early: the roadmap's own example
     * list ("Clutch-Situation (1vX), Rundenwichtigkeit, Turnierstufe, Punktestand", 1.8)
     * starts with exactly this one, and the rest need match-level score/round-importance
     * state that doesn't exist before Block J.
     *
     * @param player the player under evaluation
     * @param round  the round to read living-player counts from
     * @return the pressure proxy, in {@code [0, 1)}
     */
    static double pressureOf(Player player, RoundState round) {
        int own = round.livingPlayers(player.side()).size();
        Side enemySide = player.side() == Side.T ? Side.CT : Side.T;
        int enemy = round.livingPlayers(enemySide).size();
        return enemy == 0 ? 0.0 : Math.max(0.0, (enemy - own) / (double) enemy);
    }

    /** The JSON/registry key for one action instance's type - package-private so
     *  {@link RoleRule} implementations (roadmap F6) can match candidates by name
     *  without duplicating this switch. */
    static String actionName(TacticalAction action) {
        return switch (action) {
            case Push ignored -> "Push";
            case Hold ignored -> "Hold";
            case Rotate ignored -> "Rotate";
            case Fallback ignored -> "Fallback";
            case Trade ignored -> "Trade";
            case Peek ignored -> "Peek";
            case Reposition ignored -> "Reposition";
            case Plant ignored -> "Plant";
            case Defuse ignored -> "Defuse";
            case PickupBomb ignored -> "PickupBomb";
            case ThrowSmoke ignored -> "ThrowSmoke";
            case ThrowFlash ignored -> "ThrowFlash";
        };
    }

    /**
     * {@link Rotate} is never itself a scored candidate — {@link Push}/{@link Hold}
     * already compete directly for both sites every cycle, so a separate "should I
     * switch" judgment would double-count that same comparison. This relabels the
     * winning {@link Push}/{@link Hold} as {@link Rotate} only when its zone differs
     * from the site this player was previously committed to, purely so round logs and
     * tests can tell "kept pushing A" apart from "switched to B."
     */
    private TacticalAction relabelIfSwitchingSites(Player player, TacticalAction chosen) {
        ZoneId zone = switch (chosen) {
            case Push push -> push.zone();
            case Hold hold -> hold.zone();
            default -> null;
        };
        if (zone == null) {
            return chosen;
        }
        ZoneId previousSite = lastSiteChoice.put(player.id(), zone);
        return previousSite != null && !previousSite.equals(zone) ? new Rotate(zone) : chosen;
    }

    private boolean detectStrongTrigger(Player player, boolean bombStateChanged, int now) {
        if (bombStateChanged) {
            return true;
        }
        Double previousHealth = lastHealth.get(player.id());
        if (previousHealth != null && player.health() < previousHealth) {
            return true;
        }
        if (simulator != null) {
            boolean hasTargetNow = simulator.combatStatusOf(player.id()).target() != null;
            Boolean hadTarget = hadTargetLastTick.get(player.id());
            if (Boolean.FALSE.equals(hadTarget) && hasTargetNow) {
                return true;
            }
            // A teammate just dying is what makes Trade worth reconsidering right away -
            // without this, it would only ever fire by coincidence with another trigger.
            if (freshDeathInfoZone(player, now).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private Optional<ZoneId> freshDeathInfoZone(Player player, int now) {
        BeliefState beliefs = simulator.beliefStateOf(player.id());
        for (Player candidate : players) {
            if (candidate.side() == player.side()) {
                continue;
            }
            Optional<EnemyBelief> belief = beliefs.beliefAbout(candidate.id());
            if (belief.isPresent()) {
                EnemyBelief b = belief.get();
                if (b.source() == InfoSource.DEATH_INFO && now - b.lastUpdatedTick() <= 1) {
                    return Optional.of(b.lastKnownZone());
                }
            }
        }
        return Optional.empty();
    }

    private PlayerId designatedBombFetcher(RoundState round) {
        if (!(round.bomb().state() instanceof Dropped dropped)) {
            return null;
        }
        Player nearest = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Player candidate : round.livingPlayers(Side.T)) {
            double distance = distanceBetween(candidate.mover().position(), dropped.position());
            if (nearest == null || distance < bestDistance
                    || (distance == bestDistance && candidate.id().value() < nearest.id().value())) {
                nearest = candidate;
                bestDistance = distance;
            }
        }
        return nearest == null ? null : nearest.id();
    }

    // ---- Execution -------------------------------------------------------------------

    private void execute(Player player, Execution exec, RoundState round, int now, boolean justCommitted) {
        switch (exec.action) {
            case Push push -> realizeZoneAction(player, exec, push, push.zone(), round, now, justCommitted);
            case Hold hold -> realizeZoneAction(player, exec, hold, hold.zone(), round, now, justCommitted);
            case Rotate rotate -> realizeZoneAction(player, exec, rotate, rotate.zone(), round, now, justCommitted);
            case Fallback fallback -> realizeZoneAction(player, exec, fallback, fallback.zone(), round, now, justCommitted);
            case Trade trade -> realizeZoneAction(player, exec, trade, trade.zone(), round, now, justCommitted);
            case Reposition reposition -> moveToCellAndStop(player, round, now, reposition.cell(), justCommitted);
            case Peek peek -> executePeek(player, exec, peek, round, now);
            case Plant ignored -> pursuePlant(player, exec, round, now, justCommitted);
            case Defuse ignored -> pursueDefuse(player, exec, round, now, justCommitted);
            case PickupBomb ignored -> pursuePickup(player, round, now, justCommitted);
            case ThrowSmoke throwSmoke -> executeThrowSmoke(player, exec, throwSmoke);
            case ThrowFlash throwFlash -> executeThrowFlash(player, exec, throwFlash);
        }
    }

    /**
     * Throws a smoke at its planned cell (legacy calls use the zone center),
     * decrements this player's remaining count, and immediately clears the commitment
     * ({@link #ThrowSmoke}/{@link #ThrowFlash} are one-shot, never held for
     * {@link #COMMIT_TICKS} the way {@link Push}/{@link Hold} are) so the very next
     * tick re-decides normally.
     */
    private void executeThrowSmoke(Player player, Execution exec, ThrowSmoke throwSmoke) {
        GridPosition target = throwSmoke.target() == null
                ? map.gridPositionOf(map.zoneCenter(throwSmoke.zone())) : throwSmoke.target();
        simulator.throwSmoke(player.id(), target);
        reserveUtility(player, UtilityKind.SMOKE, target);
        if (player.loadout().isEmpty()) smokesRemaining.merge(player.id(), -1, Integer::sum);
        exec.action = null;
    }

    /** Flash counterpart of {@link #executeThrowSmoke}. */
    private void executeThrowFlash(Player player, Execution exec, ThrowFlash throwFlash) {
        GridPosition target = throwFlash.target() == null
                ? map.gridPositionOf(map.zoneCenter(throwFlash.zone())) : throwFlash.target();
        simulator.throwFlash(player.id(), target);
        reserveUtility(player, UtilityKind.FLASH, target);
        if (player.loadout().isEmpty()) flashesRemaining.merge(player.id(), -1, Integer::sum);
        exec.action = null;
    }

    /** Records an executed own-team commitment; the next player sees it in fixed ID order. */
    private void reserveUtility(Player player, UtilityKind kind, GridPosition target) {
        int flight = GrenadeFlight.ticksBetween(map.gridPositionOf(player.mover().position()), target);
        int effect = kind == UtilityKind.SMOKE ? SmokeCloud.BLOOM_TICKS + SmokeCloud.ACTIVE_TICKS
                : FlashBang.MAX_FULL_BLIND_TICKS;
        utilityReservations.add(new UtilityPlanner.Reservation(player.side(), kind, target,
                simulator.currentTick() + flight + effect));
    }

    private void executePeek(Player player, Execution exec, Peek peek, RoundState round, int now) {
        if (exec.peekPhase == null) {
            exec.peekPhase = PeekPhase.GOING_OUT;
            startPeek(player, exec, peek.intoZone(), round, now);
        }
        switch (exec.peekPhase) {
            case GOING_OUT -> {
                if (!player.mover().isMoving()) {
                    exec.peekPhase = PeekPhase.HOLDING;
                    exec.peekHoldUntilTick = now + PEEK_HOLD_TICKS;
                }
            }
            case HOLDING -> {
                if (now >= exec.peekHoldUntilTick) {
                    exec.peekPhase = PeekPhase.RETURNING;
                    // Return to the held position the peek left, when one is committed
                    // for that zone; otherwise the nearest reachable cell as before.
                    SpatialCommitment held = spatialCommitments.get(player.id());
                    Optional<GridPosition> back = held != null && held.cellId() != STOPPED
                            && held.zone().equals(peek.fromZone())
                            ? Optional.of(spatial().atlas().cell(held.cellId()))
                            : nearestCellInZone(player, peek.fromZone());
                    pathTo(player, round, now, back, null, "peek-return");
                }
            }
            case RETURNING -> {
                // Mover finishes the return leg on its own; the next due-for-review
                // check (commit window, or a strong trigger) picks a fresh action.
            }
        }
    }

    /** Starts a Peek's outbound leg: the shared destination contract with the travel- and
     *  angle-heavy {@link SpatialProfile#PEEK} profile, not persisted as the player's
     *  hold commitment (so the return leg can go back to it). The route the review
     *  already planned for the chosen cell is followed directly instead of being searched
     *  a second time (Task 3 review finding); otherwise the leg goes through the same
     *  route policy via {@link #pathTo}. */
    private void startPeek(Player player, Execution exec, ZoneId zone, RoundState round, int now) {
        SpatialEvaluator evaluator = spatial();
        if (!evaluator.objectives().zones().contains(zone)) {
            pathTo(player, round, now, nearestCellInZone(player, zone), null, "peek-out");
            return;
        }
        exec.lastSpatialReviewTick = now;
        ReviewOutcome outcome = reviewDestination(player, zone, SpatialProfile.PEEK,
                SpatialProfile.PEEK.name() + "|" + zone.value() + "|" + bombCellId(round), bombCellId(round), round, now, null);
        if (outcome.cellId() < 0) {
            pathTo(player, round, now, nearestCellInZone(player, zone), null, "peek-out");
            return;
        }
        GridPosition target = evaluator.atlas().cell(outcome.cellId());
        if (plannedFromHereTo(player, outcome.plan(), target)) {
            follow(player, target, outcome.plan());
        } else {
            pathTo(player, round, now, Optional.of(target), null, "peek-out");
        }
    }

    /** A received staging/site goal also governs planting preparation, without forcing action selection. */
    private void pursuePlant(Player player, Execution exec, RoundState round, int now, boolean force) {
        ZoneId received = receivedZoneGoals.get(player.id());
        if (received != null) {
            boolean receivedIsSite = received.equals(siteA) || received.equals(siteB);
            if (!receivedIsSite) {
                // Staged, awaiting a later call: a scored staging cell inside the received
                // zone (roadmap §2.1-C "staging movement"), not merely its nearest edge.
                // Passing another site on the way must not bypass the received destination.
                if (spatial().objectives().zones().contains(received)) {
                    realize(player, exec, received, SpatialProfile.STAGING,
                            SpatialProfile.STAGING.name() + "|" + received.value() + "|-1", -1, round, now, force);
                } else if (!received.equals(Perception.zoneOf(map, player)) && (force || !player.mover().isMoving())) {
                    pathTo(player, round, now, nearestCellInZone(player, received), null, "plant-staging");
                }
                return;
            }
            ZoneId current = Perception.zoneOf(map, player);
            if (!received.equals(current)) {
                if (force || !player.mover().isMoving()) {
                    pathTo(player, round, now, nearestCellInZone(player, received), plantDeadline(player, round), "plant");
                }
                return; // passing another site must not bypass the received destination
            }
        }
        if (force || !player.mover().isMoving()) {
            ZoneId zone = Perception.zoneOf(map, player);
            boolean onSite = zone != null && (zone.equals(siteA) || zone.equals(siteB));
            if (!onSite) {
                // Dedicated objective target: the nearest reachable plantable cell, kept
                // exact (planting anywhere on the site is the objective, not a preference).
                pathTo(player, round, now, nearestCellInZone(player, nearestSiteTo(player)), plantDeadline(player, round),
                        "plant");
            }
        }
        try {
            round.startPlant(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // not yet standing on a site, or already planting - fine, retry next tick
        }
    }

    private void pursueDefuse(Player player, Execution exec, RoundState round, int now, boolean force) {
        destinations.remove(player.id());
        if (round.bomb().state() instanceof Planted planted && (force || !player.mover().isMoving())) {
            GridPosition here = map.gridPositionOf(player.mover().position());
            if (!here.equals(planted.position())) {
                // Dedicated interaction target: always the exact planted cell. Reuses the
                // deadline check's route from this same tick instead of searching twice.
                // The route policy may then add one risk-aware query, adopted only if it
                // still leaves the defuse inside the fuse (roadmap §2.1-D deadlines).
                List<GridPosition> reused = exec.defusePathTick == now && exec.defusePath != null
                        && exec.defusePath.get(0).equals(here)
                        && exec.defusePath.get(exec.defusePath.size() - 1).equals(planted.position())
                        ? exec.defusePath : null;
                RoutePolicy.Plan plan = planRoute(player, round, now, planted.position(),
                        defuseRouteDeadline(player, round, planted), reused, "defuse", "objective");
                if (plan.routed()) {
                    followUnreserved(player, planted.position(), plan);
                }
            }
        }
        try {
            round.startDefuse(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // not yet at the bomb, or already defusing - fine, retry next tick
        }
    }

    private void pursuePickup(Player player, RoundState round, int now, boolean force) {
        destinations.remove(player.id());
        if (round.bomb().state() instanceof Dropped dropped && (force || !player.mover().isMoving())) {
            GridPosition bombCell = map.gridPositionOf(dropped.position());
            GridPosition here = map.gridPositionOf(player.mover().position());
            if (!here.equals(bombCell)) {
                RoutePolicy.Plan plan = planRoute(player, round, now, bombCell, RoutePolicy.Deadline.NONE, null,
                        "pickup", "objective");
                if (plan.routed()) {
                    followUnreserved(player, bombCell, plan);
                }
            }
        }
        try {
            round.pickupBomb(player.id());
        } catch (IllegalStateException notEligibleYet) {
            // bomb isn't dropped anymore, or not yet at it - fine, retry next tick
        }
    }

    // ---- Spatial destination realization (roadmap §2.1-C) ---------------------------

    /**
     * Realizes a Push/Hold/Rotate/Fallback/Trade action through the shared destination
     * contract. Replaces the old {@code moveToZoneAndStop}, whose early return on zone
     * membership treated the first edge cell as arrival: completion is now reaching the
     * committed, scored cell.
     */
    private void realizeZoneAction(Player player, Execution exec, TacticalAction action, ZoneId zone,
            RoundState round, int now, boolean justCommitted) {
        SpatialEvaluator evaluator = spatial();
        if (!evaluator.objectives().zones().contains(zone)) {
            legacyMoveToZoneAndStop(player, round, zone, now, justCommitted);
            return;
        }
        int bombId = bombCellId(round);
        SpatialProfile profile = profileFor(action, player, zone, round);
        realize(player, exec, zone, profile, profile.name() + "|" + zone.value() + "|" + bombId, bombId, round, now,
                justCommitted);
    }

    /**
     * Keeps (or, at an existing action review or on commitment-key invalidation, re-
     * reviews) this player's committed destination, then moves toward it. Reviews happen
     * only at the existing cadence — the action review ({@code review}) or a changed
     * commitment key — and at most once per player per tick; a route already heading to
     * the committed cell is retained rather than searched again, unless the review found
     * a meaningful route-level invalidation (roadmap §2.1-D). A key whose review found no
     * legal routed destination is kept as a {@link #STOPPED} commitment so identical
     * invalidations coalesce until the next ordinary review (roadmap §2.1 clarification;
     * Task 3 review finding), instead of re-reviewing every tick.
     */
    private void realize(Player player, Execution exec, ZoneId zone, SpatialProfile profile, String key, int bombId,
            RoundState round, int now, boolean review) {
        SpatialCommitment prior = spatialCommitments.get(player.id());
        boolean keyChanged = prior == null || !prior.key().equals(key);
        ReviewOutcome outcome = null;
        if ((review || keyChanged) && exec.lastSpatialReviewTick != now) {
            exec.lastSpatialReviewTick = now;
            outcome = reviewDestination(player, zone, profile, key, bombId, round, now, keyChanged ? null : prior);
            if (outcome.cellId() >= 0) {
                boolean kept = !keyChanged && prior.cellId() == outcome.cellId();
                spatialCommitments.put(player.id(), kept ? prior
                        : new SpatialCommitment(key, zone, outcome.cellId(), now, Integer.MIN_VALUE));
            } else if (keyChanged) {
                // No legal routed destination this review: stop with the recorded reason
                // and retry at the next ordinary review — not on every following tick.
                spatialCommitments.put(player.id(), new SpatialCommitment(key, zone, STOPPED, now, Integer.MIN_VALUE));
            }
        }
        SpatialCommitment current = spatialCommitments.get(player.id());
        if (current == null || !current.key().equals(key) || current.cellId() == STOPPED) {
            return;
        }
        GridPosition destination = spatial().atlas().cell(current.cellId());
        GridPosition here = map.gridPositionOf(player.mover().position());
        Optional<GridPosition> heading = player.mover().destination();
        RoutePolicy.Plan fresh = outcome != null && plannedFromHereTo(player, outcome.plan(), destination)
                ? outcome.plan() : null;
        if (heading.isPresent() ? heading.get().equals(destination) : here.equals(destination)) {
            if (fresh != null && outcome.replanned()) {
                follow(player, destination, fresh); // route-level invalidation of the same destination
            }
            return; // retained route, or arrived: the selected cell, not the zone edge, completes it
        }
        if (fresh != null) {
            follow(player, destination, fresh);
            return;
        }
        RoutePolicy.Plan plan = planRoute(player, round, now, destination, zoneDeadline(player, round, destination),
                null, key, "repath");
        if (plan.routed()) {
            follow(player, destination, plan);
        }
    }

    /**
     * One bounded spatial destination review: bounded discovery (≤32 candidates, ≤128
     * inspected entries), deterministic scoring, commitment switch margin, then route
     * finalists within the shared four-A* budget, reserving the last query for the
     * component-aware fallback. The selected destination's direct route then goes
     * through {@link RoutePolicy} (roadmap §2.1-D), which may spend the remaining query
     * on a risk-aware corridor; a destination the mover is already heading to keeps its
     * route unless {@link #routeInvalidation} finds a meaningful change. Caches an
     * immutable {@link SpatialDecision} for diagnostics. Draws no randomness.
     *
     * @return the chosen cell (or -1 with a recorded stop reason) and its route plan if one
     *         was made this review
     */
    private ReviewOutcome reviewDestination(Player player, ZoneId zone, SpatialProfile profile, String key, int bombId,
            RoundState round, int now, SpatialCommitment prior) {
        SpatialEvaluator evaluator = spatial();
        SpatialAtlas atlas = evaluator.atlas();
        RouteBudget budget = budget(player, now);
        GridPosition here = map.gridPositionOf(player.mover().position());
        int observerId = atlas.cellId(here);
        String override = objectiveOverrides.getOrDefault(player.id(), "");
        if (observerId < 0) {
            recordDecision(player, zone, key, now, -1, "stopped:observer-off-atlas", budget, 0, "", "none", override,
                    List.of(), -1, -1);
            return new ReviewOutcome(-1, null, false);
        }
        SpatialEvaluator.ThreatRef threat = threatFor(player, profile, bombId, now);
        List<Integer> critical = profile == SpatialProfile.RETAKE && bombId >= 0 ? retakeAnchors(zone) : List.of();
        int commitmentId = prior != null && atlas.isWalkableCellId(prior.cellId())
                && atlas.reachable(observerId, prior.cellId()) ? prior.cellId() : -1;
        SpatialEvaluator.Request request = new SpatialEvaluator.Request(observerId, zone, profile, threat, bombId,
                teammateAnchors(player), commitmentId, critical, player.disposition().aggression());
        SpatialEvaluator.Shortlist shortlist = evaluator.shortlist(request);
        List<SpatialEvaluator.Scored> scored = shortlist.scored();
        int inspected = shortlist.discovery().inspectedEntries();
        String fallbackReason = shortlist.discovery().fallbackReason();
        if (scored.isEmpty()) {
            recordDecision(player, zone, key, now, -1, "stopped:no-legal-destination", budget, inspected, fallbackReason,
                    threat.label(), override, scored, -1, -1);
            return new ReviewOutcome(-1, null, false);
        }

        SpatialEvaluator.Scored best = scored.get(0);
        SpatialEvaluator.Scored committed = null;
        for (SpatialEvaluator.Scored candidate : scored) {
            if (candidate.cellId() == commitmentId) {
                committed = candidate;
            }
        }
        double margin = prior != null && now < prior.stickyUntilTick()
                ? SpatialEvaluator.REPOSITION_STICKY_MARGIN : SpatialEvaluator.SWITCH_MARGIN;
        SpatialEvaluator.Scored chosen;
        String decision;
        if (committed != null && best.total() - committed.total() <= margin) {
            chosen = committed;
            decision = committed == best ? "kept:best" : "kept:within-margin";
        } else {
            chosen = best;
            decision = committed != null ? "switched:margin-exceeded"
                    : prior == null ? "new" : prior.cellId() == STOPPED ? "new:retry-after-stop" : "new:commitment-unreachable";
        }

        // Route finalists: at most the selection share of the four-query budget.
        GridPosition target = atlas.cell(chosen.cellId());
        Optional<GridPosition> heading = player.mover().destination();
        boolean noRouteNeeded = heading.isPresent() ? heading.get().equals(target) : here.equals(target);
        List<GridPosition> path = null;
        int routeCellsBefore = -1;
        if (!noRouteNeeded) {
            Optional<List<GridPosition>> first = budget.remainingForSelection() > 0
                    ? routeQuery(player, now, here, target) : Optional.empty();
            if (first.isPresent()) {
                path = first.get();
                double pathCells = pathCells(path);
                routeCellsBefore = (int) Math.round(pathCells);
                SpatialEvaluator.Scored runnerUp = null;
                for (SpatialEvaluator.Scored candidate : scored) {
                    if (candidate != chosen) {
                        runnerUp = candidate;
                        break;
                    }
                }
                if (runnerUp != null && committed != chosen
                        && pathCells > DETOUR_FACTOR * SpatialEvaluator.octile(here, target) + DETOUR_SLACK_CELLS
                        && budget.remainingForSelection() > 0) {
                    GridPosition alternative = atlas.cell(runnerUp.cellId());
                    Optional<List<GridPosition>> second = alternative.equals(here) ? Optional.of(List.of(here))
                            : routeQuery(player, now, here, alternative);
                    if (second.isPresent()) {
                        SpatialEvaluator.Scored routedChosen = evaluator.withRouteTravel(request, chosen, pathCells);
                        SpatialEvaluator.Scored routedRunner = evaluator.withRouteTravel(request, runnerUp,
                                pathCells(second.get()));
                        if (routedRunner.total() > routedChosen.total()) {
                            chosen = runnerUp;
                            path = second.get();
                            decision = decision + ";route-rerank";
                        }
                    }
                }
            } else {
                int fallback = shortlist.discovery().fallbackId();
                Optional<List<GridPosition>> fallbackPath = fallback >= 0 && fallback != chosen.cellId()
                        ? routeQuery(player, now, here, atlas.cell(fallback)) : Optional.empty();
                if (fallbackPath.isPresent()) {
                    int fallbackId = fallback;
                    chosen = scored.stream().filter(c -> c.cellId() == fallbackId).findFirst()
                            .orElse(evaluator.score(request, List.of(fallbackId)).get(0));
                    path = fallbackPath.get();
                    decision = "fallback:first-reachable";
                } else if (prior != null && commitmentId >= 0) {
                    recordDecision(player, zone, key, now, commitmentId, "kept:no-route-within-budget", budget, inspected,
                            fallbackReason, threat.label(), override, scored, -1, commitmentId);
                    return new ReviewOutcome(commitmentId, null, false);
                } else {
                    recordDecision(player, zone, key, now, -1, "stopped:no-route-within-budget", budget, inspected,
                            fallbackReason, threat.label(), override, scored, -1, -1);
                    return new ReviewOutcome(-1, null, false);
                }
            }
        }
        // Roadmap §2.1-D: the selection's direct route (already searched, so free) goes
        // through the route policy, which may add one risk-aware query; a destination
        // already being followed is re-planned only on a meaningful route invalidation.
        RoutePolicy.Plan plan = null;
        boolean replanned = false;
        GridPosition chosenCell = atlas.cell(chosen.cellId());
        if (path != null) {
            plan = planRoute(player, round, now, chosenCell, zoneDeadline(player, round, chosenCell), path, key, "review");
        } else if (heading.isPresent() && heading.get().equals(chosenCell)) {
            String invalidation = routeInvalidation(player, round, now, chosenCell);
            if (invalidation != null) {
                plan = planRoute(player, round, now, chosenCell, zoneDeadline(player, round, chosenCell), null, key,
                        "replan:" + invalidation);
                replanned = plan.routed();
                decision = decision + ";route-replan:" + invalidation;
            }
        }
        recordDecision(player, zone, key, now, chosen.cellId(), decision, budget, inspected, fallbackReason,
                threat.label(), override, scored, best.cellId(), commitmentId);
        return new ReviewOutcome(chosen.cellId(), plan, replanned);
    }

    /** Builds and caches the immutable diagnostic record of one review. */
    private void recordDecision(Player player, ZoneId zone, String key, int now, int selectedId, String decision,
            RouteBudget budget, int inspected, String fallbackReason, String threat, String override,
            List<SpatialEvaluator.Scored> scored, int bestId, int commitmentId) {
        SpatialAtlas atlas = spatial().atlas();
        List<SpatialSnapshot.Candidate> candidates = new ArrayList<>();
        for (SpatialEvaluator.Scored candidate : scored) {
            if (candidates.size() >= SpatialSnapshot.MAX_CANDIDATES) {
                break;
            }
            List<SpatialSnapshot.ScoreTerm> terms = new ArrayList<>();
            for (int i = 0; i < SpatialProfile.TERM_LABELS.length; i++) {
                terms.add(new SpatialSnapshot.ScoreTerm(SpatialProfile.TERM_LABELS[i], candidate.terms().get(i)));
            }
            List<String> evidence = new ArrayList<>();
            evidence.add(candidate.member() ? "zone-member" : "critical-anchor");
            if (candidate.cellId() == commitmentId) evidence.add("prior-commitment");
            evidence.add("threat=" + threat);
            String label;
            if (candidate.cellId() == selectedId) {
                label = "selected";
            } else if (candidate.cellId() == bestId) {
                label = "rejected:" + decision;
            } else {
                label = "rejected:lower-score";
            }
            candidates.add(new SpatialSnapshot.Candidate(atlas.cell(candidate.cellId()), candidate.total(), terms,
                    evidence, label));
        }
        SpatialSnapshot.Review review = new SpatialSnapshot.Review(now, key,
                selectedId >= 0 ? Optional.of(atlas.cell(selectedId)) : Optional.empty(), decision, budget.used(),
                budget.refused(), inspected, Math.min(scored.size(), SpatialSnapshot.MAX_CANDIDATES), fallbackReason,
                threat, override);
        spatialDecisions.put(player.id(), new SpatialDecision(zone, List.copyOf(scored), List.copyOf(candidates), review));
    }

    /** Profile for a zone action: post-plant retake/bomb defense at the bomb site,
     *  otherwise the side's hold/push profile, with Fallback/Trade keeping their own. */
    private SpatialProfile profileFor(TacticalAction action, Player player, ZoneId zone, RoundState round) {
        if (action instanceof Fallback) {
            return SpatialProfile.FALLBACK;
        }
        if (action instanceof Trade) {
            return SpatialProfile.TRADE;
        }
        boolean atBombSite = plantedSite(round).map(zone::equals).orElse(false);
        if (player.side() == Side.CT) {
            return atBombSite ? SpatialProfile.RETAKE : SpatialProfile.HOLD;
        }
        return atBombSite ? SpatialProfile.BOMB_DEFENSE : SpatialProfile.PUSH;
    }

    /** Public objective state: the planted (or being-defused) bomb's site. */
    private static Optional<ZoneId> plantedSite(RoundState round) {
        return switch (round.bomb().state()) {
            case Planted planted -> Optional.of(planted.site());
            case Defusing defusing -> Optional.of(defusing.site());
            default -> Optional.empty();
        };
    }

    /** Public objective state: the planted bomb cell's world ID, or -1. */
    private int bombCellId(RoundState round) {
        GridPosition cell = switch (round.bomb().state()) {
            case Planted planted -> planted.position();
            case Defusing defusing -> defusing.position();
            default -> null;
        };
        return cell == null ? -1 : spatial().atlas().cellId(cell);
    }

    /**
     * Picks the single permitted-information threat reference for directional terms:
     * the public planted bomb for a retake; else this player's strongest decayed enemy
     * belief (confidence at least 0.25, lowest enemy ID on ties); else the static enemy
     * spawn zone every player knows from the map; else none. Never reads an enemy
     * position, intention or unobserved hazard.
     */
    private SpatialEvaluator.ThreatRef threatFor(Player player, SpatialProfile profile, int bombId, int now) {
        SpatialObjectives objectives = spatial().objectives();
        if (profile == SpatialProfile.RETAKE && bombId >= 0) {
            return new SpatialEvaluator.ThreatRef(null, bombId, "public:planted-bomb");
        }
        if (simulator != null) {
            BeliefState beliefs = simulator.beliefStateOf(player.id());
            ZoneId bestZone = null;
            double bestConfidence = 0.25;
            for (Player other : ordered) {
                if (other.side() == player.side()) {
                    continue;
                }
                Optional<EnemyBelief> belief = beliefs.beliefAbout(other.id());
                if (belief.isEmpty() || !objectives.zones().contains(belief.get().lastKnownZone())) {
                    continue;
                }
                double confidence = BeliefState.decayedConfidence(belief.get(), now, player.attributes().gameSense());
                if (confidence >= bestConfidence && (bestZone == null || confidence > bestConfidence)) {
                    bestConfidence = confidence;
                    bestZone = belief.get().lastKnownZone();
                }
            }
            if (bestZone != null) {
                return new SpatialEvaluator.ThreatRef(bestZone, -1, "belief:" + bestZone.value());
            }
        }
        ZoneId enemySpawn = new ZoneId(player.side() == Side.T ? "CT_SPAWN" : "T_SPAWN");
        if (objectives.zones().contains(enemySpawn)) {
            return new SpatialEvaluator.ThreatRef(enemySpawn, -1, "static:enemy-spawn");
        }
        return SpatialEvaluator.ThreatRef.none();
    }

    /** Own-team intents: each living teammate's committed destination while it still
     *  executes a zone action, else its current cell. Soft: used only by the support and
     *  spacing terms, never to exclude a cell. */
    private List<Integer> teammateAnchors(Player player) {
        SpatialAtlas atlas = spatial().atlas();
        List<Integer> anchors = new ArrayList<>();
        for (Player teammate : ordered) {
            if (teammate == player || !teammate.alive() || teammate.side() != player.side()) {
                continue;
            }
            SpatialCommitment commitment = spatialCommitments.get(teammate.id());
            TacticalAction action = currentActionFor(teammate.id());
            int anchor = commitment != null && commitment.cellId() != STOPPED && action instanceof ZoneObjective zoneAction
                    && zoneAction.zone().equals(commitment.zone())
                    ? commitment.cellId() : atlas.cellId(map.gridPositionOf(teammate.mover().position()));
            if (anchor >= 0) {
                anchors.add(anchor);
            }
        }
        return anchors;
    }

    /**
     * CT retake critical anchors for one site: the {@link SiteEntry#holdPosition()}
     * doorway and {@link SiteEntry#stagingPoint()} of each CT-side entry, computed once
     * per map geometry and site from the map's own static analysis ({@link
     * SiteEntryComputer}) and cached process-wide. Empty on maps without a {@code
     * CT_SPAWN} or without computable entries.
     */
    private List<Integer> retakeAnchors(ZoneId site) {
        SpatialAtlas atlas = spatial().atlas();
        String key = atlas.identity().geometryHash() + "|" + site.value();
        synchronized (RETAKE_ANCHOR_CACHE) {
            List<Integer> cached = RETAKE_ANCHOR_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
        }
        List<Integer> anchors = new ArrayList<>();
        try {
            TravelTimeField ctSpawnField = TravelTimeComputer.compute(map, new ZoneId("CT_SPAWN"));
            LinkedHashSet<Integer> ids = new LinkedHashSet<>();
            for (SiteEntry entry : SiteEntryComputer.compute(map, site, Side.CT, ctSpawnField)) {
                ids.add(atlas.cellId(entry.holdPosition()));
                ids.add(atlas.cellId(entry.stagingPoint()));
            }
            ids.stream().filter(id -> id >= 0).limit(MAX_RETAKE_ANCHORS).forEach(anchors::add);
        } catch (IllegalArgumentException | IllegalStateException noAnalysis) {
            // no CT spawn / no computable entry: retake falls back to in-site scoring
        }
        List<Integer> result = List.copyOf(anchors);
        synchronized (RETAKE_ANCHOR_CACHE) {
            RETAKE_ANCHOR_CACHE.put(key, result);
        }
        return result;
    }

    /** After a Reposition wins, the new cell becomes the zone's hold commitment with a
     *  temporary larger switch margin, so the next review does not walk straight back. */
    private void commitReposition(Player player, RoundState round, GridPosition cell, int now) {
        ZoneId zone = Perception.zoneOf(map, player);
        SpatialEvaluator evaluator = spatial();
        int cellId = evaluator.atlas().cellId(cell);
        if (zone == null || cellId < 0 || !evaluator.objectives().zones().contains(zone)) {
            return;
        }
        TacticalAction holdHere = player.side() == Side.CT ? new Hold(zone) : new Push(zone);
        int bombId = bombCellId(round);
        SpatialProfile profile = profileFor(holdHere, player, zone, round);
        spatialCommitments.put(player.id(), new SpatialCommitment(profile.name() + "|" + zone.value() + "|" + bombId,
                zone, cellId, now, now + REPOSITION_COOLDOWN_TICKS));
    }

    private void legacyMoveToZoneAndStop(Player player, RoundState round, ZoneId zone, int now, boolean force) {
        if (zone.equals(Perception.zoneOf(map, player))) {
            return;
        }
        if (!force && player.mover().isMoving()) {
            return;
        }
        pathTo(player, round, now, nearestCellInZone(player, zone), null, "legacy-zone:" + zone.value());
    }

    private void moveToCellAndStop(Player player, RoundState round, int now, GridPosition cell, boolean force) {
        if (cell.equals(map.gridPositionOf(player.mover().position()))) {
            return;
        }
        if (!force && player.mover().isMoving()) {
            return;
        }
        pathTo(player, round, now, Optional.of(cell), null, "reposition");
    }

    /** Plans and follows a route to {@code target} through the route policy; a null
     *  {@code deadline} means the zone-movement deadline for that cell. */
    private void pathTo(Player player, RoundState round, int now, Optional<GridPosition> target,
            RoutePolicy.Deadline deadline, String purpose) {
        if (target.isEmpty()) {
            return;
        }
        GridPosition cell = target.get();
        RoutePolicy.Plan plan = planRoute(player, round, now, cell,
                deadline != null ? deadline : zoneDeadline(player, round, cell), null, purpose, "objective");
        if (plan.routed()) {
            follow(player, cell, plan);
        }
    }

    /** Follows a planned route and records it as the player's route commitment and
     *  intended stopping cell (the soft teammate reservation {@link #takenByTeammate} reads). */
    private void follow(Player player, GridPosition cell, RoutePolicy.Plan plan) {
        destinations.put(player.id(), cell);
        followUnreserved(player, cell, plan);
    }

    /** Follows a planned route without a stopping-cell reservation — dedicated objective
     *  targets (bomb/defuse cell), which never reserved one before §2.1-D either. */
    private void followUnreserved(Player player, GridPosition cell, RoutePolicy.Plan plan) {
        player.mover().followPath(plan.path());
        routeCommitments.put(player.id(), new RouteCommitment(cell, plan.kind(), plan.threatKey(), plan.ownSmokes()));
    }

    /** Whether {@code plan} is a routed plan starting at the player's current cell and
     *  ending at {@code target} — i.e. directly followable without searching again. */
    private boolean plannedFromHereTo(Player player, RoutePolicy.Plan plan, GridPosition target) {
        if (plan == null || !plan.routed()) {
            return false;
        }
        List<GridPosition> path = plan.path();
        return path.get(0).equals(map.gridPositionOf(player.mover().position()))
                && path.get(path.size() - 1).equals(target);
    }

    /**
     * The single route-policy entry point for every tactical movement (roadmap §2.1-D
     * "audit every tactical movement call"): zone realization, re-paths, Peek legs,
     * Reposition, plant, defuse and pickup all call this, and it draws its (at most two)
     * A* queries from the player's shared per-tick {@link RouteBudget}. The risk basis is
     * {@link #routeThreat} plus the own-team entries of the player's shared hazard
     * knowledge ({@link #ownTeamSmokes}) — permitted information only. Caches the plan for
     * diagnostics.
     *
     * @return the plan (never null); follow it only if {@link RoutePolicy.Plan#routed()}
     */
    private RoutePolicy.Plan planRoute(Player player, RoundState round, int now, GridPosition to,
            RoutePolicy.Deadline deadline, List<GridPosition> knownDirect, String purpose, String trigger) {
        GridPosition from = map.gridPositionOf(player.mover().position());
        SpatialEvaluator.ThreatRef threat = routeThreat(player, round, now);
        RouteBudget budget = budget(player, now);
        RoutePolicy.Plan plan = routes().plan(budget, from, player.mover().position(), unitsPerTick(player), to,
                threat, deadline, knownDirect, ownTeamSmokes(player));
        maxRouteQueriesObserved = Math.max(maxRouteQueriesObserved, budget.used());
        routePlans.put(player.id(), diagnostic(now, purpose, trigger, to, plan));
        return plan;
    }

    /** Builds the immutable diagnostic record of one plan. */
    private static SpatialSnapshot.RoutePlan diagnostic(int now, String purpose, String trigger, GridPosition to,
            RoutePolicy.Plan plan) {
        String status = switch (plan.status()) {
            case ROUTED -> "routed";
            case NO_ROUTE -> "no-route";
            case BUDGET_REFUSED -> "budget-refused";
        };
        String risk = plan.ownSmokes().isEmpty() ? plan.threat()
                : plan.threat() + "+own-smoke:" + plan.ownSmokes().stream().map(String::valueOf)
                        .collect(java.util.stream.Collectors.joining(","));
        return new SpatialSnapshot.RoutePlan(now, purpose, trigger, to, status, plan.kind().label(), plan.reason(),
                risk, plan.deadline().present() ? Optional.of(plan.deadline().availableTicks()) : Optional.empty(),
                plan.deadline().label(), Optional.ofNullable(plan.direct()).map(TacticalAi::diagnostic),
                Optional.ofNullable(plan.riskAware()).map(TacticalAi::diagnostic), plan.queries(), plan.nextCorner(),
                plan.path().size());
    }

    private static SpatialSnapshot.RouteCost diagnostic(RoutePolicy.Cost cost) {
        return new SpatialSnapshot.RouteCost(cost.cells(), cost.risk(), cost.travelTicks());
    }

    /**
     * Roadmap §2.1-D route-level invalidation of a destination the mover is already
     * heading to: the permitted threat reference the committed route was costed against
     * changed (strong evidence), an own-team smoke the committed plan did not price now
     * covers a cell of the remaining route (once per smoke: the replan prices it), or
     * the committed risk-aware corridor's remaining travel
     * would now miss the objective deadline (a deadline crossing — the replacement is
     * direct, so it invalidates once). A destination change, new call or bomb event
     * already arrive as a new commitment key. Checked only at reviews, so repeated
     * identical invalidations coalesce.
     *
     * @return the invalidation reason, or null to retain the route
     */
    private String routeInvalidation(Player player, RoundState round, int now, GridPosition destination) {
        RouteCommitment committed = routeCommitments.get(player.id());
        if (committed == null || !committed.destination().equals(destination)) {
            return null;
        }
        if (!committed.threatKey().equals(routeThreat(player, round, now).key())) {
            return "threat-changed";
        }
        List<GridPosition> remainingRoute = null;
        for (HazardKnowledge.KnownSmoke smoke : ownTeamSmokes(player)) {
            if (committed.ownSmokes().contains(smoke.throwId())) {
                continue;
            }
            if (remainingRoute == null) {
                remainingRoute = player.mover().remainingRoute(player.mover().remainingWaypointCount());
            }
            if (remainingRoute.stream().anyMatch(smoke::covers)) {
                return "own-smoke";
            }
        }
        if (committed.kind() == RoutePolicy.Kind.RISK_AWARE) {
            RoutePolicy.Deadline deadline = zoneDeadline(player, round, destination);
            int remaining = RoutePolicy.travelTicks(map,
                    player.mover().remainingRoute(player.mover().remainingWaypointCount()),
                    player.mover().position(), unitsPerTick(player));
            if (deadline.present() && remaining > deadline.availableTicks()) {
                return "deadline";
            }
        }
        return null;
    }

    /**
     * The permitted threat reference route risk is measured against: the public planted
     * bomb for a CT once planted, otherwise the same belief/static-spawn reference the
     * destination scorer uses ({@link #threatFor}). Never an enemy position or hazard.
     */
    private SpatialEvaluator.ThreatRef routeThreat(Player player, RoundState round, int now) {
        int bombId = bombCellId(round);
        SpatialProfile basis = player.side() == Side.CT && bombId >= 0 ? SpatialProfile.RETAKE : SpatialProfile.HOLD;
        return threatFor(player, basis, bombId, now);
    }

    /**
     * The route's only dynamic hazard input: the {@link HazardKnowledge.Source#OWN_TEAM}
     * entries of this player's one shared hazard-knowledge snapshot ({@link
     * RoundSimulator#hazardKnowledgeOf}) — the same snapshot facing preference reads, so
     * route and facing can never disagree about the team's own smokes. The simulator
     * rebuilds those entries before this driver runs each tick, so they are this tick's
     * active own-team smokes with no lag. Deliberately own-team-only: an enemy smoke the
     * player observed is a facing preference, not a route term (DECISIONS.md "Hazard
     * knowledge: one simulator-owned snapshot"); never fire, whose route preference stays
     * behind its capability gate.
     */
    private List<HazardKnowledge.KnownSmoke> ownTeamSmokes(Player player) {
        return simulator == null ? List.of() : simulator.hazardKnowledgeOf(player.id()).ownTeam();
    }

    /**
     * Objective deadline on zone movement (roadmap §2.1-D): for a CT while the bomb is
     * planted, travel to {@code destination} plus a lower bound of the onward trip to the
     * bomb, the player's own defuse duration, one start tick and {@link
     * #DEFUSE_SAFETY_MARGIN_TICKS} must fit the fuse; none otherwise.
     */
    private RoutePolicy.Deadline zoneDeadline(Player player, RoundState round, GridPosition destination) {
        if (player.side() != Side.CT || !(round.bomb().state() instanceof Planted planted)) {
            return RoutePolicy.Deadline.NONE;
        }
        double unitsPerTick = unitsPerTick(player);
        int onward = unitsPerTick > 0
                ? (int) Math.floor(SpatialEvaluator.octile(destination, planted.position()) * map.cellSize() / unitsPerTick)
                : 0;
        return new RoutePolicy.Deadline(defuseRouteDeadline(player, round, planted).availableTicks() - onward,
                "fuse-after-onward-defuse");
    }

    /** Objective deadline on the defuse approach: the fuse minus this player's own defuse
     *  duration, one start tick and {@link #DEFUSE_SAFETY_MARGIN_TICKS}. */
    private RoutePolicy.Deadline defuseRouteDeadline(Player player, RoundState round, Planted planted) {
        return new RoutePolicy.Deadline(planted.fuseTicksRemaining() - player.expectedDefuseTicks(round.rules().defuseTicks())
                - 1 - DEFUSE_SAFETY_MARGIN_TICKS, "fuse-defuse");
    }

    /** Objective deadline on the carrier's plant approach: the public round clock minus
     *  the plant duration, one start tick and {@link #DEFUSE_SAFETY_MARGIN_TICKS}. */
    private RoutePolicy.Deadline plantDeadline(Player player, RoundState round) {
        if (!(round.bomb().state() instanceof Carried carried) || !carried.carrierId().equals(player.id())) {
            return RoutePolicy.Deadline.NONE;
        }
        return new RoutePolicy.Deadline(round.roundTicksRemaining() - round.rules().plantTicks() - 1
                - DEFUSE_SAFETY_MARGIN_TICKS, "round-clock-plant");
    }

    private static double unitsPerTick(Player player) {
        return player.mover().speedUnitsPerSecond() * io.github.unofficialret3.cssim.engine.core.Engine.TICK_MS / 1000.0;
    }

    /** The direct (time-only) selection query every destination finalist, runner-up and
     *  fallback check uses — through the player's per-tick shared four-query {@link
     *  RouteBudget}, the single choke point for every A* query this driver makes. */
    private Optional<List<GridPosition>> routeQuery(Player player, int now, GridPosition from, GridPosition to) {
        RouteBudget budget = budget(player, now);
        Optional<List<GridPosition>> path = budget.findPath(map, from, to);
        maxRouteQueriesObserved = Math.max(maxRouteQueriesObserved, budget.used());
        return path;
    }

    private RouteBudget budget(Player player, int now) {
        Execution exec = executions.get(player.id());
        if (exec.budgetTick != now || exec.budget == null) {
            exec.budget = new RouteBudget();
            exec.budgetTick = now;
        }
        return exec.budget;
    }

    private static double pathCells(List<GridPosition> path) {
        double cells = 0;
        for (int i = 1; i < path.size(); i++) {
            cells += SpatialEvaluator.octile(path.get(i - 1), path.get(i));
        }
        return cells;
    }

    /** Lazily resolves this map's immutable atlas and objective catalog through the
     *  process-wide deterministic repository (a packaged artifact when one was loaded,
     *  otherwise the documented deterministic reconstruction). */
    private SpatialEvaluator spatial() {
        if (spatialEvaluator == null) {
            SpatialAtlas atlas = SpatialAtlasRepository.ACTIVE.resolve(map, Optional.empty());
            SpatialObjectives objectives = SpatialAtlasRepository.ACTIVE.resolveObjectives(map, atlas);
            spatialEvaluator = new SpatialEvaluator(map, atlas, objectives);
        }
        return spatialEvaluator;
    }

    /** Lazily creates this round's route policy over the same atlas (roadmap §2.1-D). */
    private RoutePolicy routes() {
        if (routePolicy == null) {
            routePolicy = new RoutePolicy(map, spatial());
        }
        return routePolicy;
    }

    /** Nearest reachable cell of a zone, free of teammates first — kept for dedicated
     *  objective pursuit (plant), peek return and zones outside the objective catalog.
     *  Reachability is the atlas's connected component (identical to "A* finds a
     *  path", same neighbor rules) rather than one A* per rejected cell. */
    private Optional<GridPosition> nearestCellInZone(Player player, ZoneId zone) {
        List<GridPosition> candidates = map.walkableCellsInZone(zone);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        GridPosition start = map.gridPositionOf(player.mover().position());
        var free = candidates.stream().filter(cell -> !takenByTeammate(player, cell)).toList();
        Optional<GridPosition> available = reachableCellByDistance(start, free, false);
        // A full zone remains reachable, including when its only free cells are disconnected.
        return available.isPresent() ? available : reachableCellByDistance(start, candidates, false);
    }

    /** Walkability alone does not imply connectivity; soft reservations may not make a reachable zone unreachable. */
    private Optional<GridPosition> reachableCellByDistance(GridPosition start, List<GridPosition> candidates, boolean farthest) {
        SpatialAtlas atlas = spatial().atlas();
        int startId = atlas.cellId(start);
        if (startId < 0) {
            return Optional.empty();
        }
        return candidates.stream().sorted(java.util.Comparator.comparingDouble(cell -> (farthest ? -1 : 1) * gridDistance(start, cell)))
                .filter(cell -> {
                    int id = atlas.cellId(cell);
                    return id >= 0 && atlas.reachable(startId, id);
                }).findFirst();
    }

    /**
     * The single {@link Reposition} candidate's target (roadmap §2.1-C: keep one
     * Reposition candidate, pick its cell deterministically — adding spatial candidates
     * to the action list would change Gaussian extreme-value selection and RNG use).
     * Prefers, in order: the best-scored cell of this player's retained review for the
     * current zone at least {@link #REPOSITION_MIN_CELLS} away and not held by a
     * teammate; the zone's static tile representatives by static score under the same
     * rule; the same ranked lists without the distance rule (zones too small for it);
     * then the nearest other reachable zone cell. Eligibility is unchanged from the
     * old farthest-cell rule: present exactly when the zone has another reachable cell.
     * Reads retained/static data only — no new review, no A*, no randomness.
     */
    private Optional<GridPosition> pickRepositionCell(Player player, RoundState round, int now) {
        ZoneId zone = Perception.zoneOf(map, player);
        if (zone == null) {
            return Optional.empty();
        }
        SpatialEvaluator evaluator = spatial();
        SpatialAtlas atlas = evaluator.atlas();
        GridPosition current = map.gridPositionOf(player.mover().position());
        int currentId = atlas.cellId(current);
        if (currentId < 0) {
            return Optional.empty();
        }
        if (evaluator.objectives().zones().contains(zone)) {
            List<Integer> ordered = new ArrayList<>();
            SpatialDecision retained = spatialDecisions.get(player.id());
            if (retained != null && retained.zone().equals(zone)) {
                retained.scored().forEach(scored -> ordered.add(scored.cellId()));
            }
            TacticalAction holdHere = player.side() == Side.CT ? new Hold(zone) : new Push(zone);
            SpatialProfile profile = profileFor(holdHere, player, zone, round);
            ordered.addAll(evaluator.index(zone, threatFor(player, profile, bombCellId(round), now)).representatives());
            // Passes: far enough and free, far enough, then (small zones) any ranked
            // alternative free, then any ranked alternative.
            for (int pass = 0; pass < 4; pass++) {
                boolean requireDistance = pass < 2;
                boolean allowTaken = pass % 2 == 1;
                for (int id : ordered) {
                    if (id == currentId || !evaluator.objectives().contains(zone, id) || !atlas.reachable(currentId, id)) {
                        continue;
                    }
                    GridPosition cell = atlas.cell(id);
                    if ((!requireDistance || SpatialEvaluator.octile(current, cell) >= REPOSITION_MIN_CELLS)
                            && (allowTaken || !takenByTeammate(player, cell))) {
                        return Optional.of(cell);
                    }
                }
            }
        }
        var others = map.walkableCellsInZone(zone).stream().filter(cell -> !cell.equals(current)).toList();
        var free = others.stream().filter(cell -> !takenByTeammate(player, cell)).toList();
        var available = reachableCellByDistance(current, free, false);
        return available.isPresent() ? available : reachableCellByDistance(current, others, false);
    }

    /** Only teammate positions and their own intended destinations are known; enemies never reserve cells. */
    private boolean takenByTeammate(Player player, GridPosition cell) {
        for (Player teammate : ordered) {
            if (teammate == player || !teammate.alive() || teammate.side() != player.side()) continue;
            if (map.gridPositionOf(teammate.mover().position()).equals(cell)
                    || (teammate.mover().isMoving() && cell.equals(destinations.get(teammate.id())))) return true;
        }
        return false;
    }

    private ZoneId nearestSiteTo(Player player) {
        Position pos = player.mover().position();
        Position centerA = map.zoneCenter(siteA);
        Position centerB = map.zoneCenter(siteB);
        double distanceA = StrictMath.hypot(pos.x() - centerA.x(), pos.y() - centerA.y());
        double distanceB = StrictMath.hypot(pos.x() - centerB.x(), pos.y() - centerB.y());
        return distanceA <= distanceB ? siteA : siteB;
    }

    private static double gridDistance(GridPosition a, GridPosition b) {
        return StrictMath.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private static double distanceBetween(Position a, Position b) {
        return StrictMath.hypot(a.x() - b.x(), a.y() - b.y());
    }

    private void commit(Execution exec, TacticalAction action, int now) {
        exec.action = action;
        exec.committedAtTick = now;
        exec.peekPhase = null;
    }

    // ---- Tracking --------------------------------------------------------------------

    private void trackZone(Player player) {
        ZoneId zoneNow = Perception.zoneOf(map, player);
        if (zoneNow == null) {
            return;
        }
        ZoneId zoneBefore = currentZone.get(player.id());
        if (zoneBefore != null && !zoneBefore.equals(zoneNow)) {
            previousZone.put(player.id(), zoneBefore);
        }
        currentZone.put(player.id(), zoneNow);
    }

    private void updateFacing(Player player) {
        Position current = player.mover().position();
        Position previous = lastPosition.get(player.id());
        double dx = current.x() - previous.x();
        double dy = current.y() - previous.y();
        if (StrictMath.hypot(dx, dy) > 1e-6) {
            facing.put(player.id(), Math.toDegrees(StrictMath.atan2(dy, dx)));
        }
        lastPosition.put(player.id(), current);
    }

    /**
     * Observes the immutable committed action, including Rotate relabeling, without scoring again.
     * Used by encounter diagnostics and the viewer; consumes no RNG and changes no state.
     * @param id player identity
     * @return committed action, or null before a decision or for an unknown identity
     */
    public TacticalAction currentActionFor(PlayerId id) {
        Execution exec = executions.get(id);
        return exec == null ? null : exec.action;
    }

    /**
     * Exposes only the committed action's coarse zone so facing can rank procedural
     * approaches without receiving an authored angle or hidden enemy position.
     * @param id player identity
     * @return current zone intent, if the action names one
     */
    @Override
    public Optional<ZoneId> attentionZone(PlayerId id) {
        TacticalAction action = currentActionFor(id);
        return action instanceof ZoneObjective objective ? Optional.of(objective.zone())
                : action instanceof Peek peek ? Optional.of(peek.intoZone()) : Optional.empty();
    }
    /**
     * Returns the latest cached spatial destination review's scored candidates for one
     * player (roadmap §2.1-C diagnostics), best-first — exactly the immutable list
     * computed alongside the real decision. Consumes no RNG and never rescores.
     *
     * @param id player identity
     * @return the candidates, bounded to {@link SpatialSnapshot#MAX_CANDIDATES}; empty
     *         before the player's first spatial review or for an unknown identity
     */
    public List<SpatialSnapshot.Candidate> spatialCandidatesFor(PlayerId id) {
        SpatialDecision decision = spatialDecisions.get(id);
        return decision == null ? List.of() : decision.candidates();
    }

    /**
     * Returns the latest cached spatial destination review summary for one player
     * (roadmap §2.1-C diagnostics): commitment key, selected cell, switch/rejection
     * decision, route-query counters and any objective-deadline override. Consumes no
     * RNG and never rescores.
     *
     * @param id player identity
     * @return the review summary, absent before the player's first spatial review or
     *         for an unknown identity
     */
    public Optional<SpatialSnapshot.Review> spatialReviewFor(PlayerId id) {
        SpatialDecision decision = spatialDecisions.get(id);
        return decision == null ? Optional.empty() : Optional.of(decision.review());
    }

    /**
     * Returns the latest cached route-policy plan for one player (roadmap §2.1-D
     * diagnostics): selected direct or risk-aware corridor, cost breakdown, next-corner
     * preview, deadline and selection reason — exactly as computed with the real movement
     * decision. Consumes no RNG and never re-plans.
     *
     * @param id player identity
     * @return the plan summary, absent before the player's first planned route or for an
     *         unknown identity
     */
    public Optional<SpatialSnapshot.RoutePlan> routePlanFor(PlayerId id) {
        return Optional.ofNullable(routePlans.get(id));
    }

    /** Package-private test seam: runs the urgent-defuse deadline check for {@code player}
     *  at {@code now} after exhausting that tick's route budget, so the refused-query
     *  branch (unreachable in normal ticks, where the check is the first query) can be
     *  verified. Returns {@code "feasible=<b> urgent=<b> <trace>"}. */
    String defuseDeadlineWithExhaustedBudgetForTesting(Player player, RoundState round, int now) {
        RouteBudget budget = budget(player, now);
        GridPosition here = map.gridPositionOf(player.mover().position());
        while (budget.remaining() > 0) {
            budget.query(map, here, here, List.of());
        }
        DefuseDeadline deadline = defuseDeadline(player, round, now);
        return "feasible=" + deadline.feasible() + " urgent=" + deadline.urgent() + " " + deadline.trace();
    }

    /** Package-private test seam: the most A* route queries any single player spent in
     *  one tick so far — the four-query aggregate budget must hold it at or below
     *  {@link RouteBudget#MAX_ROUTE_QUERIES}. */
    int maxRouteQueriesObserved() {
        return maxRouteQueriesObserved;
    }

    /** Package-private test seam: this tick's objective-deadline override trace for a
     *  player, blank if none applied at its latest action review. */
    String objectiveOverrideFor(PlayerId id) {
        return objectiveOverrides.getOrDefault(id, "");
    }

    /** Economic players use simulator-owned inventory; old experiments retain explicit fixed counters. */
    private int remainingUtility(Player player, UtilityKind kind) {
        return player.loadout().map(gear -> kind == UtilityKind.SMOKE ? gear.smokes() : gear.flashes())
                .orElseGet(() -> kind == UtilityKind.SMOKE ? smokesRemaining.get(player.id()) : flashesRemaining.get(player.id()));
    }

}
