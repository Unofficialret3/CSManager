package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.*;

/** Complete terminal facts for one round; no caller-supplied reward amounts.
 * Deaths are in event order; objectives are settled plant before defuse.
 * Roster partition, side attribution and outcome consistency are checked by the ledger.
 * @param outcome actual terminal result
 * @param deaths all deaths, including zero-reward bomb/environment deaths
 * @param planter completed planter, if a plant occurred
 * @param defuser completed defuser, if a defuse occurred
 * @param survivors all players alive at the simulator's terminal boundary
 */
public record RoundEconomyFacts(RoundOutcome outcome,List<Death> deaths,Optional<PlayerId> planter,
        Optional<PlayerId> defuser,List<PlayerId> survivors) {
    /** Copies complete facts before validation/settlement.
     * @throws NullPointerException if an argument, outcome component or collection member is null
     */
    public RoundEconomyFacts {
        Objects.requireNonNull(outcome);Objects.requireNonNull(outcome.winner());Objects.requireNonNull(outcome.reason());
        deaths=List.copyOf(deaths);survivors=List.copyOf(survivors);
        Objects.requireNonNull(planter);Objects.requireNonNull(defuser);
    }
    /** Attribution channel, independent of whether attacker and victim are teammates. */
    public enum DeathKind {
        /** Firearm death with catalog weapon ID. */ FIREARM,
        /** Fire death, potentially after the thrower died. */ FIRE,
        /** Bomb/world death with no rewarded player. */ ENVIRONMENT
    }
    /** One terminal death; self-kills are represented by equal killer and victim.
     * @param victim dead player
     * @param killer attributed player, absent only for environment deaths
     * @param kind damage channel
     * @param weaponId firearm ID for FIREARM, empty otherwise
     */
    public record Death(PlayerId victim,Optional<PlayerId> killer,DeathKind kind,String weaponId) {
        /** Validates attribution shape; the ledger rejects duplicate victim identities.
         * @throws NullPointerException if an argument is null
         * @throws IllegalArgumentException if attribution or weapon ID disagrees with kind
         */
        public Death {
            Objects.requireNonNull(victim);Objects.requireNonNull(killer);Objects.requireNonNull(kind);Objects.requireNonNull(weaponId);
            if((kind==DeathKind.ENVIRONMENT)!=killer.isEmpty()||(kind==DeathKind.FIREARM)==weaponId.isBlank())
                throw new IllegalArgumentException("Invalid death attribution");
        }
    }
}
