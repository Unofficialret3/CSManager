package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.map.*;
import io.github.unofficialret3.cssim.engine.combat.*;
import io.github.unofficialret3.cssim.engine.perception.BeliefState;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Event instrumentation checks using one two-player round per test. */
class RoundTelemetryTest {
    /** Damage accounting must match state changes and never include overkill. */
    @Test void damageEventsAccountForExactlyTheHealthRemoved() {
        GridMap map = map("...", "...", "{\".\":null}");
        Player t = player(map,1,Side.T,0), ct = player(map,2,Side.CT,1);
        var engine = new Engine(new MatchSetup(map.mapId()),42);
        var round = new RoundState(new RoundRules(20,2,2,3,List.of()),map,List.of(t,ct),t.id());
        simulate(engine,round,map,new GridPosition(0,0),new GridPosition(1,0));
        for (Player player : List.of(t,ct)) {
            double damage = engine.state().eventStream().events().stream().filter(Damage.class::isInstance).map(Damage.class::cast)
                    .filter(event -> event.victim().equals(player.id())).mapToDouble(Damage::amount).sum();
            assertEquals(100-player.health(),damage,1e-9);
            assertTrue(damage >= 0 && damage <= 100);
        }
        assertEquals(1,engine.state().eventStream().events().stream().filter(Kill.class::isInstance).count());
    }

    /** A completed plant is emitted once, even when only the fuse ends the round. */
    @Test void emitsCompletedPlantWithPlayerAndSite() {
        GridMap map = map(".#.","A.B","{\".\":null,\"A\":\"A_SITE\",\"B\":\"B_SITE\"}");
        Player t = player(map,1,Side.T,0), ct = player(map,2,Side.CT,2);
        var engine = new Engine(new MatchSetup(map.mapId()),42);
        var round = new RoundState(new RoundRules(20,2,2,3,List.of(new ZoneId("A_SITE"),new ZoneId("B_SITE"))),map,List.of(t,ct),t.id());
        simulate(engine,round,map,new GridPosition(0,0),new GridPosition(2,0));
        var plants = engine.state().eventStream().events().stream().filter(BombPlanted.class::isInstance).map(BombPlanted.class::cast).toList();
        assertEquals(1,plants.size()); assertEquals(t.id(),plants.getFirst().player());
        assertEquals(new ZoneId("A_SITE"),plants.getFirst().site()); assertEquals(2,plants.getFirst().tickIndex());
        assertEquals(RoundEndReason.BOMB_EXPLODED,round.outcome().reason());
    }
    /** Round integration must persist exactly the standalone model's successful-trader health. */
    @Test void tradeChainsPersistWoundsAndAttributeDamageBeforeLaterKills() {
        int successfulTrades = 0, laterTrades = 0;
        var weapon = new WeaponDefinition("test","Test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,30,.7,.98,4,600);
        for (long seed = 0; seed < 1000; seed++) {
            var rng = new Rng(seed);
            // This test's map is entirely zoneless (below), and every contact here is a
            // scripted first-ever encounter - RoundSimulator's real belief state can
            // only ever produce NO_INFORMATION_EXPECTATION for it, never the old flat
            // placeholder, so the parallel standalone computation must match that.
            double expectation = BeliefState.NO_INFORMATION_EXPECTATION;
            var full = new Combatant(Attributes.AVERAGE,weapon,0,MovementState.STANDING,expectation,false);
            var strong = new Attributes(80,80,80,80,80,20, 50);
            var initial = DuelModel.resolve(new Combatant(strong,weapon,0,MovementState.STANDING,expectation,false),full,rng);
            if (!initial.aWon()) continue;
            var wounded = new Combatant(strong,weapon,0,MovementState.STANDING,expectation,false,initial.winnerHealthRemaining());
            var chain = Trade.resolveChain(wounded,List.of(full,full),rng);
            if (!chain.killerTraded()) continue;
            successfulTrades++;
            if (chain.engagements().size() > 1) laterTrades++;
            GridMap map = map("...","...","{\".\":null}");
            var players = List.of(new Player(new PlayerId(1),Side.T,new Mover(map,map.cellCenter(new GridPosition(0,0)),100),strong),player(map,2,Side.CT,0),player(map,3,Side.CT,0),player(map,4,Side.CT,0));
            var engine = new Engine(new MatchSetup(map.mapId()),seed);
            var round = new RoundState(new RoundRules(20,2,2,3,List.of()),map,players,players.getFirst().id());
            simulate(engine,round,map,new GridPosition(0,0),new GridPosition(0,0));
            int winningIndex = 1 + chain.engagements().size();
            assertEquals(chain.engagements().getLast().winnerHealthRemaining(),players.get(winningIndex).health(),1e-9);
            for (Player player : players) {
                double damage = engine.state().eventStream().events().stream().filter(Damage.class::isInstance).map(Damage.class::cast)
                        .filter(event->event.victim().equals(player.id())).mapToDouble(Damage::amount).sum();
                assertEquals(100-player.health(),damage,1e-9);
            }
            if (chain.engagements().size() > 1) {
                double expected = initial.winnerHealthRemaining()-chain.engagements().getFirst().winnerHealthRemaining();
                double credited = engine.state().eventStream().events().stream().filter(Damage.class::isInstance).map(Damage.class::cast)
                        .filter(event->event.attacker().equals(players.get(2).id()) && event.victim().equals(players.getFirst().id()))
                        .mapToDouble(Damage::amount).sum();
                assertEquals(expected,credited,1e-9);
            }
        }
        assertTrue(successfulTrades > 0);
        assertTrue(laterTrades > 0);
    }

    private static Player player(GridMap map,int id,Side side,int x) {
        return new Player(new PlayerId(id),side,new Mover(map,map.cellCenter(new GridPosition(x,0)),100),Attributes.AVERAGE);
    }
    private static void simulate(Engine engine,RoundState round,GridMap map,GridPosition a,GridPosition b) {
        var weapon = new WeaponDefinition("test","Test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,30,.7,.98,4,600);
        new RoundSimulator(engine,round,map,List.of(new StaticSightBlocker(map)),weapon,new PlaceholderAi(map,round.players(),a,b)).runToCompletion();
    }
    private static GridMap map(String cells,String zones,String zoneLegend) {
        return GridMapLoader.load("""
                {"mapId":"telemetry","cellSize":32,"width":3,"height":1,
                "legend":{".":{"walkable":true,"blocksSight":false},"#":{"walkable":false,"blocksSight":true}},
                "cells":["%s"],"zoneLegend":%s,"zones":["%s"]}
                """.formatted(cells,zoneLegend,zones));
    }
}
