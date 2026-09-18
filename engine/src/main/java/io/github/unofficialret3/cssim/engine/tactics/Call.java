package io.github.unofficialret3.cssim.engine.tactics;

import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Side;

import java.util.List;
import java.util.Objects;

/**
 * A typed phase-transition call waiting to arrive (roadmap I, P6/§7.3) — its own type,
 * not a repurposed {@code engine.perception.PendingComm} ("Do not reuse sight
 * PendingComm by disguising a tactic as an enemy belief"). Queued by {@code
 * engine.ai.GameplanPhaseExecutor} and delivered once {@code deliveryTick} arrives,
 * mirroring {@code PendingComm}'s own delivery discipline.
 *
 * @param team          the side this call is for
 * @param issuer        the designated IGL who issued this call; {@code null} for a
 *                      {@code PRE_AGREED} transition fired on a side with no
 *                      designated IGL, where the call reflects own-team/timer facts
 *                      rather than a live IGL's evidence
 * @param revision      this call's revision number, increasing per team per issued
 *                      call — a recipient only ever adopts a higher revision than the
 *                      last one delivered to them (roadmap I, §7.3)
 * @param recipients    who this call is addressed to
 * @param issueTick     the tick this call was issued
 * @param deliveryTick  the tick this call is delivered and takes effect
 * @param expiryTick    the tick after which this call is no longer valid to apply
 * @param targetPhaseId the {@link GameplanPhase#id()} this call moves recipients to
 */
public record Call(Side team, PlayerId issuer, int revision, List<PlayerId> recipients,
        int issueTick, int deliveryTick, int expiryTick, String targetPhaseId) {

    /**
     * Validates and defensively copies a call.
     *
     * @throws NullPointerException     if {@code team}, {@code recipients}, any
     *                                  element of {@code recipients}, or {@code
     *                                  targetPhaseId} is null ({@code issuer} may be
     *                                  null, see above)
     * @throws IllegalArgumentException if {@code revision} is negative, {@code
     *                                  recipients} is empty or has a duplicate, {@code
     *                                  targetPhaseId} is blank, {@code deliveryTick}
     *                                  is not after {@code issueTick}, or {@code
     *                                  expiryTick} is not after {@code deliveryTick}
     */
    public Call {
        Objects.requireNonNull(team, "team");
        recipients = List.copyOf(Objects.requireNonNull(recipients, "recipients"));
        Objects.requireNonNull(targetPhaseId, "targetPhaseId");
        if (revision < 0) throw new IllegalArgumentException("revision must be nonnegative, was " + revision);
        if (recipients.isEmpty()) throw new IllegalArgumentException("recipients must not be empty");
        for (int i = 0; i < recipients.size(); i++) {
            for (int j = 0; j < i; j++) {
                if (recipients.get(i).equals(recipients.get(j))) {
                    throw new IllegalArgumentException("Duplicate recipient: " + recipients.get(i));
                }
            }
        }
        if (targetPhaseId.isBlank()) throw new IllegalArgumentException("targetPhaseId must not be blank");
        if (deliveryTick <= issueTick) throw new IllegalArgumentException("deliveryTick must be after issueTick");
        if (expiryTick <= deliveryTick) throw new IllegalArgumentException("expiryTick must be after deliveryTick");
    }
}
