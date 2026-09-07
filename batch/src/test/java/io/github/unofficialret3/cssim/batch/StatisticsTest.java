package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Hand-authored events check metric definitions independently of the simulation. */
class StatisticsTest {
    /** Assists and causal traded deaths must not simply mirror Kill.wasTrade flags. */
    @Test void computesDamageAssistsKastAndOpeningFromEvents() {
        var scenario = BatchRunnerTest.scenario(); var weapon = scenario.weapons().require("ak_47");
        var events = new EventStream();
        events.add(new Damage(1,new PlayerId(1),new PlayerId(6),30,weapon));
        events.add(new Damage(1,new PlayerId(3),new PlayerId(6),19,weapon));
        events.add(new Damage(1,new PlayerId(4),new PlayerId(6),20,weapon));
        events.add(new Damage(1,new PlayerId(2),new PlayerId(6),31,weapon));
        events.add(new Kill(1,new PlayerId(2),new PlayerId(6),weapon,false));
        events.add(new Kill(2,new PlayerId(7),new PlayerId(2),weapon,false));
        events.add(new Kill(52,new PlayerId(1),new PlayerId(7),weapon,false));
        events.add(new Kill(103,new PlayerId(8),new PlayerId(1),weapon,true));
        events.add(new RoundEnded(104,new RoundOutcome(Side.CT,RoundEndReason.ELIMINATION)));
        var sample = Statistics.analyze(0,42,scenario,events);
        assertEquals(1,sample.players().get(0).assists());
        assertEquals(0,sample.players().get(2).assists());
        assertEquals(1,sample.players().get(3).assists());
        assertEquals(30,sample.players().get(0).damage());
        assertTrue(sample.players().get(5).tradedDeath());
        assertTrue(sample.players().get(1).tradedDeath());
        assertFalse(sample.players().get(6).tradedDeath());
        assertEquals(1,sample.players().get(1).openingKills());
        assertEquals(1,sample.players().get(5).openingDeaths());
        var report = Statistics.summarize(java.util.List.of(sample));
        assertEquals(20,report.teams().getFirst().adr());
        assertEquals(1,report.teams().getFirst().openingWinRate());
        assertEquals(1,report.players().get(5).kast());
        assertEquals(10.4,report.duration().mean(),1e-10);
    }

    /** No-contact rounds still count toward win/plant rates but have undefined opening success. */
    @Test void handlesNoKillsAndUsesCompletedPlantEvents() {
        var events = new EventStream();
        events.add(new BombPlanted(20,new PlayerId(1),new io.github.unofficialret3.cssim.engine.map.ZoneId("A_SITE")));
        events.add(new RoundEnded(420,new RoundOutcome(Side.T,RoundEndReason.BOMB_EXPLODED)));
        var report = Statistics.summarize(java.util.List.of(Statistics.analyze(0,42,BatchRunnerTest.scenario(),events)));
        assertTrue(Double.isNaN(report.teams().getFirst().openingWinRate()));
        assertEquals(0,report.teams().getFirst().openingRate());
        assertEquals(1,report.teams().getFirst().plantRate());
        assertEquals(0,report.teams().getLast().plantRate());
        assertEquals(1,report.players().getFirst().kast());
    }

    /** Team identity survives swapping A to CT; B receives the T win and plant. */
    @Test void mapsTeamIdentityWhenSidesAreSwapped() {
        var baseline = BatchRunnerTest.scenario();
        var scenario = new Scenario(baseline.a(),baseline.b(),baseline.map(),baseline.weapons(),baseline.weaponId(),Side.CT);
        var events = new EventStream();
        events.add(new BombPlanted(2,new PlayerId(6),new io.github.unofficialret3.cssim.engine.map.ZoneId("A_SITE")));
        events.add(new RoundEnded(5,new RoundOutcome(Side.T,RoundEndReason.BOMB_EXPLODED)));
        var report = Statistics.summarize(java.util.List.of(Statistics.analyze(0,42,scenario,events)));
        assertEquals(0,report.teams().getFirst().wins());
        assertEquals(1,report.teams().getLast().wins());
        assertEquals(0,report.teams().getFirst().plantRate());
        assertEquals(1,report.teams().getLast().plantRate());
        assertEquals(Side.CT,report.rounds().getFirst().players().getFirst().side());
    }

    /** Reference Wilson values at small N and at both extremes. */
    @Test void wilsonBoundsRemainUsefulAtZeroAndAllWins() {
        var interval = Statistics.wilson(5,10);
        assertEquals(.236593090512564,interval.low(),1e-12);
        assertEquals(.763406909487436,interval.high(),1e-12);
        assertEquals(0,Statistics.wilson(0,10).low(),1e-12);
        assertTrue(Statistics.wilson(0,10).high() > .27);
        assertEquals(1,Statistics.wilson(10,10).high(),1e-12);
        assertTrue(Statistics.wilson(10,10).low() < .73);
        assertThrows(IllegalArgumentException.class,()->Statistics.wilson(1,0));
    }
}
