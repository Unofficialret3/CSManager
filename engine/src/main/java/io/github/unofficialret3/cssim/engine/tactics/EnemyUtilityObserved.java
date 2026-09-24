package io.github.unofficialret3.cssim.engine.tactics;
import io.github.unofficialret3.cssim.engine.core.UtilityKind;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import java.util.Objects;
/** Positive evidence of recent enemy spending; no observation never proves absence.
 * @param zone visible enemy thrower's zone
 * @param kind observed utility
 * @param maxAgeTicks observation lifetime
 */
public record EnemyUtilityObserved(ZoneId zone, UtilityKind kind, int maxAgeTicks) implements CallPredicate {
    /** Validates content.
     * @throws NullPointerException for null zone/kind
     * @throws IllegalArgumentException for negative age
     */
    public EnemyUtilityObserved { Objects.requireNonNull(zone);Objects.requireNonNull(kind);if(maxAgeTicks<0) throw new IllegalArgumentException("Negative age"); }
    @Override public TriState evaluate(RestrictedRoundView view, GameplanAssignment assignment) {
        return view.enemyUtility().stream().anyMatch(e -> e.zone().equals(zone) && e.kind()==kind && e.tick()<=view.globalTick() && view.globalTick()-e.tick()<=maxAgeTicks) ? TriState.TRUE : TriState.UNKNOWN;
    }
}
