package io.github.unofficialret3.cssim.engine.economy;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.Objects;

/** One audited balance adjustment, including zero-applied capped rewards.
 * @param context originating round
 * @param team persistent account team
 * @param player account owner
 * @param reason adjustment reason
 * @param nominalDelta requested currency change
 * @param appliedDelta actual change after clamping
 * @param balance resulting balance
 * @param detail stable purchase recipient/item or attribution detail
 */
public record LedgerEntry(RoundContext context,TeamId team,PlayerId player,Reason reason,
        long nominalDelta,int appliedDelta,int balance,String detail) {
    /** Currency causes distinct from event/lifecycle types. */
    public enum Reason {
        /** Initial/reset balance assignment. */ RESET,
        /** Validated item purchase. */ PURCHASE,
        /** Enemy kill award. */ KILL,
        /** Teamkill debit. */ TEAM_KILL,
        /** Personal completed plant. */ PLANT,
        /** Personal completed defuse. */ DEFUSE,
        /** Team victory award. */ WIN,
        /** Loss ladder award. */ LOSS,
        /** Explicit zero loss award for surviving timeout T. */ TIMEOUT_EXCLUDED,
        /** Additional team award for losing after a plant. */ PLANTED_LOSS
    }
    /** Checks identity/time structure; ledger construction owns reconciliation.
     * @throws NullPointerException if reference fields are null
     * @throws IllegalArgumentException if balance is negative or team absent from context
     */
    public LedgerEntry {
        Objects.requireNonNull(context);Objects.requireNonNull(team);Objects.requireNonNull(player);
        Objects.requireNonNull(reason);Objects.requireNonNull(detail);context.sides().sideOf(team);
        if(balance<0) throw new IllegalArgumentException("Negative balance");
    }
}
