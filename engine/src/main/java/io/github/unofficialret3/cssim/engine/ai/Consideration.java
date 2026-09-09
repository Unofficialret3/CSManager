package io.github.unofficialret3.cssim.engine.ai;

/**
 * One named, independently-weighted factor in scoring a {@link TacticalAction}
 * candidate (roadmap F2: "Considerations mit Response-Kurven, Gewichte aus JSON").
 * Each implementation's response-curve *shape* is a small hardcoded Java formula — the
 * same spirit as {@code engine.combat.DuelModel}'s own hardcoded curve constants
 * (DECISIONS.md, 2026-09-07: calibration constants nobody can tune correctly before
 * real reference data exists) — while the *weight* {@code TacticalAi} gives this
 * consideration for a given action comes from {@code data/ai_weights.json}, looked up
 * by {@link #name()}.
 *
 * <p>Every implementation is oriented "higher always means more supportive of this
 * action" — a raw signal that would otherwise argue *against* an action (e.g. "many
 * enemies still unaccounted for" arguing against {@link Defuse}) is expressed as its
 * own higher-is-better consideration (e.g. {@code ThreatAbsenceConsideration}), never
 * as a negative weight on something else. This keeps every weight in
 * {@code ai_weights.json} a plain non-negative number.
 */
public interface Consideration {

    /**
     * Returns this consideration's stable name — the JSON key {@code TacticalAi} looks
     * its configured weight up by, per action.
     *
     * @return the consideration's name
     */
    String name();

    /**
     * Scores one candidate action for one player at one instant.
     *
     * @param ctx       the player/round/map/simulator/tick this candidate is scored in
     * @param candidate the action being considered
     * @return a score in {@code [0, 1]}; higher means more supportive of taking
     *         {@code candidate} right now
     */
    double score(TacticalContext ctx, TacticalAction candidate);
}
