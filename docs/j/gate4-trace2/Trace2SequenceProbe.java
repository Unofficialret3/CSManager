package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.igl.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** Independently joins changed plant trajectories to unchanged sequence learning. */
public final class Trace2SequenceProbe {
    /** Static diagnostic entry point only. */
    private Trace2SequenceProbe() { }
    /**
     * Checks the exact seed paths used by the four trajectory-dependent sequence tests.
     * @param args unused
     * @throws Exception if content, simulation or independent learning joins fail
     */
    public static void main(String[] args) throws Exception {
        var members = new ArrayList<Roster.Member>();
        members.add(new Roster.Member("igl", new Attributes(50,50,50,50,50,50,50,50,50),
                Disposition.NEUTRAL, "", "", new IglProfile(List.of(), 0.0, 0.6)));
        for (int i=2; i<=5; i++) members.add(new Roster.Member("p"+i, Attributes.AVERAGE));
        var scenario = new Scenario(Inputs.roster("",true), new Roster("Team B",members,"igl"),
                Inputs.map("arena_01"), Inputs.weapons(""), "ak_47", Side.T);
        var paths = new LinkedHashMap<String, List<Long>>();
        paths.put("tendency", List.of(30L,31L)); paths.put("resume", List.of(31L,38L));
        paths.put("overlap", List.of(72L,72L)); paths.put("learning", List.of(67L,120L,154L));
        for (var path : paths.entrySet()) {
            var tendency = SiteCommitmentTendency.initial(Side.T, scenario.map().mapId());
            for (long seed : path.getValue()) {
                var report = SequenceRunner.run(scenario,tendency,1,seed);
                var base = scenario.toRoundSetup();
                var setup = new RoundSetup(base.map(),base.weapon(),base.players(),base.roleAssignments(),
                        base.aiWeights(),base.gameplanZoneObjectives(),scenario.tactics(Optional.of(tendency)));
                var engine = new Engine(setup,seed); var controller = new DummyController();
                engine.submit(controller.decide(engine.advanceToNextDecisionPoint()));
                var start = engine.advanceToNextDecisionPoint();
                engine.submit(Side.T,controller.decide(start)); engine.submit(Side.CT,controller.decide(start));
                while (!engine.isFinished()) engine.advanceOneTick();
                var plants = engine.state().eventStream().events().stream().filter(BombPlanted.class::isInstance)
                        .map(BombPlanted.class::cast).toList();
                if (plants.size()>1) throw new IllegalStateException("Multiple plants in single fixture round");
                var site = plants.isEmpty() ? Optional.<io.github.unofficialret3.cssim.engine.map.ZoneId>empty()
                        : Optional.of(plants.getFirst().site());
                if (!site.equals(report.rounds().getFirst().observedSite()))
                    throw new IllegalStateException("Sequence observation differs from independent neutral plant");
                var expected = site.isPresent() ? SiteCommitmentTracker.observe(tendency,site.get(),0.6,
                        tendency.lastUpdatedRound()+1) : tendency;
                if (!expected.equals(report.finalTendency())) throw new IllegalStateException("Learning fold mismatch");
                var row = new LinkedHashMap<String,Object>();
                row.put("path",path.getKey()); row.put("seed",seed); row.put("plants",plants.size());
                row.put("opportunitiesBefore",tendency.opportunities());
                row.put("opportunitiesAfter",report.finalTendency().opportunities());
                row.put("eventHash",engine.state().eventStream().contentHash());
                System.out.println(JsonWriter.write(row));
                tendency=report.finalTendency();
            }
        }
    }
}
