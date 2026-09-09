package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.Combatant;
import io.github.unofficialret3.cssim.engine.combat.DuelModel;
import io.github.unofficialret3.cssim.engine.combat.DuelResult;
import io.github.unofficialret3.cssim.engine.combat.MovementState;
import io.github.unofficialret3.cssim.engine.combat.Trade;
import io.github.unofficialret3.cssim.engine.combat.TradeChainResult;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.SightCone;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import io.github.unofficialret3.cssim.engine.perception.Comms;
import io.github.unofficialret3.cssim.engine.perception.EnemyBelief;
import io.github.unofficialret3.cssim.engine.perception.InfoSource;
import io.github.unofficialret3.cssim.engine.perception.PendingComm;
import io.github.unofficialret3.cssim.engine.perception.Perception;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Drives a full round to completion (roadmap C5): each tick, moves players via
 * {@link PlaceholderAi}, checks directional contact between living opposing players
 * (roadmap C3: "gerichtete Sicht ... für Kontakt"), resolves any contact through
 * {@link DuelModel}, applies the result to {@link RoundState}, resolves trades through
 * {@link Trade}, and emits {@link Kill}/{@link RoundEnded} events into the shared
 * {@link Engine}'s {@link EventStream} — the same RNG instance drives both the tick
 * loop and every duel (roadmap 1.1: exactly one RNG per match).
 *
 * <p>Placeholder AI, but combat's {@code expectation} input is real: each living
 * player's {@link BeliefState} (roadmap E1) is updated from direct sight, sound
 * (footsteps on a zone change, gunfire on any resolved duel, a bomb plant), and death
 * info (roadmap E2), and {@link #toCombatant} reads it instead of a flat placeholder —
 * see {@link Perception} for exactly what gets recorded and when. A sighting also gets
 * queued for relay to the observer's own teammates (roadmap E3), delayed a few ticks
 * and possibly dropped or muted by {@code Communication} — see {@link Comms}. Everything
 * else here stays a placeholder: every player uses the same fixed weapon, nobody is
 * armored, and look targets/buy decisions belong to later blocks (F1, J), not this class.
 *
 * <p>A trade's killer distance is a known simplification: {@link Trade#resolveChain}
 * reuses one {@link Combatant} (and therefore one fixed distance) across however many
 * traders are in the chain, so this uses the distance to the nearest eligible trader for
 * the whole chain rather than a per-engagement distance. Fixing that would mean changing
 * {@code Trade}'s own signature, which is beyond this class's scope.
 */
public final class RoundSimulator {

    private static final double SIGHT_FIELD_OF_VIEW_DEGREES = 90.0;

    private final Engine engine;
    private final RoundState round;
    private final GridMap map;
    private final List<SightBlocker> blockers;
    private final WeaponDefinition defaultWeapon;
    private final PlaceholderAi ai;
    /** Every living player's belief state, keyed by their own id (roadmap E1). */
    private final Map<PlayerId, BeliefState> beliefs = new LinkedHashMap<>();
    /** Each player's zone as of the end of the previous tick — footstep-sound trigger. */
    private final Map<PlayerId, ZoneId> lastZone = new LinkedHashMap<>();
    /** Relayed sightings not yet delivered (roadmap E3), in the order {@link Comms#relay} queued them. */
    private final List<PendingComm> pendingComms = new ArrayList<>();

    /**
     * Sets up a round simulation.
     *
     * @param engine        the match's engine — its {@link MatchState}'s RNG and event
     *                      stream are used for everything this simulates
     * @param round         the round to drive; must share the same players/map the AI
     *                      and contact checks operate on
     * @param map           the map being played
     * @param blockers      sight blockers for LOS checks (roadmap B5) — typically a
     *                      {@code StaticSightBlocker} for the map
     * @param defaultWeapon the weapon every player is treated as carrying (no economy
     *                      yet — that's Block J)
     * @param ai            the placeholder AI driving movement/plant/defuse — built
     *                      separately so its command assignment isn't tied to this
     *                      class's constructor
     */
    public RoundSimulator(
            Engine engine,
            RoundState round,
            GridMap map,
            List<SightBlocker> blockers,
            WeaponDefinition defaultWeapon,
            PlaceholderAi ai) {
        this.engine = engine;
        this.round = round;
        this.map = map;
        this.blockers = blockers;
        this.defaultWeapon = defaultWeapon;
        this.ai = ai;
        for (Player player : round.players()) {
            beliefs.put(player.id(), new BeliefState());
        }
    }

    /**
     * Runs the round tick by tick until {@link RoundState#isOver()}, then emits a final
     * {@link RoundEnded} event.
     */
    public void runToCompletion() {
        while (!round.isOver()) advanceOneTick();
    }

    /**
     * Advances one complete simulation tick in the same order as batch execution.
     * Emits the final round event exactly once; subsequent calls do nothing.
     */
    public void advanceOneTick() {
        if (round.isOver()) return;
        deliverPendingComms();
        ai.advanceOneTick(round);
        detectFootsteps();
        resolveContacts();
        BombState beforeBombTick = round.bomb().state();
        round.advanceOneTick();
        engine.advanceOneTick();
        if (beforeBombTick instanceof Planting planting && round.bomb().state() instanceof Planted) {
            engine.state().eventStream().add(new BombPlanted(engine.state().tickIndex(), planting.planterId(), planting.site()));
            recordPlantSound(planting.planterId());
        }
        if (round.isOver()) {
            engine.state().eventStream().add(new RoundEnded(engine.state().tickIndex(), round.outcome()));
        }
    }

    /**
     * Emits a footstep sound (roadmap E2) for every living player whose zone changed
     * since the end of the previous tick — not every tick a player is moving, which
     * would be both far more expensive and finer-grained than 1.7's own "Sound ->
     * Zonen-Granularität" framing calls for. The very first tick's "transition" (no
     * previous zone recorded yet) is deliberately silent — that's a round-start spawn
     * position, not a footstep.
     */
    private void detectFootsteps() {
        int tick = engine.state().tickIndex();
        for (Player player : round.players()) {
            if (!player.alive()) {
                continue;
            }
            ZoneId currentZone = Perception.zoneOf(map, player);
            ZoneId previousZone = lastZone.get(player.id());
            if (previousZone != null && currentZone != null && !currentZone.equals(previousZone)) {
                Side opposingSide = player.side() == Side.T ? Side.CT : Side.T;
                Perception.recordSound(beliefs, player, round.livingPlayers(opposingSide), map,
                        Perception.FOOTSTEP_RADIUS_CELLS, Perception.SOUND_CONFIDENCE, tick);
            }
            if (currentZone != null) {
                lastZone.put(player.id(), currentZone);
            }
        }
    }

    /**
     * Writes every relayed sighting whose delivery tick has arrived into its
     * recipient's belief state (roadmap E3), then forgets it. Runs before anything
     * else this tick, so a callout landing right now can still inform this same tick's
     * contact resolution — matching how a fresh sight/sound update already does.
     */
    private void deliverPendingComms() {
        int tick = engine.state().tickIndex();
        Iterator<PendingComm> pending = pendingComms.iterator();
        while (pending.hasNext()) {
            PendingComm comm = pending.next();
            if (comm.deliveryTick() <= tick) {
                beliefs.get(comm.recipient())
                        .update(new EnemyBelief(comm.enemyId(), comm.zone(), tick, comm.confidence(), InfoSource.COMM));
                pending.remove();
            }
        }
    }

    /** Queues {@code observer}'s sighting of {@code target} for relay to {@code observer}'s own teammates (roadmap E3). */
    private void relaySight(Player observer, Player target) {
        ZoneId zone = Perception.zoneOf(map, target);
        if (zone == null) {
            return;
        }
        Comms.relay(pendingComms, observer, round.livingPlayers(observer.side()), target.id(), zone,
                Perception.SIGHT_CONFIDENCE, engine.state().rng(), engine.state().tickIndex());
    }

    /** A plant is a global audio/HUD cue in real CS — heard by every living player, both sides. */
    private void recordPlantSound(PlayerId planterId) {
        Player planter = playerById(planterId);
        Side opposingSide = planter.side() == Side.T ? Side.CT : Side.T;
        int tick = engine.state().tickIndex();
        Perception.recordSound(beliefs, planter, round.livingPlayers(opposingSide), map,
                Perception.PLANT_RADIUS_CELLS, Perception.PLANT_CONFIDENCE, tick);
    }

    /** Gunfire is loud: every living player on both opposing sides hears it, not just the two fighting. */
    private void recordGunfire(Player a, Player b) {
        int tick = engine.state().tickIndex();
        Perception.recordSound(beliefs, a, round.livingPlayers(b.side()), map, Perception.GUNFIRE_RADIUS_CELLS, Perception.SOUND_CONFIDENCE, tick);
        Perception.recordSound(beliefs, b, round.livingPlayers(a.side()), map, Perception.GUNFIRE_RADIUS_CELLS, Perception.SOUND_CONFIDENCE, tick);
    }

    private Player playerById(PlayerId id) {
        for (Player player : round.players()) {
            if (player.id().equals(id)) {
                return player;
            }
        }
        throw new IllegalArgumentException("unknown player " + id);
    }

    private void resolveContacts() {
        for (Player t : round.livingPlayers(Side.T)) {
            for (Player ct : round.livingPlayers(Side.CT)) {
                if (!t.alive() || !ct.alive()) {
                    continue; // one of them may have just died to an earlier pair this tick
                }
                if (contact(t, ct)) {
                    resolveDuel(t, ct);
                }
            }
        }
    }

    private boolean contact(Player a, Player b) {
        SightCone aCone = new SightCone(ai.facingDegrees(a.id()), SIGHT_FIELD_OF_VIEW_DEGREES);
        SightCone bCone = new SightCone(ai.facingDegrees(b.id()), SIGHT_FIELD_OF_VIEW_DEGREES);
        Position aPos = a.mover().position();
        Position bPos = b.mover().position();
        return aCone.isVisible(map, aPos, bPos, blockers) || bCone.isVisible(map, bPos, aPos, blockers);
    }

    private void resolveDuel(Player a, Player b) {
        Combatant aCombatant = toCombatant(a, b);
        Combatant bCombatant = toCombatant(b, a);
        // Recorded only after both combatants are built, so this contact's own
        // expectation reflects what each side already knew going in, not this fight.
        // Gunfire first (coarser, broadcast to every living opposing player), sight
        // second (precise, but only between the two direct participants) - sight
        // overwriting gunfire's belief for exactly those two is the intended order.
        recordGunfire(a, b);
        Perception.recordSight(beliefs, a, b, map, engine.state().tickIndex());
        relaySight(a, b);
        relaySight(b, a);
        DuelResult result = DuelModel.resolve(aCombatant, bCombatant, engine.state().rng());

        Player winner = result.aWon() ? a : b;
        Player loser = result.aWon() ? b : a;

        recordLethalDamage(winner, loser);
        round.reportDeath(loser.id());
        Perception.recordDeath(beliefs, winner, round.livingPlayers(loser.side()), map, engine.state().tickIndex());
        engine.state().eventStream()
                .add(new Kill(engine.state().tickIndex(), winner.id(), loser.id(), defaultWeapon, false));
        applyWound(winner, loser, result.winnerHealthRemaining());

        attemptTrade(winner, loser);
    }

    private void attemptTrade(Player killer, Player victim) {
        Position killerPosition = killer.mover().position();
        List<Player> eligible = new ArrayList<>();
        for (Player teammate : round.livingPlayers(victim.side())) {
            if (Trade.isEligible(map, killerPosition, teammate.mover().position(), blockers)) {
                eligible.add(teammate);
            }
        }
        if (eligible.isEmpty()) {
            return;
        }
        eligible.sort(Comparator.comparingDouble((Player p) -> distanceBetween(killer, p))
                .thenComparingInt(p -> p.id().value()));

        Combatant killerCombatant = toCombatant(killer, eligible.get(0));
        List<Combatant> traderCombatants = new ArrayList<>();
        for (Player trader : eligible) {
            traderCombatants.add(toCombatant(trader, killer));
        }

        // Every eligible trader is, by Trade.isEligible's own LOS check, someone who
        // could actually see the killer - record that regardless of whether the chain
        // gives them a combat turn. Trade.resolveChain forces its own expectation
        // internally (DECISIONS.md: post-fight vulnerability, not prior knowledge), so
        // this can't change the trade's own outcome - it only keeps belief state correct
        // for later ticks.
        for (Player trader : eligible) {
            recordGunfire(killer, trader);
            Perception.recordSight(beliefs, killer, trader, map, engine.state().tickIndex());
            relaySight(killer, trader);
            relaySight(trader, killer);
        }

        TradeChainResult chain = Trade.resolveChain(killerCombatant, traderCombatants, engine.state().rng());
        for (int i = 0; i < chain.engagements().size(); i++) {
            DuelResult engagement = chain.engagements().get(i);
            Player trader = eligible.get(i);
            if (engagement.aWon()) {
                recordLethalDamage(trader, killer);
                round.reportDeath(killer.id());
                Perception.recordDeath(beliefs, trader, round.livingPlayers(killer.side()), map, engine.state().tickIndex());
                engine.state().eventStream()
                        .add(new Kill(engine.state().tickIndex(), trader.id(), killer.id(), defaultWeapon, true));
                applyWound(trader, killer, engagement.winnerHealthRemaining());
                return;
            }
            recordLethalDamage(killer, trader);
            round.reportDeath(trader.id());
            Perception.recordDeath(beliefs, killer, round.livingPlayers(trader.side()), map, engine.state().tickIndex());
            engine.state().eventStream()
                    .add(new Kill(engine.state().tickIndex(), killer.id(), trader.id(), defaultWeapon, true));
            applyWound(killer, trader, engagement.winnerHealthRemaining());
        }

    }

    private void applyWound(Player player, Player attacker, double healthRemaining) {
        double damageTaken = player.health() - healthRemaining;
        if (damageTaken > 0) {
            recordDamage(attacker, player, damageTaken);
            round.applyDamage(player.id(), damageTaken);
        }
    }

    private void recordLethalDamage(Player attacker, Player victim) {
        recordDamage(attacker, victim, victim.health());
    }

    private void recordDamage(Player attacker, Player victim, double amount) {
        engine.state().eventStream().add(new Damage(engine.state().tickIndex(), attacker.id(), victim.id(), amount, defaultWeapon));
    }

    private Combatant toCombatant(Player self, Player opponent) {
        double distance = distanceBetween(self, opponent);
        double expectation = expectationOf(self, opponent);
        return new Combatant(
                self.attributes(), defaultWeapon, distance, MovementState.STANDING, expectation, false,
                self.health());
    }

    /**
     * Reads {@code self}'s belief state for how much they should expect contact with
     * {@code opponent} right now (roadmap E1/E2), replacing the flat placeholder this
     * class used before a real belief state existed (see this class's javadoc).
     */
    private double expectationOf(Player self, Player opponent) {
        ZoneId opponentZone = Perception.zoneOf(map, opponent);
        if (opponentZone == null) {
            return BeliefState.NO_INFORMATION_EXPECTATION;
        }
        return beliefs.get(self.id()).expectationOf(opponent.id(), opponentZone, engine.state().tickIndex(), self.attributes().gameSense());
    }

    private static double distanceBetween(Player a, Player b) {
        Position pa = a.mover().position();
        Position pb = b.mover().position();
        return Math.hypot(pa.x() - pb.x(), pa.y() - pb.y());
    }

    // ---- Test-only hooks --------------------------------------------------------------
    // Package-private: only RoundSimulatorTest uses these, to inspect/seed belief state
    // and read the exact expectation a duel would use, without re-deriving DuelModel's
    // math or scripting a multi-seed statistical scenario (roadmap E1/E2's whole point
    // is that expectation now depends on perception, not a flat constant - these hooks
    // let a test prove that directly).

    /** @return the belief state a real duel would read for this player */
    BeliefState beliefStateOf(PlayerId id) {
        return beliefs.get(id);
    }

    /** @return the exact expectation {@link #toCombatant} would compute for this contact right now */
    double expectationOfForTest(Player self, Player opponent) {
        return expectationOf(self, opponent);
    }
}
