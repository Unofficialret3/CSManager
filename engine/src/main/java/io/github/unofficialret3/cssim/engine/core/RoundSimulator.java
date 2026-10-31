package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.Combatant;
import io.github.unofficialret3.cssim.engine.combat.CombatTiming;
import io.github.unofficialret3.cssim.engine.combat.MovementState;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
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
import io.github.unofficialret3.cssim.engine.utility.FlashBang;
import io.github.unofficialret3.cssim.engine.utility.GrenadeFlight;
import io.github.unofficialret3.cssim.engine.utility.MolotovFire;
import io.github.unofficialret3.cssim.engine.utility.SmokeCloud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Drives movement, perception and interruptible combat on the match's single timeline.
 * Every player owns one target and weapon cooldown. Analytical firing quanta are
 * ordered within each tick; geometry is sampled once after that tick's movement.
 * Sight loss cancels direct fire, health persists, and other players may join a fight.
 * A planting or defusing player ({@link RoundState#isImmobilized}) can neither acquire
 * nor fire — an existing contact ends the same way sight loss does — though they remain
 * fully visible and killable, which is what actually interrupts the plant/defuse.
 * The shared scenario weapon and placeholder movement policy remain until F1/J.
 */
public final class RoundSimulator {

    private static final double SIGHT_FIELD_OF_VIEW_DEGREES = 90.0;

    private final Engine engine;
    private final RoundState round;
    private final GridMap map;
    /** Frozen input stays private; consumers can only look up individual recorded values. */
    private final MapKnowledge mapKnowledge;
    /** Grows over the round as {@link #throwSmoke} adds dynamic occluders (roadmap H1);
     * never shrinks - an expired {@link SmokeCloud} just starts answering false, same
     * as {@link SightBlocker}'s own Javadoc describes. */
    private final List<SightBlocker> blockers;
    private final WeaponDefinition defaultWeapon;
    private final RoundDriver ai;
    /** Every living player's belief state, keyed by their own id (roadmap E1). */
    private final Map<PlayerId, BeliefState> beliefs = new LinkedHashMap<>();
    /** Each player's zone as of the end of the previous tick — footstep-sound trigger. */
    private final Map<PlayerId, ZoneId> lastZone = new LinkedHashMap<>();
    /** Relayed sightings not yet delivered (roadmap E3), in the order {@link Comms#relay} queued them. */
    private final List<PendingComm> pendingComms = new ArrayList<>();
    /** Stable ID order defines acquisition RNG consumption and exact-time tie breaks. */
    private final List<Player> ordered;
    /** Scheduler-owned timelines; exposed only through immutable status snapshots. */
    private final Map<PlayerId, FireState> fire = new LinkedHashMap<>();
    /** Tick-local movement classification supplies the combat curves. */
    private final Map<PlayerId, MovementState> movement = new LinkedHashMap<>();
    /** Optional observer state never enters decisions, events, replay or RNG consumption. */
    private boolean observeCombatImpacts;
    /** Latest tick only; consumers receive immutable copies before advancing again. */
    private final List<CombatImpactObservation> combatImpacts = new ArrayList<>();
    /** Last actual kill per player, retained for subsequent trade classification. */
    private final Map<PlayerId, Integer> lastKillTick = new LinkedHashMap<>();
    /** Flashbangs still in flight, ticked down and detonated by {@link #advanceUtility} (roadmap H2). */
    private final List<PendingFlash> pendingFlashes = new ArrayList<>();
    private final List<UtilityProgress> utilityProgress = new ArrayList<>();
    private final Map<SmokeCloud, Integer> smokeIdentities = new LinkedHashMap<>();
    /** Each player's one permitted hazard-preference snapshot (spatial design: "shared by
     * route and facing"), keyed in stable id order. Own-team entries are rebuilt once per
     * tick by {@link #refreshOwnTeamHazardKnowledge} before the driver runs; a facing
     * driver then adds its observed enemy entries through {@link #recordObservedHazards}. */
    private final Map<PlayerId, HazardKnowledge> hazardKnowledge = new LinkedHashMap<>();
    /** Molotovs thrown this round, paired with their thrower for damage attribution
     * (roadmap H3); grows, never shrinks, same "never removed" treatment as {@link
     * #blockers} - {@link MolotovFire} itself always knows when it's extinguished. */
    private final List<ActiveFire> activeFires = new ArrayList<>();
    /** Inclusive five-second trade window, aligned with batch statistics. */
    private static final int TRADE_WINDOW_TICKS = 50;

    /** Mutable deadlines stay internal; consumers receive immutable CombatStatus records. */
    private static final class FireState {
        /** Current enemy, or null after contact ends. */
        private PlayerId target;
        /** Absolute simulated milliseconds when reaction finishes. */
        private double reactionEnds;
        /** Absolute simulated milliseconds when acquisition aim finishes. */
        private double aimEnds;
        /** Next firing deadline after both aim and weapon readiness. */
        private double due;
        /** Shared weapon deadline; deliberately survives target loss and reacquisition. */
        private double weaponReady;
        /** Whether this acquisition has emitted a firing quantum. */
        private boolean fired;
    }

    /** A flashbang counting down to detonation (roadmap H2); ticks fall by one per
     * {@link #advanceUtility} call, same countdown style as {@link SmokeCloud}'s own
     * elapsed-tick counter, not an absolute engine tick comparison. */
    private static final class PendingFlash {
        private final PlayerId thrower;
        private final GridPosition target;
        private int ticksRemaining;
        private int throwId;

        PendingFlash(PlayerId thrower, GridPosition target, int ticksRemaining) {
            this.thrower = thrower;
            this.target = target;
            this.ticksRemaining = ticksRemaining;
        }
    }

    /** Pairs a {@link MolotovFire} with its thrower (roadmap H3) - {@code MolotovFire}
     * itself stays decoupled from {@code engine.core.PlayerId}, same reason it stays
     * decoupled from the match clock; only the scheduler needs the pairing, for event
     * attribution. */
    private static final class ActiveFire {
        private final MolotovFire fire;
        private final PlayerId thrower;

        ActiveFire(MolotovFire fire, PlayerId thrower) {
            this.fire = fire;
            this.thrower = thrower;
        }
    }

    /**
     * Sets up a round simulation.
     *
     * @param engine        the match's engine — its {@link MatchState}'s RNG and event
     *                      stream are used for everything this simulates
     * @param round         the round to drive; must share the same players/map the AI
     *                      and contact checks operate on
     * @param map           the map being played
     * @param blockers      sight blockers for LOS checks (roadmap B5) — typically a
     *                      {@code StaticSightBlocker} for the map; copied into a
     *                      mutable list internally so {@link #throwSmoke} can append
     *                      to it (roadmap H1)
     * @param defaultWeapon the weapon every player is treated as carrying (no economy
     *                      yet — that's Block J)
     * @param ai            deterministic movement/facing policy for this round's players
     * @throws NullPointerException if map, round or blockers is null
     * @throws IllegalArgumentException if the round contains duplicated player identities
     */
    public RoundSimulator(
            Engine engine,
            RoundState round,
            GridMap map,
            List<SightBlocker> blockers,
            WeaponDefinition defaultWeapon,
            RoundDriver ai) {
        this(engine, round, map, blockers, defaultWeapon, ai,
                MapKnowledge.neutral(map.mapId(), round.players().stream().map(Player::id).toList()));
    }

    /** Sets up a simulation with explicit frozen map knowledge.
     * @param engine engine owning the match RNG and event stream
     * @param round round whose complete roster must match the knowledge
     * @param map map whose identity must match the knowledge
     * @param blockers sight blockers, copied into the simulation's mutable list
     * @param defaultWeapon shared default weapon
     * @param ai deterministic movement and facing policy
     * @param mapKnowledge immutable knowledge for the supplied map and round roster
     * @throws NullPointerException if map, round, blockers or mapKnowledge is null
     * @throws IllegalArgumentException if knowledge map or player coverage does not match
     */
    public RoundSimulator(Engine engine, RoundState round, GridMap map, List<SightBlocker> blockers,
            WeaponDefinition defaultWeapon, RoundDriver ai, MapKnowledge mapKnowledge) {
        Objects.requireNonNull(mapKnowledge, "mapKnowledge")
                .validateFor(map.mapId(), round.players().stream().map(Player::id).toList());
        this.mapKnowledge = mapKnowledge;
        this.engine = engine;
        this.round = round;
        this.map = map;
        this.blockers = new ArrayList<>(blockers);
        this.defaultWeapon = defaultWeapon;
        this.ai = ai;
        ordered = round.players().stream().sorted(Comparator.comparingInt(p -> p.id().value())).toList();
        for (Player player : ordered) {
            beliefs.put(player.id(), new BeliefState());
            hazardKnowledge.put(player.id(), HazardKnowledge.NONE);
            fire.put(player.id(), new FireState());
            movement.put(player.id(), MovementState.STANDING);
        }
    }

    /** Returns this round's frozen knowledge for a player without observing career state.
     * @param playerId identity recorded in this round's complete roster
     * @return the exact unrounded knowledge value
     * @throws NullPointerException if playerId is null
     * @throws IllegalArgumentException if playerId is unknown
     */
    public double mapKnowledgeOf(PlayerId playerId) {
        return mapKnowledge.value(playerId);
    }

    /**
     * Runs complete simulation ticks until the round ends. The terminating tick emits
     * one {@link RoundEnded}; calls on an already finished round do nothing.
     */
    public void runToCompletion() {
        while (!round.isOver()) advanceOneTick();
    }

    /**
     * Advances one complete simulation tick in the same order as batch execution.
     * Delivers pending comms, advances movement, samples geometry/perception, ticks
     * dynamic sight occluders (roadmap H1), resolves due fire chronologically, then
     * advances round timers and the engine clock.
     * Fire at the interval's exclusive upper boundary belongs to the following tick.
     * Emits the final round event exactly once; subsequent calls do nothing.
     */
    public void advanceOneTick() {
        // Also cover deaths applied externally through RoundState before this step.
        for (Player player : ordered) if (!player.alive()) forgetDeadPlayer(player.id());
        if (round.isOver()) return;
        if (observeCombatImpacts) combatImpacts.clear();
        deliverPendingComms();
        var positions = ordered.stream().map(p -> p.mover().position()).toList();
        refreshOwnTeamHazardKnowledge();
        ai.advanceOneTick(round);
        for (int i = 0; i < ordered.size(); i++) {
            Player p = ordered.get(i);
            boolean moved = !positions.get(i).equals(p.mover().position());
            MovementState previous = movement.get(p.id());
            movement.put(p.id(), moved ? MovementState.RUNNING
                    : previous == MovementState.RUNNING ? MovementState.JUST_STOPPED : MovementState.STANDING);
        }
        detectFootsteps();
        advanceUtility();
        advanceCombat();
        BombState beforeBombTick = round.bomb().state();
        round.advanceOneTick();
        engine.advanceInternalTick();
        if (beforeBombTick instanceof Planting planting && round.bomb().state() instanceof Planted) {
            engine.state().eventStream().add(new BombPlanted(engine.state().tickIndex(), planting.planterId(), planting.site()));
            recordPlantSound(planting.planterId());
        }
        if (beforeBombTick instanceof Defusing defusing && round.bomb().state() instanceof Defused)
            completedDefuser = defusing.defuserId();
        if (round.isOver()) {
            for (Player player : ordered) endContact(player, CombatActivity.Kind.ROUND_OVER,
                    engine.state().tickIndex() * (double) Engine.TICK_MS);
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
                Player recipient = playerById(comm.recipient());
                if (recipient.alive() || recipient.isDesignatedIgl()) {
                    beliefs.get(comm.recipient())
                            .update(new EnemyBelief(comm.enemyId(), comm.zone(), tick, comm.confidence(), InfoSource.COMM));
                }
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
        Comms.relay(pendingComms, observer,
                ordered.stream().filter(p -> p.side() == observer.side() && (p.alive() || p.isDesignatedIgl())).toList(),
                target.id(), zone, Perception.SIGHT_CONFIDENCE, engine.state().rng(), engine.state().tickIndex());
    }

    /** A plant is a global audio/HUD cue in real CS — heard by every living player, both sides. */
    private void recordPlantSound(PlayerId planterId) {
        Player planter = playerById(planterId);
        Side opposingSide = planter.side() == Side.T ? Side.CT : Side.T;
        int tick = engine.state().tickIndex();
        Perception.recordSound(beliefs, planter, round.livingPlayers(opposingSide), map,
                Perception.PLANT_RADIUS_CELLS, Perception.PLANT_CONFIDENCE, tick);
    }

    /**
     * Throws a smoke grenade from {@code thrower}'s current position toward {@code
     * target} (roadmap H1). Places a {@link SmokeCloud} into the blocker list
     * immediately; it blocks nothing until its own flight/bloom time has elapsed. Emits
     * {@link UtilityThrown} now and {@link UtilityActive} once it blooms; no AI decides
     * to call this yet (roadmap H4) - a test or a future controller calls it directly.
     *
     * @param thrower the throwing player's id, used only for their current position
     * @param target  the cell the smoke lands on
     * @throws IllegalStateException in equipped mode if round is over, thrower dead or inventory empty
     * @throws IndexOutOfBoundsException in equipped mode if target is outside the map
     */
    public void throwSmoke(PlayerId thrower, GridPosition target) {
        GridPosition origin = map.gridPositionOf(playerById(thrower).mover().position());
        SmokeCloud smoke = SmokeCloud.thrownAt(origin, target);
        validateEquippedThrow(thrower, target, UtilityKind.SMOKE);
        blockers.add(smoke);
        smokeIdentities.put(smoke, recordUtilityThrow(thrower, UtilityKind.SMOKE, target));
        engine.state().eventStream().add(new UtilityThrown(engine.state().tickIndex(), thrower, UtilityKind.SMOKE, target));
    }

    /**
     * Throws a flashbang from {@code thrower}'s current position toward {@code target}
     * (roadmap H2). Queues it as a {@link PendingFlash}; nothing happens until its
     * flight time elapses, at which point {@link #advanceUtility} detonates it. Emits
     * {@link UtilityThrown} now; detonation emits {@link PlayerBlinded} per exposed
     * victim. No AI decides to call this yet (roadmap H4) - same scope boundary as
     * {@link #throwSmoke}.
     *
     * @param thrower the throwing player's id, used only for their current position
     * @param target  the cell the flashbang detonates on
     * @throws IllegalStateException in equipped mode if round is over, thrower dead or inventory empty
     * @throws IndexOutOfBoundsException in equipped mode if target is outside the map
     */
    public void throwFlash(PlayerId thrower, GridPosition target) {
        GridPosition origin = map.gridPositionOf(playerById(thrower).mover().position());
        var flash = new PendingFlash(thrower, target, GrenadeFlight.ticksBetween(origin, target));
        validateEquippedThrow(thrower, target, UtilityKind.FLASH);
        flash.throwId = recordUtilityThrow(thrower, UtilityKind.FLASH, target);
        pendingFlashes.add(flash);
        engine.state().eventStream().add(new UtilityThrown(engine.state().tickIndex(), thrower, UtilityKind.FLASH, target));
    }

    /**
     * Throws a molotov from {@code thrower}'s current position toward {@code target}
     * (roadmap H3). Places a {@link MolotovFire} into {@link #activeFires} immediately;
     * it burns/costs extra to path through nothing until its own flight/ignite time has
     * elapsed. Emits {@link UtilityThrown} now and {@link UtilityActive} once ignited;
     * {@link #applyFireDamage} emits {@link FireDamage}/{@link FireKill} per tick per
     * victim while it burns. No AI decides to call this yet (roadmap H4) - same scope
     * boundary as {@link #throwSmoke}/{@link #throwFlash}.
     *
     * @param thrower the throwing player's id, used only for their current position
     * @param target  the cell the molotov lands on
     * @throws IllegalStateException if the player is equipped; fire purchases remain unsupported
     */
    public void throwMolotov(PlayerId thrower, GridPosition target) {
        if (playerById(thrower).loadout().isPresent()) throw new IllegalStateException("Fire purchases are not enabled");
        GridPosition origin = map.gridPositionOf(playerById(thrower).mover().position());
        activeFires.add(new ActiveFire(MolotovFire.thrownAt(origin, target), thrower));
        engine.state().eventStream().add(new UtilityThrown(engine.state().tickIndex(), thrower, UtilityKind.MOLOTOV, target));
    }

    /** Returns actual own-team grenade progress, never enemy future actions.
     * @param side observing team
     * @return immutable snapshots in throw order
     */
    public List<UtilityProgress> friendlyUtility(Side side) {
        return utilityProgress.stream().filter(p -> playerById(p.thrower()).side()==side).toList();
    }
    /**
     * Returns every currently active smoke thrown by a member of {@code side}, as
     * immutable snapshots in throw order (spatial design: own/team utility may expose its
     * cells and timing). Smoke thrown by the other side is never included, whatever the
     * observer can see — enemy utility needs actual observation credit, which this does
     * not grant. Smokes not thrown through {@link #throwSmoke} (e.g. blockers a test
     * passed at construction) have no owner and are excluded.
     *
     * <p>Physical truth for tests and diagnostics, not a preference input: route and
     * facing read the same facts through the one shared per-player snapshot, {@link
     * #hazardKnowledgeOf}.
     *
     * @param side the observing team
     * @return this team's active smokes, possibly empty, never null
     */
    public List<TeamSmoke> activeTeamSmokes(Side side) {
        List<TeamSmoke> smokes = new ArrayList<>();
        for (ActiveSmoke active : activeSmokesThrownBy(side)) smokes.add(active.snapshot());
        return List.copyOf(smokes);
    }

    /**
     * Returns one player's permitted hazard-preference knowledge (spatial design "Review
     * clarifications": one immutable per-player snapshot shared by route and facing). Its
     * {@link HazardKnowledge.Source#OWN_TEAM} entries are rebuilt once per tick from the
     * team's active smokes just before the round driver runs, so every driver-phase reader
     * of this tick (route policy included) sees this tick's own-team smokes with no lag;
     * physical smoke state cannot change during the driver phase (it only advances later
     * in the tick). {@link HazardKnowledge.Source#OBSERVED} enemy entries are added by a
     * facing driver ({@link KnowledgeBasedFacing}) after the wrapped movement driver has
     * run; until then they are the previous tick's. Without a facing driver the snapshot
     * holds own-team entries only. A driver invoked outside {@link #advanceOneTick()}
     * reads whatever snapshot the last simulated tick left.
     *
     * @param id the player
     * @return that player's current snapshot, {@link HazardKnowledge#NONE} before any hazard
     * @throws IllegalArgumentException if the player is not in this round
     */
    public HazardKnowledge hazardKnowledgeOf(PlayerId id) {
        HazardKnowledge known = hazardKnowledge.get(id);
        if (known == null) throw new IllegalArgumentException("unknown player " + id);
        return known;
    }

    /** Package-private: only {@link KnowledgeBasedFacing} may complete a player's snapshot
     * with the enemy smokes it actually observed (cone + authoritative LOS, not blind) —
     * that credit depends on facing state no other component owns. The snapshot's own-team
     * entries are kept as the very instances this tick's refresh produced, so route and
     * facing share one computation; a caller can never add, drop or replace them.
     * @param id       the observing player
     * @param observed that player's observed enemy smokes after this tick's observation, any order
     * @throws IllegalArgumentException if the player is unknown or an entry is not {@code OBSERVED} */
    void recordObservedHazards(PlayerId id, List<HazardKnowledge.KnownSmoke> observed) {
        List<HazardKnowledge.KnownSmoke> own = hazardKnowledgeOf(id).ownTeam();
        List<HazardKnowledge.KnownSmoke> seen = new ArrayList<>(observed);
        for (HazardKnowledge.KnownSmoke smoke : seen)
            if (smoke.source() != HazardKnowledge.Source.OBSERVED)
                throw new IllegalArgumentException("only observed entries may be recorded: " + smoke);
        seen.sort(Comparator.comparingInt(HazardKnowledge.KnownSmoke::throwId));
        List<HazardKnowledge.KnownSmoke> next = new ArrayList<>(own);
        next.addAll(seen);
        hazardKnowledge.put(id, next.isEmpty() ? HazardKnowledge.NONE : new HazardKnowledge(next));
    }

    /** The single place own-team hazard knowledge is computed: for every living player,
     * this tick's own-team active smokes (known outright, exact cells and remaining
     * lifetime), with the previous snapshot's observed entries carried over unchanged for
     * the facing driver to re-evaluate. Dead players keep their last snapshot. No RNG. */
    private void refreshOwnTeamHazardKnowledge() {
        int now = currentTick();
        for (Player player : ordered) {
            if (!player.alive()) continue;
            HazardKnowledge previous = hazardKnowledge.get(player.id());
            List<HazardKnowledge.KnownSmoke> next = new ArrayList<>();
            for (ActiveSmoke active : activeSmokesThrownBy(player.side())) {
                TeamSmoke smoke = active.snapshot();
                int since = now;
                for (HazardKnowledge.KnownSmoke old : previous.smokes())
                    if (old.throwId() == smoke.throwId() && old.source() == HazardKnowledge.Source.OWN_TEAM)
                        since = old.sinceTick();
                next.add(new HazardKnowledge.KnownSmoke(smoke.throwId(), HazardKnowledge.Source.OWN_TEAM, smoke.center(),
                        smoke.radiusCells(), since, now, now + smoke.activeTicksLeft()));
            }
            for (HazardKnowledge.KnownSmoke old : previous.smokes())
                if (old.source() == HazardKnowledge.Source.OBSERVED) next.add(old);
            hazardKnowledge.put(player.id(), next.isEmpty() ? HazardKnowledge.NONE : new HazardKnowledge(next));
        }
    }

    /** Package-private pairing of one active thrown smoke's snapshot with its physical
     * blocker instance. Restricted to {@link KnowledgeBasedFacing}'s observation check,
     * which must exclude the observed cloud itself from the line of sight to its own
     * center; the physical instance must never leave the core package.
     * @param snapshot the smoke's immutable snapshot
     * @param cloud    the live blocker instance, identity-compared only
     */
    record ActiveSmoke(TeamSmoke snapshot, SightBlocker cloud) { }

    /** Package-private physical truth: every currently active smoke thrown by {@code
     * side}, in throw order. The own side's list is read only by {@link
     * #refreshOwnTeamHazardKnowledge}; only {@link KnowledgeBasedFacing} reads the enemy
     * side's list, and only to test actual cone/LOS observation before admitting anything
     * into a player's {@link HazardKnowledge}; it is never a preference input by itself. */
    List<ActiveSmoke> activeSmokesThrownBy(Side side) {
        List<ActiveSmoke> smokes = new ArrayList<>();
        for (Map.Entry<SmokeCloud, Integer> entry : smokeIdentities.entrySet()) {
            SmokeCloud smoke = entry.getKey();
            PlayerId thrower = utilityProgress.get(entry.getValue()).thrower();
            if (smoke.isActive() && playerById(thrower).side() == side) {
                smokes.add(new ActiveSmoke(new TeamSmoke(entry.getValue(), thrower, smoke.center(), smoke.radiusCells(),
                        smoke.activeTicksLeft()), smoke));
            }
        }
        return smokes;
    }

    /** Emits deterministic tactical diagnostics on the existing stream.
     * @param side own team
     * @param player recipient, or null for team-level decisions
     * @param kind reason code
     * @param detail canonical explanation
     */
    public void recordTactic(Side side, PlayerId player, TacticEvent.Kind kind, String detail) {
        engine.state().eventStream().add(new TacticEvent(currentTick(), side, player, kind, detail));
    }
    /** Records physical identity and only the enemy observations permitted at this instant. */
    private int recordUtilityThrow(PlayerId thrower, UtilityKind kind, GridPosition target) {
        int id=utilityProgress.size(), now=currentTick();
        utilityProgress.add(new UtilityProgress(id,thrower,kind,map.cellAt(target.x(),target.y()).zoneId(),now,-1));
        Player owner=playerById(thrower);
        ZoneId visibleZone=map.cellAt(map.gridPositionOf(owner.mover().position()).x(),map.gridPositionOf(owner.mover().position()).y()).zoneId();
        if (visibleZone!=null) for (Player observer : ordered) if (sees(observer,owner)) {
            beliefs.get(observer.id()).observeUtility(new io.github.unofficialret3.cssim.engine.perception.EnemyUtilityBelief(id,kind,visibleZone,now,"SIGHT"));
        }
        return id;
    }
    /** Physical lifecycle advancement supplies the effect tick; a call timer never can. */
    private void recordUtilityEffect(int id) {
        var p=utilityProgress.get(id);
        utilityProgress.set(id,new UtilityProgress(p.id(),p.thrower(),p.kind(),p.zone(),p.thrownTick(),currentTick()));
    }

    /** Ticks every dynamic occluder currently in {@link #blockers} (roadmap H1) - today
     * only {@link SmokeCloud}, same "advance, then query" division as {@code Mover},
     * emitting {@link UtilityActive} the tick a cloud blooms - then counts down and
     * detonates any {@link #pendingFlashes} (roadmap H2), then ticks {@link
     * #activeFires} the same way smoke ticks (roadmap H3) and applies their damage. */
    private void advanceUtility() {
        for (SightBlocker blocker : blockers) {
            if (blocker instanceof SmokeCloud smoke) {
                smoke.advanceOneTick();
                if (smoke.justActivated()) {
                    if (smokeIdentities.containsKey(smoke)) recordUtilityEffect(smokeIdentities.get(smoke));
                    ZoneId zone = map.cellAt(smoke.center().x(), smoke.center().y()).zoneId();
                    engine.state().eventStream().add(new UtilityActive(
                            engine.state().tickIndex(), UtilityKind.SMOKE, zone, smoke.activeTicksRemaining()));
                }
            }
        }
        Iterator<PendingFlash> pending = pendingFlashes.iterator();
        while (pending.hasNext()) {
            PendingFlash flash = pending.next();
            flash.ticksRemaining--;
            if (flash.ticksRemaining <= 0) {
                recordUtilityEffect(flash.throwId);
                detonateFlash(flash.thrower, flash.target);
                pending.remove();
            }
        }
        for (ActiveFire active : activeFires) {
            active.fire.advanceOneTick();
            if (active.fire.justActivated()) {
                GridPosition center = active.fire.center();
                ZoneId zone = map.cellAt(center.x(), center.y()).zoneId();
                engine.state().eventStream().add(new UtilityActive(
                        engine.state().tickIndex(), UtilityKind.MOLOTOV, zone, active.fire.activeTicksRemaining()));
            }
        }
        applyFireDamage();
    }

    /**
     * Applies ramped molotov damage (roadmap H3) to every living player currently
     * standing in an active {@link MolotovFire}: updates their continuous-exposure
     * counter, computes {@link MolotovFire#damagePerTick}, and applies it via {@link
     * RoundState#applyDamage} - the same generic health path gunfire uses, since fire
     * isn't the probabilistic duel model. No side/team exemption, including the
     * thrower (roadmap H2/H3's shared "no special-casing" rule). If two fires overlap a
     * cell, the first one in throw order is attributed for that tick.
     */
    private void applyFireDamage() {
        int tick = engine.state().tickIndex();
        for (Player player : ordered) {
            if (!player.alive()) {
                continue;
            }
            GridPosition cell = map.gridPositionOf(player.mover().position());
            ActiveFire burning = null;
            for (ActiveFire active : activeFires) {
                if (active.fire.isBurning(cell)) {
                    burning = active;
                    break;
                }
            }
            player.updateFireExposure(burning != null);
            if (burning == null) {
                continue;
            }
            double amount = Math.min(player.health(), MolotovFire.damagePerTick(player.fireExposureTicks()));
            round.applyDamage(player.id(), amount);
            engine.state().eventStream().add(new FireDamage(tick, burning.thrower, player.id(), amount));
            if (!player.alive()) {
                engine.state().eventStream().add(new FireKill(tick, burning.thrower, player.id()));
            }
        }
    }

    /**
     * Applies a flashbang detonation at {@code point} to every living player who had it
     * in view (FOV + LOS, the same {@link SightCone}/{@link #blockers} combination
     * {@link #sees} uses) - reused so a smoke between a player and the detonation point
     * already protects them, no special-casing needed. Distance-scaled exposure via
     * {@link FlashBang#exposureAt}; no side/team exemption, including the thrower
     * themself (roadmap H2). Emits {@link PlayerBlinded} for every victim actually
     * affected (skips a zero-exposure "eligible but negligible" case).
     *
     * @param thrower the player who threw this flash, for event attribution
     * @param point   the cell the flashbang detonated on
     */
    private void detonateFlash(PlayerId thrower, GridPosition point) {
        Position detonation = map.cellCenter(point);
        int tick = engine.state().tickIndex();
        for (Player victim : ordered) {
            if (!victim.alive()) {
                continue;
            }
            boolean exposed = new SightCone(ai.facingDegrees(victim.id()), SIGHT_FIELD_OF_VIEW_DEGREES)
                    .isVisible(map, victim.mover().position(), detonation, blockers);
            if (exposed) {
                FlashBang.Exposure exposure = FlashBang.exposureAt(distanceBetween(victim.mover().position(), detonation));
                victim.applyFlash(tick, exposure.fullBlindTicks(), exposure.fadeTicks());
                if (exposure.fullBlindTicks() > 0 || exposure.fadeTicks() > 0) {
                    engine.state().eventStream().add(new PlayerBlinded(
                            tick, thrower, victim.id(), exposure.fullBlindTicks(), exposure.fadeTicks()));
                }
            }
        }
    }

    /** @return whether {@code observer} currently has direct sight of {@code target}, for tests only */
    boolean seesForTest(Player observer, Player target) {
        return sees(observer, target);
    }

    /** Internal identity lookup keeps mutable players inside the round scheduler. */
    private Player playerById(PlayerId id) {
        for (Player player : round.players()) {
            if (player.id().equals(id)) {
                return player;
            }
        }
        throw new IllegalArgumentException("unknown player " + id);
    }

    /** Internal direct-fire eligibility combines living state, enemy side, flash blindness
     * (roadmap H2), cone and blockers. */
    private boolean sees(Player observer, Player target) {
        return observer.alive() && target.alive() && observer.side() != target.side()
                && !observer.isFullyBlind(engine.state().tickIndex())
                && new SightCone(ai.facingDegrees(observer.id()), SIGHT_FIELD_OF_VIEW_DEGREES)
                .isVisible(map, observer.mover().position(), target.mover().position(), blockers);
    }

    /**
     * Observes current directed visibility using the same living/cone/blocker checks as combat.
     * This is geometric visibility, not a belief update or a new detection event.
     * @param observer observing player
     * @param target potential enemy
     * @return whether the observer currently sees the living enemy
     * @throws IllegalArgumentException if either identity is unknown
     */
    public boolean canSee(PlayerId observer, PlayerId target) {
        return sees(playerById(observer), playerById(target));
    }

    /**
     * Enables read-only impact capture from the next simulation tick onward.
     * Observation is disabled by default and neither changes decisions nor consumes RNG.
     */
    public void enableCombatImpactObservations() {
        observeCombatImpacts = true;
    }

    /**
     * Returns immutable firearm impacts from the latest completed tick, in firing order.
     * A later tick replaces these observations; a call after round completion retains
     * the final tick. Disabled observation and ticks without firearm damage return empty lists.
     * @return latest-tick impact observations, never null
     */
    public List<CombatImpactObservation> combatImpactObservations() {
        return List.copyOf(combatImpacts);
    }

    /** Internal scheduler: acquire in ID order, then consume only due fire in time/ID order. */
    private void advanceCombat() {
        double now = engine.state().tickIndex() * (double) Engine.TICK_MS;
        double end = now + Engine.TICK_MS;
        for (Player player : ordered) {
            FireState state = fire.get(player.id());
            if (!player.alive()) {
                endContact(player, CombatActivity.Kind.DIED, now);
                continue;
            }
            boolean immobilized = round.isImmobilized(player.id());
            if (state.target != null) {
                Player target = playerById(state.target);
                if (!target.alive()) endContact(player, CombatActivity.Kind.TARGET_DOWN, now);
                else if (immobilized || !sees(player, target)) endContact(player, CombatActivity.Kind.DISENGAGED, now);
            }
            if (state.target == null && !immobilized) {
                Player target = ordered.stream().filter(candidate -> sees(player, candidate))
                        .min(Comparator.comparingDouble((Player p) -> distanceBetween(player, p))
                                .thenComparingInt(p -> p.id().value())).orElse(null);
                if (target != null) {
                    var timing = CombatTiming.acquire(toCombatant(player, target), engine.state().rng());
                    state.target = target.id();
                    state.reactionEnds = now + timing.reactionMs();
                    state.aimEnds = state.reactionEnds + timing.aimMs();
                    state.due = Math.max(state.aimEnds, state.weaponReady);
                    state.fired = false;
                    activity(player, target.id(), CombatActivity.Kind.ACQUIRED, now);
                    relaySight(player, target);
                }
            }
        }
        // Continuously visible enemies stay current even while the player aims elsewhere.
        // Acquisition above reads old expectation before this tick's new sight updates.
        for (Player observer : ordered) for (Player target : ordered) if (sees(observer, target)) {
            Perception.recordSighting(beliefs, observer, target, map, engine.state().tickIndex());
        }
        while (true) {
            Player shooter = null;
            double earliest = end;
            for (Player candidate : ordered) {
                FireState state = fire.get(candidate.id());
                if (candidate.alive() && !round.isImmobilized(candidate.id()) && state.target != null
                        && state.due < earliest) {
                    shooter = candidate;
                    earliest = state.due;
                }
            }
            if (shooter == null) break;
            FireState state = fire.get(shooter.id());
            Player target = playerById(state.target);
            if (!sees(shooter, target)) {
                endContact(shooter, target.alive() ? CombatActivity.Kind.DISENGAGED : CombatActivity.Kind.TARGET_DOWN, earliest);
                continue;
            }
            var attacker = toCombatant(shooter, target);
            double rawDamage;
            CombatImpactObservation.Armor observedArmor = null;
            if (target.loadout().isPresent()) {
                var gear = target.loadout().orElseThrow();
                var hit = CombatTiming.resolveArmor(attacker, toCombatant(target, shooter), gear.armor(), gear.helmet());
                rawDamage = hit.healthDamage();
                if (observeCombatImpacts) {
                    observedArmor = new CombatImpactObservation.Armor(gear.armor(), gear.helmet(), hit.armorUsed());
                }
                target.consumeArmor(hit.armorUsed());
            } else rawDamage = CombatTiming.damage(attacker, toCombatant(target, shooter));
            double amount = Math.min(target.health(), rawDamage);
            if (observeCombatImpacts) {
                var support = new ArrayList<PlayerId>();
                for (Player teammate : ordered) {
                    if (teammate.side() == target.side() && !teammate.id().equals(target.id())
                            && sees(teammate, shooter)) support.add(teammate.id());
                }
                combatImpacts.add(new CombatImpactObservation(engine.state().tickIndex(), earliest - now,
                        shooter.id(), target.id(), target.side(), java.util.Optional.ofNullable(observedArmor),
                        amount, sees(target, shooter), support));
            }
            activity(shooter, target.id(), CombatActivity.Kind.FIRED, earliest);
            Perception.recordSound(beliefs, shooter, round.livingPlayers(target.side()), map,
                    Perception.GUNFIRE_RADIUS_CELLS, Perception.SOUND_CONFIDENCE, engine.state().tickIndex());
            // Hearing a shot must not replace a still-valid direct sighting with weaker sound info.
            for (Player observer : ordered) if (sees(observer, shooter))
                Perception.recordSighting(beliefs, observer, shooter, map, engine.state().tickIndex());
            engine.state().eventStream().add(new Damage(engine.state().tickIndex(), shooter.id(), target.id(), amount, shooter.weapon(defaultWeapon)));
            round.applyDamage(target.id(), amount);
            state.fired = true;
            state.weaponReady = earliest + CombatTiming.intervalMs(attacker);
            state.due = state.weaponReady;
            if (!target.alive()) {
                Integer previousKill = lastKillTick.get(target.id());
                boolean trade = previousKill != null && engine.state().tickIndex() - previousKill <= TRADE_WINDOW_TICKS;
                engine.state().eventStream().add(new Kill(engine.state().tickIndex(), shooter.id(), target.id(), shooter.weapon(defaultWeapon), trade));
                forgetDeadPlayer(target.id());
                lastKillTick.put(shooter.id(), engine.state().tickIndex());
                Perception.recordDeath(beliefs, shooter, round.livingPlayers(target.side()), map, engine.state().tickIndex());
                endContact(target, CombatActivity.Kind.DIED, earliest);
                for (Player observer : ordered) if (target.id().equals(fire.get(observer.id()).target))
                    endContact(observer, CombatActivity.Kind.TARGET_DOWN, earliest);
            }
        }
    }

    /** Public death information invalidates positions, including archived dead observers' beliefs. */
    private void forgetDeadPlayer(PlayerId victim) {
        for (BeliefState state : beliefs.values()) state.recordConfirmedDeath(victim);
    }

    /** Internal cancellation clears the target while preserving the shared weapon cooldown. */
    private void endContact(Player player, CombatActivity.Kind reason, double time) {
        FireState state = fire.get(player.id());
        if (state.target == null) return;
        activity(player, state.target, reason, time);
        state.target = null;
    }

    /** Internal event emission converts absolute simulated milliseconds to tick plus offset. */
    private void activity(Player player, PlayerId target, CombatActivity.Kind kind, double time) {
        int tick = (int) (time / Engine.TICK_MS);
        engine.state().eventStream().add(new CombatActivity(tick, time - tick * (double) Engine.TICK_MS, player.id(), target, kind));
    }

    /**
     * Reads combat phase and remaining simulated time without exposing mutable deadlines.
     * @param id player in this round
     * @return immutable current snapshot, including dead and idle players; remaining
     *         time is measured from the current engine tick boundary
     * @throws IllegalArgumentException if id is unknown
     */
    public CombatStatus combatStatusOf(PlayerId id) {
        Player player = playerById(id);
        FireState state = fire.get(id);
        if (!player.alive()) return new CombatStatus(id, null, CombatStatus.Phase.DEAD, 0);
        if (state.target == null) return new CombatStatus(id, null, CombatStatus.Phase.IDLE, 0);
        double now = engine.state().tickIndex() * (double) Engine.TICK_MS;
        if (now < state.reactionEnds) return new CombatStatus(id, state.target, CombatStatus.Phase.REACTING, state.reactionEnds - now);
        if (!state.fired && now < state.aimEnds) return new CombatStatus(id, state.target, CombatStatus.Phase.AIMING, state.aimEnds - now);
        return new CombatStatus(id, state.target, CombatStatus.Phase.FIRING, Math.max(0, state.due - now));
    }

    /** Internal projection uses current movement, health, distance, flash penalty
     * (roadmap H2), belief-based expectation, and IGL designation (roadmap I, P7). */
    private Combatant toCombatant(Player self, Player opponent) {
        double distance = distanceBetween(self, opponent);
        double expectation = expectationOf(self, opponent);
        return new Combatant(
                self.attributes(), self.weapon(defaultWeapon), distance, movement.get(self.id()), expectation, false,
                self.health(), self.flashPenalty(engine.state().tickIndex()), self.isDesignatedIgl());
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

    /** Internal continuous-position distance shared by selection and current hit calculations. */
    private static double distanceBetween(Player a, Player b) {
        return distanceBetween(a.mover().position(), b.mover().position());
    }

    /** Internal continuous-position distance between two arbitrary points - also used by
     * {@link #detonateFlash} for a point (the detonation) that isn't a player. */
    private static double distanceBetween(Position a, Position b) {
        return StrictMath.hypot(a.x() - b.x(), a.y() - b.y());
    }

    /**
     * Returns one player's live belief state — the same object {@link #toCombatant}
     * itself reads for expectation (roadmap E1/E5). Read-only by convention, not by
     * type: this hands back the actual mutable {@link BeliefState}, the same trust
     * boundary this codebase already extends to {@link Player} and {@link RoundState}.
     * Calling {@link BeliefState#update} on it from outside this class would corrupt
     * a live match's belief tracking — a consumer like a viewer's perception inspector
     * must only read it.
     *
     * @param id the player whose belief state to return
     * @return that player's {@link BeliefState}
     * @throws NullPointerException if {@code id} isn't a player in this round
     */
    public BeliefState beliefStateOf(PlayerId id) {
        return Objects.requireNonNull(beliefs.get(id), () -> id + " is not a player in this round");
    }

    /**
     * Returns this round's single RNG instance — the same one every other
     * roadmap-1.1-compliant draw in this round uses, in whatever fixed order each
     * caller documents for its own draws.
     *
     * @return the round's RNG
     */
    public Rng rng() {
        return engine.state().rng();
    }

    /**
     * Returns the current simulated tick — the same clock {@link #beliefStateOf} and
     * {@link #combatStatusOf} are read against, exposed for a driver like
     * {@link KnowledgeBasedFacing} that needs to judge how recent a belief is.
     *
     * @return the current tick index
     */
    public int currentTick() {
        return engine.state().tickIndex();
    }

    /**
     * Returns the round's live sight blockers — the map's static geometry plus every
     * {@link SmokeCloud} thrown so far (roadmap H1) — for a driver like
     * {@link KnowledgeBasedFacing} that needs to judge actual current visibility rather
     * than static-only geometry (roadmap FACING-prework.md §8). Backed by the same list
     * {@link #canSee} itself queries; a caller must not mutate it.
     *
     * @return this round's live sight blockers, growing as smoke is thrown
     */
    public List<SightBlocker> liveBlockers() {
        return Collections.unmodifiableList(blockers);
    }

    /**
     * Reads a player's current facing for teammate exposure estimates.
     * Callers must restrict tactical reads to their own team or observed information.
     * @param playerId player whose facing is requested
     * @return clockwise degrees from east
     * @throws IllegalArgumentException if the player is unknown
     */
    public double facingDegreesOf(PlayerId playerId) {
        playerById(playerId);
        return ai.facingDegrees(playerId);
    }

    // ---- Test-only hooks --------------------------------------------------------------
    // Package-private: only RoundSimulatorTest uses this, to read the exact expectation
    // a duel would use without re-deriving DuelModel's math or scripting a multi-seed
    // statistical scenario (roadmap E1/E2's whole point is that expectation now depends
    // on perception, not a flat constant - this hook lets a test prove that directly).

    /** @return the exact expectation {@link #toCombatant} would compute for this contact right now */
    double expectationOfForTest(Player self, Player opponent) {
        return expectationOf(self, opponent);
    }
    /** Returns elapsed ticks since this engine prepared the current round.
     * @return nonnegative round-relative time
     */
    public int elapsedRoundTicks() { return currentTick() - engine.roundStartTick(); }

    private PlayerId completedDefuser;

    /** Returns the actual actor of a completed defuse, retained before Bomb drops that identity.
     * @return completed defuser, absent before successful completion
     */
    public java.util.Optional<PlayerId> completedDefuser() { return java.util.Optional.ofNullable(completedDefuser); }

    /** Inventory is consumed after target validation; historical direct-throw diagnostics are unchanged. */
    private void validateEquippedThrow(PlayerId thrower, GridPosition target, UtilityKind kind) {
        var player = playerById(thrower);
        if (player.loadout().isEmpty()) return;
        if (round.isOver()) throw new IllegalStateException("Cannot throw after round end");
        map.cellAt(target.x(), target.y());
        player.consumeUtility(kind);
    }

}
