package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.MapId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Deterministic baseline veto controller (J-07, roadmap J4 &#167;9): ranks the remaining
 * pool by one team's declared static map preference, banning the least preferred
 * remaining map and picking the most preferred one. A map absent from the declared
 * preference ranks last, among such maps tie-broken by stable {@link MapId} order — no
 * invented team training history, no RNG consumption.
 */
public final class VetoPlanner {
    private VetoPlanner() { }

    /** One recommended veto action.
     * @param map the recommended map
     * @param reason readable justification
     */
    public record Recommendation(MapId map, String reason) {
        /** Validates shape.
         * @throws NullPointerException if an argument is null
         */
        public Recommendation { Objects.requireNonNull(map); Objects.requireNonNull(reason); }
    }

    /** Computes one recommended ban or pick.
     * @param action {@link VetoAction#A_BAN}/{@link VetoAction#B_BAN} (ban) or
     *               {@link VetoAction#A_PICK}/{@link VetoAction#B_PICK} (pick)
     * @param remainingPool the pool not yet banned or picked, in any order
     * @param preference this team's declared map ranking, most preferred first; may be
     *                    partial or empty
     * @return the recommended map
     * @throws NullPointerException if an argument or element is null
     * @throws IllegalArgumentException if remainingPool is empty or action is {@link VetoAction#REMAINING}
     */
    public static Recommendation recommend(VetoAction action, List<MapId> remainingPool, List<MapId> preference) {
        Objects.requireNonNull(action); Objects.requireNonNull(remainingPool); Objects.requireNonNull(preference);
        if (remainingPool.isEmpty()) throw new IllegalArgumentException("Empty remaining pool");
        var ordered = new ArrayList<>(remainingPool);
        ordered.sort(Comparator.<MapId>comparingInt(m -> { int i = preference.indexOf(m); return i < 0 ? Integer.MAX_VALUE : i; })
                .thenComparing(MapId::value));
        return switch (action) {
            case A_BAN, B_BAN -> new Recommendation(ordered.get(ordered.size() - 1), "least preferred remaining map");
            case A_PICK, B_PICK -> new Recommendation(ordered.get(0), "most preferred remaining map");
            case REMAINING -> throw new IllegalArgumentException("REMAINING resolves automatically, not by recommendation");
        };
    }
}
