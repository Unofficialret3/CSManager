package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Engine-owned factory that assembles the pieces of one standard 5v5 round from a
 * {@link RoundSetup} (roadmap I, P1) — the single construction path {@code batch} and
 * {@code viewer} both call, replacing the duplicated construction that used to live in
 * {@code BatchRunner.play()} and {@code LiveRound}'s constructor and had drifted out of
 * sync (the viewer was missing dispositions, role assignments and scenario AI weights).
 *
 * <p>Deliberately stops short of constructing {@link RoundSimulator} itself: a caller
 * may need to wrap the returned {@link Assembly#look()} driver first (e.g. batch's
 * optional {@code EncounterTrace}), and {@link RoundSimulator}'s constructor needs that
 * final driver up front. Callers finish the two remaining steps themselves: build the
 * {@link RoundSimulator} with whatever driver they chose, then call
 * {@link TacticalAi#attachSimulator} and {@link KnowledgeBasedFacing#attachSimulator}
 * once each, before the first tick — the same two-phase-construction contract those
 * classes already document.
 */
public final class StandardRound {

    /** Every standard round's shared placeholder movement speed (roadmap 1.8/J: no
     * per-player speed skill or economy-driven loadout yet). */
    public static final double MOVE_SPEED_UNITS_PER_SECOND = 200.0;

    private StandardRound() {
    }

    /**
     * Assembles one standard round's {@link RoundState}, {@link TacticalAi} and
     * {@link KnowledgeBasedFacing} from a {@link RoundSetup}, reusing an
     * already-constructed {@link Engine}'s single RNG (roadmap I, P2 — never a second
     * {@link Rng} instance). The caller is responsible for having already resolved
     * {@code engine}'s {@link MatchStart} decision, exactly as
     * {@link #assemble(RoundSetup, long)} does internally for its own convenience path.
     *
     * @param setup  this round's map/weapon/players/roles/weights
     * @param engine the match's engine, already past {@link MatchStart}
     * @return the assembled, not-yet-simulated round
     * @throws NullPointerException if either argument is null
     */
    public static Assembly assemble(RoundSetup setup, Engine engine) {
        Objects.requireNonNull(setup, "setup");
        Objects.requireNonNull(engine, "engine");
        GridMap map = setup.map();

        List<Player> players = new ArrayList<>();
        for (RoundSetup.PlayerSetup spec : setup.players()) {
            Mover mover = new Mover(map, spec.spawn(), MOVE_SPEED_UNITS_PER_SECOND);
            players.add(new Player(spec.id(), spec.side(), mover, spec.attributes(), spec.disposition(),
                    spec.isDesignatedIgl()));
        }

        // These rules/site zones aren't carried by RoundSetup (see its class Javadoc) and are
        // fixed here instead. batch.Scenario.fingerprint()'s hardcoded policy string mirrors
        // this method's constants (speed/commands/spawn/rules) by hand — keep both in sync.
        RoundRules rules = new RoundRules(RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        PlayerId carrier = players.stream().filter(p -> p.side() == Side.T).findFirst().orElseThrow().id();
        RoundState round = new RoundState(rules, map, players, carrier, engine.roundPressureContext());

        // Side-first command assignment preserves tactics when team-A/B labels are swapped.
        List<Player> aiPlayers = Stream.concat(
                players.stream().filter(p -> p.side() == Side.T),
                players.stream().filter(p -> p.side() == Side.CT)).toList();

        // Always the 9-arg TacticalAi constructor now: with two empty maps it is,
        // by that constructor's own delegation chain, byte-for-byte identical to the
        // 7-arg one, so every setup predating roadmap I's P5 (which defaults
        // gameplanZoneObjectives to Map.of() via RoundSetup's compatibility
        // constructor) behaves unchanged. gameplanUtilityObjectives production
        // wiring stays deferred: UtilityObjective is an engine.tactics type, and
        // RoundSetup must never import engine.tactics (see its own Javadoc).
        TacticalAi tactical = new TacticalAi(map, aiPlayers, new ZoneId("A_SITE"), new ZoneId("B_SITE"),
                setup.aiWeights(), engine.state().rng(), setup.roleAssignments(),
                setup.gameplanZoneObjectives(), Map.of());
        KnowledgeBasedFacing look = new KnowledgeBasedFacing(tactical, map, aiPlayers);

        return new Assembly(engine, round, map, setup.weapon(), tactical, look);
    }

    /**
     * Convenience overload that constructs its own {@link Engine}, submits its
     * {@link MatchStart} decision, then delegates to {@link #assemble(RoundSetup,
     * Engine)}.
     *
     * @param setup this round's map/weapon/players/roles/weights
     * @param seed  the match seed (roadmap 1.1)
     * @return the assembled, not-yet-simulated round
     * @throws NullPointerException if {@code setup} is null
     */
    public static Assembly assemble(RoundSetup setup, long seed) {
        Objects.requireNonNull(setup, "setup");
        Engine engine = new Engine(new MatchSetup(setup.map().mapId()), seed);
        engine.submit(new DummyController().decide(engine.advanceToNextDecisionPoint()));
        return assemble(setup, engine);
    }

    /**
     * The pieces {@link #assemble} produced, ready for a caller to finish wiring into a
     * {@link RoundSimulator}.
     *
     * @param engine   the round's engine, already past {@link MatchStart}
     * @param round    the round's state, not yet simulated
     * @param map      the map being played
     * @param weapon   the shared weapon every player is treated as carrying
     * @param tactical the round's {@link TacticalAi}; needs
     *                 {@link TacticalAi#attachSimulator} called once the
     *                 {@link RoundSimulator} exists
     * @param look     the round's {@link KnowledgeBasedFacing}, wrapping {@code
     *                 tactical}; needs {@link KnowledgeBasedFacing#attachSimulator}
     *                 called the same way
     */
    public record Assembly(
            Engine engine,
            RoundState round,
            GridMap map,
            WeaponDefinition weapon,
            TacticalAi tactical,
            KnowledgeBasedFacing look) {
    }
}
