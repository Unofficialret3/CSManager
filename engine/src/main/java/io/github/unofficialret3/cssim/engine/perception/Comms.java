package io.github.unofficialret3.cssim.engine.perception;

import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.Rng;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.List;

/**
 * Relays one player's direct sighting to their own teammates (roadmap E3), delayed by
 * a short fixed "see, think, say" latency and, per teammate, possibly dropped or muted
 * by both the sender's and receiver's {@code Communication}. Deliberately not folded
 * into {@link Perception}: every {@link Perception} method is a pure function of its
 * inputs with no RNG draw, and a comms roll genuinely needs one — keeping that draw in
 * its own class keeps {@link Perception} debuggable the way its own class doc claims,
 * and confines this feature's one RNG-consumption-order concern to a single place.
 *
 * <p>Scoped to sight only, not sound: a heard footstep/gunshot/plant already physically
 * reaches every listener within {@link Perception}'s radius constants, so a verbal
 * relay on top would only extend that reach, not fill a gap direct perception can't.
 * Sight, by contrast, is witnessed by exactly the one or two players actually looking at
 * that instant — relaying it is the case comms actually exists for. Extending this to
 * sound (a teammate too far away to hear something directly, but told about it anyway)
 * is a reasonable follow-up, not built here.
 *
 * <p>Death info isn't relayed either: {@link Perception#recordDeath} already writes to
 * every living teammate of the victim synchronously — the same way a real kill feed is
 * unavoidably team-wide and instant, not something a player chooses to call out. There's
 * no "rest of the team" left for a relay to reach.
 *
 * <p>What a bad roll does to the message is deliberately limited to "doesn't arrive" or
 * "arrives, trusted less" — never a corrupted zone. A spatially plausible wrong zone
 * (confusing A_Long with A_Short, not A_Site with CT_Spawn) would need some notion of
 * which zones are near each other, which nothing in this engine currently tracks (sound
 * propagation floods cells directly, with no persistent zone-adjacency structure) — see
 * {@code DECISIONS.md} for why that was deliberately not built for E1/E2 either.
 */
public final class Comms {

    /** How many ticks a relayed sighting takes to land — "see, think, say," not real latency. */
    public static final int CALLOUT_DELAY_TICKS = 3;
    /** Drop chance at zero combined {@code Communication} — even then, most callouts still land. */
    public static final double MAX_DROP_CHANCE = 0.5;
    /** Fraction of a sighting's confidence a relay keeps at zero combined {@code Communication}. */
    public static final double MIN_CONFIDENCE_RETENTION = 0.5;

    private Comms() {
    }

    /**
     * Queues a relay of {@code sender}'s sighting of {@code enemyId} to every other
     * eligible player in {@code teammates} (a living teammate, or the designated IGL
     * even if dead), for {@code RoundSimulator} to deliver once
     * each message's delivery tick arrives. Dead senders and dead non-designated-IGL
     * teammates are ignored — a dead designated IGL is the one exception: gate 2
     * (roadmap §5; {@code IGL-prework.md} §7.3's deferred "dead IGL calling" question,
     * resolved here) keeps their delivery path alive so living teammates can still call
     * out to them, on the theory that a shotcaller doesn't stop being the shotcaller the
     * instant they die.
     *
     * @param queue      the round's pending-comms queue to append to
     * @param sender     the player who directly saw the enemy
     * @param teammates  {@code sender}'s side, {@code sender} included — dead
     *                   non-designated-IGL players and {@code sender} are skipped
     *                   internally rather than requiring callers to filter them out;
     *                   the sole production caller passes every teammate on the side
     *                   regardless of life status (living or the designated IGL),
     *                   since this method is where the real filtering happens
     * @param enemyId    the enemy that was seen
     * @param zone       the zone the enemy was seen in
     * @param confidence the sighting's own confidence, before any comms discount,
     *                   {@code [0, 1]}
     * @param rng        the match's one RNG instance — exactly one draw per teammate in
     *                   {@code teammates} (excluding dead non-designated-IGL players and
     *                   {@code sender}), in that list's iteration order, every time this
     *                   is called (roadmap 1.1: fixed per-tick consumption order). A dead
     *                   designated IGL now reaches this draw — previously they were
     *                   skipped via {@code continue} before ever calling
     *                   {@code rng.nextDouble()}, so any round where the designated IGL
     *                   dies mid-round now consumes one additional draw per relay,
     *                   compared to before gate 2. This is a deliberate, documented
     *                   RNG-consumption-order change, not an oversight.
     * @param now        the current tick
     * @throws NullPointerException if any argument is null
     */
    public static void relay(
            List<PendingComm> queue, Player sender, List<Player> teammates, PlayerId enemyId, ZoneId zone,
            double confidence, Rng rng, int now) {
        if (!sender.alive()) return;
        for (Player teammate : teammates) {
            boolean deadAndNotDesignatedIgl = !teammate.alive() && !teammate.isDesignatedIgl();
            if (deadAndNotDesignatedIgl || teammate.id().equals(sender.id())) {
                continue;
            }
            double quality = (sender.attributes().communication() + teammate.attributes().communication()) / 200.0;
            double dropChance = MAX_DROP_CHANCE * (1 - quality);
            if (rng.nextDouble() < dropChance) {
                continue; // this specific callout just doesn't land - never retried
            }
            double delivered = confidence * (MIN_CONFIDENCE_RETENTION + (1 - MIN_CONFIDENCE_RETENTION) * quality);
            queue.add(new PendingComm(teammate.id(), enemyId, zone, delivered, now + CALLOUT_DELAY_TICKS));
        }
    }
}
