package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.combat.WeaponCatalog;
import io.github.unofficialret3.cssim.engine.combat.WeaponCatalogLoader;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.Controller;
import io.github.unofficialret3.cssim.engine.core.Decision;
import io.github.unofficialret3.cssim.engine.core.DecisionPoint;
import io.github.unofficialret3.cssim.engine.core.DummyController;
import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.MatchSetup;
import io.github.unofficialret3.cssim.engine.core.PlaceholderAi;
import io.github.unofficialret3.cssim.engine.core.Player;
import io.github.unofficialret3.cssim.engine.core.PlayerId;
import io.github.unofficialret3.cssim.engine.core.RoundRules;
import io.github.unofficialret3.cssim.engine.core.RoundSimulator;
import io.github.unofficialret3.cssim.engine.core.RoundState;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.GridMapLoader;
import io.github.unofficialret3.cssim.engine.map.GridPosition;
import io.github.unofficialret3.cssim.engine.map.Mover;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.StaticSightBlocker;
import io.github.unofficialret3.cssim.engine.map.ZoneId;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Smoke-test entry point for Block C: runs one full 5v5 round on {@code arena_01} via
 * {@link RoundSimulator} and prints the resulting round-log (roadmap C5's DoD: "Eine
 * komplette Runde läuft headless durch. Der Round-Log liest sich wie ein Bericht").
 * Not the real batch CLI — {@code --a/--b/--map/--n/--seed/--out} argument parsing and
 * running many seeds is Block D's D1, once there's a roster/economy worth pointing at.
 */
public final class Main {

    private static final long SEED = 42L;
    private static final String WEAPON_ID = "ak_47";

    private Main() {
    }

    /**
     * Runs one round and prints its round-log to standard out.
     *
     * @param args unused for now
     */
    public static void main(String[] args) {
        GridMap map = loadMap();
        WeaponCatalog weapons = loadWeapons();
        WeaponDefinition weapon = weapons.require(WEAPON_ID);

        MatchSetup setup = new MatchSetup(map.mapId());
        Engine engine = new Engine(setup, SEED);
        Controller controller = new DummyController();

        // Roadmap 1.9's loop, verbatim in shape - today this handles exactly one
        // decision point (MatchStart) before isFinished() is already true.
        while (!engine.isFinished()) {
            DecisionPoint decisionPoint = engine.advanceToNextDecisionPoint();
            Decision decision = controller.decide(decisionPoint);
            engine.submit(decision);
        }

        List<Player> players = buildRoster(map);
        List<SightBlocker> blockers = List.of(new StaticSightBlocker(map));
        RoundRules rules = new RoundRules(
                RoundRules.DEFAULT_ROUND_TIME_TICKS, RoundRules.DEFAULT_PLANT_TICKS,
                RoundRules.DEFAULT_DEFUSE_TICKS, RoundRules.DEFAULT_BOMB_FUSE_TICKS,
                List.of(new ZoneId("A_SITE"), new ZoneId("B_SITE")));
        RoundState round = new RoundState(rules, map, players, players.get(0).id());
        PlaceholderAi ai = new PlaceholderAi(map, players, new GridPosition(28, 3), new GridPosition(28, 15));
        RoundSimulator simulator = new RoundSimulator(engine, round, map, blockers, weapon, ai);

        simulator.runToCompletion();

        RoundLogFormatter formatter = new RoundLogFormatter();
        for (Event event : engine.state().eventStream().events()) {
            if (event instanceof Tick) {
                continue; // one tick every 100ms would drown the report in noise
            }
            System.out.println(formatter.format(event));
        }
    }

    /** Ten average-attribute players, five T (site spawn) and five CT (site spawn). */
    private static List<Player> buildRoster(GridMap map) {
        List<Player> players = new ArrayList<>();
        int[] tRows = {2, 4, 8, 14, 16};
        for (int i = 0; i < 5; i++) {
            players.add(spawn(map, i + 1, Side.T, new GridPosition(3, tRows[i])));
        }
        int[] ctRows = {6, 7, 8, 9, 10};
        for (int i = 0; i < 5; i++) {
            players.add(spawn(map, i + 6, Side.CT, new GridPosition(29, ctRows[i])));
        }
        return players;
    }

    private static Player spawn(GridMap map, int id, Side side, GridPosition at) {
        Mover mover = new Mover(map, map.cellCenter(at), 200.0);
        return new Player(new PlayerId(id), side, mover, Attributes.AVERAGE);
    }

    private static GridMap loadMap() {
        return GridMapLoader.load(readResource("/maps/arena_01.json"));
    }

    private static WeaponCatalog loadWeapons() {
        return WeaponCatalogLoader.load(readResource("/weapons.json"));
    }

    private static String readResource(String path) {
        try (InputStream stream = Main.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IOException("Missing bundled resource: " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
