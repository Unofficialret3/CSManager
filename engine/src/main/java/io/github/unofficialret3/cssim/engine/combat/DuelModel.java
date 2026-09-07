package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.Rng;

/**
 * Resolves duels probabilistically while keeping positions/timing real (roadmap 1.6):
 * {@code t_total = t_react + t_aim + t_damage} per combatant, winner is whoever's total
 * (plus noise) is lower. "Curve-based" variant (see the C3 write-up in conversation, not
 * yet mirrored into roadmap.md): modulator curves ease/saturate rather than scale
 * linearly, matching the response-curve approach F2 will reuse for utility AI.
 *
 * <p><b>Expectation is an external input, not computed here.</b> Roadmap C3:
 * "Reaktionszeit abhängig von Erwartung (später E1/E2)." Until the real Belief State
 * exists, whatever calls {@link #resolve} decides each {@link Combatant}'s
 * {@code expectation} — today that might be a flat default, a test scenario, or a
 * scripted scenario; later it's a real confidence value read off the Belief State. This
 * model never inspects geometry or history to guess it. That split is deliberate: it
 * means the swap from placeholder to real Belief State, whenever E1/E2 lands, touches
 * only the caller, never this class. Peeker's advantage falls out for free from the same
 * mechanism — the caller just gives the peeker an expectation near {@code 1.0} (they
 * chose the moment) and the holder whatever it actually knows; no "who initiated" flag
 * exists in this API at all.
 *
 * <p><b>{@code t_aim} is not weapon-specific</b>, except for a near-instant sniper
 * scope-in tax and the aim skill used. Every weapon category is otherwise "ready to
 * shoot" the instant its wielder is — real CS scoping is close enough to instant that
 * modeling a real delay would be wrong, not just uncalibrated. What varies by weapon is
 * which of {@link Combatant#attributes()}'s aim-family attributes apply: {@code aim}
 * always matters, and {@code rifling}/{@code awping} additionally scale it for their
 * categories (see {@link #effectiveAim(Combatant)}) — pistols read {@code aim} alone.
 * The other input is how well the shooter's crosshair was already placed (a blend of
 * {@code expectation} — was contact anticipated at all — and {@code gameSense}, which
 * governs how effectively that anticipation turns into an actually well-placed
 * crosshair, not just a vague sense something might happen).
 *
 * <p><b>{@code t_damage}'s headshot contribution is an expected value, not a per-shot
 * roll.</b> Modeling it as a real per-bullet dice roll would need a variable, unbounded
 * number of RNG draws per duel depending on how many shots a kill takes — correctness
 * doesn't require that; blending {@code headshotMultiplier} into one expected
 * damage-per-shot figure (skill-scaled) keeps this model's RNG footprint fixed at
 * exactly one draw per combatant, which is far easier to reason about under the fixed
 * consumption-order rule (roadmap 1.1) as more callers appear later.
 *
 * <p>All curve constants below are placeholders, deliberately not yet externalized into
 * a config record the way {@code RoundRules} externalizes bomb sites/timings — those are
 * legitimate per-match setup, these are calibration constants nobody can tune correctly
 * before Block D6/G3 produce real reference data to fit them against. Revisit once that
 * data exists.
 *
 * <p><b>{@link DuelResult#winnerHealthRemaining()} is derived, not simulated</b>
 * (roadmap C4). The loser never actually "fires" a discrete sequence of shots in this
 * model — but their {@code t_react}/{@code t_aim}/{@code t_damage} breakdown already
 * implies exactly when each of their shots *would* have landed. Asking "how many of
 * those landed before the winner's kill did" falls straight out of the same timing
 * model with no new mechanic and no new RNG draw — see {@link #partialDamageDealt}.
 * {@code shotsNeeded} targets the opponent's actual current {@link Combatant#health()},
 * not a fixed 100, so a fight against an already-wounded opponent (a trade's killer)
 * costs fewer shots for exactly the same reason it would in a real round.
 */
public final class DuelModel {

    private static final double BASE_REACT_MS = 500.0;
    private static final double MIN_REACT_MS = 50.0;
    private static final double REACT_SKILL_MAX_REDUCTION = 0.6;

    private static final double BASE_FLICK_MS = 200.0;
    private static final double SCOPE_IN_MS = 5.0;
    private static final double PRE_AIM_MAX_REDUCTION = 0.7;
    private static final double PRE_AIM_GAME_SENSE_FLOOR = 0.3;
    private static final double AIM_SKILL_MAX_REDUCTION = 0.5;
    private static final double CATEGORY_SKILL_FLOOR = 0.6;
    private static final double DISTANCE_MAX_FACTOR = 0.6;
    private static final double DISTANCE_SATURATION_UNITS = 700.0;

    private static final double HEADSHOT_CHANCE_BASE = 0.05;
    private static final double HEADSHOT_CHANCE_SCALE = 0.35;
    private static final double HEADSHOT_CHANCE_EXPONENT = 1.5;

    private static final double SIGMA_BASE_MS = 20.0;
    private static final double SIGMA_SCALE_MS = 200.0;
    private static final double SIGMA_EXPONENT = 2.0;

    private DuelModel() {
    }

    /**
     * Resolves a duel between two combatants.
     *
     * <p>Consumes exactly two RNG draws, {@code a}'s noise before {@code b}'s, every
     * call — same seed and same inputs always produce the same result (roadmap 1.1).
     *
     * @param a   the first combatant
     * @param b   the second combatant
     * @param rng the match's single RNG instance
     * @return the result: who won, both computed times, and the winner's remaining health
     */
    public static DuelResult resolve(Combatant a, Combatant b, Rng rng) {
        double aBaseTime = totalTime(a, b);
        double bBaseTime = totalTime(b, a);
        double aTime = aBaseTime + rng.nextGaussian() * sigma(a.attributes().consistency());
        double bTime = bBaseTime + rng.nextGaussian() * sigma(b.attributes().consistency());
        boolean aWon = aTime <= bTime;

        Combatant winner = aWon ? a : b;
        Combatant loser = aWon ? b : a;
        double winnerFinalTimeMs = aWon ? aTime : bTime;
        double damageTaken = partialDamageDealt(loser, winner, winnerFinalTimeMs);

        return new DuelResult(aWon, aTime, bTime, winner.health() - damageTaken);
    }

    /**
     * How much damage {@code attacker} managed to deal to {@code defender} before
     * {@code defender}'s kill landed at {@code cutoffTimeMs} — i.e. how many of
     * {@code attacker}'s shots (per their own {@code t_react}/{@code t_aim}/fire-rate
     * timeline) would have fired by then, capped one shot short of what would have been
     * {@code attacker}'s own killing blow, since {@code attacker} died first and so
     * cannot have gotten that far.
     *
     * @param attacker    the losing combatant, whose shot timeline is being replayed
     * @param defender    the winning combatant, whose kill ends {@code attacker}'s shots
     * @param cutoffTimeMs the winner's final (noise-included) total time
     * @return damage dealt to {@code defender}, always strictly less than
     *         {@code defender.health()}
     */
    static double partialDamageDealt(Combatant attacker, Combatant defender, double cutoffTimeMs) {
        double firstShotTimeMs = tReact(attacker) + tAim(attacker);
        if (cutoffTimeMs <= firstShotTimeMs) {
            return 0.0;
        }
        double intervalMs = 60_000.0 / attacker.weapon().roundsPerMinute();
        int shotsLanded = (int) (Math.floor((cutoffTimeMs - firstShotTimeMs) / intervalMs) + 1);
        int maxShots = shotsNeeded(attacker, defender) - 1;
        shotsLanded = Math.min(shotsLanded, Math.max(maxShots, 0));
        return shotsLanded <= 0 ? 0.0 : shotsLanded * effectiveDamagePerShot(attacker, defender);
    }

    static double totalTime(Combatant self, Combatant opponent) {
        return tReact(self) + tAim(self) + tDamage(self, opponent);
    }

    static double tReact(Combatant self) {
        double surprise = Math.pow(1 - self.expectation(), 2);
        double base = MIN_REACT_MS + (BASE_REACT_MS - MIN_REACT_MS) * surprise;
        double reactSkill = (self.attributes().reaction() + self.attributes().gameSense()) / 200.0;
        return base * (1 - Math.pow(reactSkill, 1.5) * REACT_SKILL_MAX_REDUCTION);
    }

    static double tAim(Combatant self) {
        double gameSenseFraction = self.attributes().gameSense() / 100.0;
        double preAimFactor = self.expectation()
                * (PRE_AIM_GAME_SENSE_FLOOR + (1 - PRE_AIM_GAME_SENSE_FLOOR) * gameSenseFraction);
        double aimFraction = effectiveAim(self);
        double distanceFactor = 1 + DISTANCE_MAX_FACTOR * (1 - Math.exp(-self.distance() / DISTANCE_SATURATION_UNITS));
        double movementFactor = movementPenalty(self.movementState());
        double scopeInMs = self.weapon().category() == WeaponCategory.SNIPER ? SCOPE_IN_MS : 0.0;

        return BASE_FLICK_MS
                * (1 - preAimFactor * PRE_AIM_MAX_REDUCTION)
                * (1 - Math.pow(aimFraction, 1.5) * AIM_SKILL_MAX_REDUCTION)
                * distanceFactor
                * movementFactor
                + scopeInMs;
    }

    /**
     * Combines {@code aim} with the weapon-family mastery attribute for {@code self}'s
     * equipped weapon (roadmap C3, added after the original 1.6 design): {@code aim}
     * always applies, and {@code rifling}/{@code awping} scale it for their categories
     * — down to {@link #CATEGORY_SKILL_FLOOR} of raw {@code aim} at zero mastery, up to
     * the full raw value at 100. Pistols read {@code aim} alone, unscaled.
     *
     * @param self the combatant whose effective aim skill to compute
     * @return effective aim skill, as a fraction in {@code [0, 1]}
     */
    static double effectiveAim(Combatant self) {
        double aimFraction = self.attributes().aim() / 100.0;
        double categoryFactor = switch (self.weapon().category()) {
            case PISTOL -> 1.0;
            case SMG, RIFLE -> categoryMasteryFactor(self.attributes().rifling());
            case SNIPER -> categoryMasteryFactor(self.attributes().awping());
        };
        return aimFraction * categoryFactor;
    }

    private static double categoryMasteryFactor(int masteryAttribute) {
        return CATEGORY_SKILL_FLOOR + (1 - CATEGORY_SKILL_FLOOR) * (masteryAttribute / 100.0);
    }

    static double movementPenalty(MovementState state) {
        return switch (state) {
            // Counter-strafing is a real CS skill: the instant you stop, you're at full
            // accuracy, not a moment later — so JUST_STOPPED carries no penalty over
            // STANDING. Only genuinely still-moving states are penalized.
            case STANDING, JUST_STOPPED -> 1.0;
            case WALKING -> 1.4;
            case RUNNING -> 2.0;
        };
    }

    static double tDamage(Combatant self, Combatant opponent) {
        int shots = shotsNeeded(self, opponent);
        double secondsBetweenShots = 60.0 / self.weapon().roundsPerMinute();
        return (shots - 1) * secondsBetweenShots * 1000.0;
    }

    /**
     * How many shots {@code self} needs to bring {@code opponent} from their current
     * {@link Combatant#health()} to zero.
     */
    static int shotsNeeded(Combatant self, Combatant opponent) {
        return (int) Math.ceil(opponent.health() / effectiveDamagePerShot(self, opponent));
    }

    static double effectiveDamagePerShot(Combatant self, Combatant opponent) {
        double fallOff = Math.pow(self.weapon().rangeModifier(), self.distance() / 500.0);
        double armorFactor = opponent.armored() ? self.weapon().armorPenetration() : 1.0;
        double aimFraction = effectiveAim(self);
        double headshotChance = HEADSHOT_CHANCE_BASE + HEADSHOT_CHANCE_SCALE * Math.pow(aimFraction, HEADSHOT_CHANCE_EXPONENT);
        double expectedMultiplier = headshotChance * self.weapon().headshotMultiplier() + (1 - headshotChance);
        return self.weapon().baseDamage() * expectedMultiplier * armorFactor * fallOff;
    }

    static double sigma(int consistency) {
        double consistencyFraction = consistency / 100.0;
        return SIGMA_BASE_MS + SIGMA_SCALE_MS * Math.pow(1 - consistencyFraction, SIGMA_EXPONENT);
    }
}
