package io.github.unofficialret3.cssim.engine.ai;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.combat.WeaponCategory;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.perception.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Internal tests pin the approved approximation and its single scoring consumer. */
class MapKnowledgeInferenceTest {
    @Test void controlledEvidenceChangesOnlyTheUnaccountedApproximation() {
        assertEquals(3.4, MapKnowledgeInference.unaccounted(3, 5, 0), 1e-12);
        assertEquals(Double.doubleToRawLongBits(3), Double.doubleToRawLongBits(MapKnowledgeInference.unaccounted(3, 5, 50)));
        assertEquals(2.6, MapKnowledgeInference.unaccounted(3, 5, 100), 1e-12);
        for (double knowledge : new double[]{0, 50, 100}) {
            assertEquals(5, MapKnowledgeInference.unaccounted(5, 5, knowledge));
            assertTrue(MapKnowledgeInference.unaccounted(0, 5, knowledge) >= 0);
            assertTrue(MapKnowledgeInference.unaccounted(0, 5, knowledge) <= 5);
        }
        assertEquals(1, MapKnowledgeInference.unaccounted(0, 5, 0), 1e-12);
        assertEquals(0, MapKnowledgeInference.unaccounted(0, 5, 100));
        assertEquals(Double.doubleToRawLongBits(-0.0), Double.doubleToRawLongBits(MapKnowledgeInference.unaccounted(-0.0, 5, 50)));
    }

    @Test void invalidArgumentsCannotEnterTheNeutralBranchOrOtherBranches() {
        for (double knowledge : new double[]{0, 50, 100}) {
            for (double legacy : new double[]{-1, 6, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
                assertThrows(IllegalArgumentException.class, () -> MapKnowledgeInference.unaccounted(legacy, 5, knowledge));
            for (int count : new int[]{0, -1})
                assertThrows(IllegalArgumentException.class, () -> MapKnowledgeInference.unaccounted(0, count, knowledge));
        }
        for (double knowledge : new double[]{-.001, 100.001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> MapKnowledgeInference.unaccounted(3, 5, knowledge));
    }

    @Test void urgencyChangesWhileStoredBeliefsContactExpectationAndAttributesStayIdentical() {
        for (double knowledge : new double[]{0, 50, 100}) {
            var context = context(knowledge, 5);
            var beliefs = context.simulator().beliefStateOf(context.player().id());
            for (int id : new int[]{2, 3}) beliefs.update(new EnemyBelief(new PlayerId(id), new ZoneId("Z"), 0, 1, InfoSource.SIGHT));
            var stored = beliefs.allBeliefs();
            var attributes = context.player().attributes();
            double expectation = beliefs.expectationOf(new PlayerId(2), new ZoneId("Z"), 0, attributes.gameSense());
            double expected = knowledge == 0 ? .68 : knowledge == 50 ? .6 : .52;
            assertEquals(expected, new InformationUrgencyConsideration().score(context, new Peek(new ZoneId("Z"), new ZoneId("Z"))), 1e-12);
            assertEquals(stored, beliefs.allBeliefs());
            assertEquals(3, beliefs.stillUnaccounted(List.of(new PlayerId(2), new PlayerId(3), new PlayerId(4), new PlayerId(5), new PlayerId(6)), 0, attributes.gameSense()));
            assertEquals(expectation, beliefs.expectationOf(new PlayerId(2), new ZoneId("Z"), 0, attributes.gameSense()));
            assertSame(attributes, context.player().attributes());
        }
    }

    @Test void noEvidenceNullSimulatorAndZeroEnemiesKeepTheirExistingConstants() {
        var score = new InformationUrgencyConsideration();
        for (double knowledge : new double[]{0, 50, 100}) {
            var context = context(knowledge, 5);
            assertEquals(1, score.score(context, new Peek(new ZoneId("Z"), new ZoneId("Z"))));
            assertEquals(.5, score.score(new TacticalContext(context.player(), context.round(), context.map(), null, 0), new Peek(new ZoneId("Z"), new ZoneId("Z"))));
            assertEquals(0, score.score(context(knowledge, 0), new Peek(new ZoneId("Z"), new ZoneId("Z"))));
        }
    }

    /** Real simulator owns knowledge; the fixed driver never advances combat or perception. */
    private static TacticalContext context(double knowledge, int enemies) {
        var map = GridMapLoader.load("""
            {"mapId":"test","cellSize":32,"width":3,"height":1,
            "legend":{".":{"walkable":true,"blocksSight":false}},"cells":["..."],
            "zoneLegend":{"Z":"Z"},"zones":["ZZZ"]}
            """);
        var players = new ArrayList<Player>();
        for (int id = 1; id <= enemies + 1; id++) players.add(new Player(new PlayerId(id), id == 1 ? Side.T : Side.CT,
                new Mover(map, map.cellCenter(new GridPosition(id == 1 ? 0 : 2, 0)), 200), Attributes.AVERAGE));
        var subject = players.getFirst();
        var round = new RoundState(new RoundRules(300, 32, 100, 400, List.of()), map, players, subject.id());
        var payload = new MapKnowledge(map.mapId(), players.stream().map(p -> new MapKnowledge.Entry(p.id(), p.id().equals(subject.id()) ? knowledge : 50)).toList());
        var weapon = new WeaponDefinition("test", "Test", WeaponCategory.RIFLE, List.of(Side.T, Side.CT), 0, 30, .7, .97, 4, 600);
        var driver = new RoundDriver() {
            @Override public void advanceOneTick(RoundState state) { }
            @Override public double facingDegrees(PlayerId id) { return 0; }
        };
        var simulator = new RoundSimulator(new Engine(new MatchSetup(map.mapId()), 7), round, map, List.of(new StaticSightBlocker(map)), weapon, driver, payload);
        return new TacticalContext(subject, round, map, simulator, 0);
    }
}
