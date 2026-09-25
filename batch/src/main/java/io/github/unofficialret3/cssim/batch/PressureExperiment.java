package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.ai.TacticalAi;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.economy.*;
import io.github.unofficialret3.cssim.engine.replay.FullMatchManifest;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.IntStream;

/** J-09 paired mechanism pilot using complete production regulation matches.
 * No simulation decisions live here; only accepted engine recommendations and measurements.
 */
public final class PressureExperiment {
    /** Static experiment entry point only. */
    private PressureExperiment() { }

    /** Runs the predeclared Composure 20/80 comparison, with independent matches parallelized.
     * Team B stays at 50; starting sides alternate by seed parity. All output uses a fixed
     * seed/map/arm order even when independent matches finish out of order.
     * @param args fresh output directory, pair count per map, first seed
     * @throws IOException if rules or output cannot be read/written
     * @throws IllegalArgumentException for invalid arguments, existing output or invalid content
     */
    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IllegalArgumentException("Usage: PressureExperiment OUT PAIRS FIRST_SEED");
        Path out = Path.of(args[0]);
        int count = Integer.parseInt(args[1]); long first = Long.parseLong(args[2]);
        if (count < 2 || first < 0 || first > Long.MAX_VALUE-count || Files.exists(out))
            throw new IllegalArgumentException("Need >=2 pairs, nonnegative seeds and a fresh output directory");
        var weapons = Inputs.weapons("");
        var rules = EconomyRules.load(Path.of("data/match-rules/simulator-mr12-v2.json"), weapons);
        var buys = BuyPolicy.load(Path.of("data/match-rules/buy-policy-v1.json"));
        Files.createDirectories(out);
        var manifest = new LinkedHashMap<String,Object>();
        manifest.put("pressurePolicy", TacticalAi.PRESSURE_POLICY);
        manifest.put("rulesHash", rules.contentHash()); manifest.put("buyPolicyHash", buys.contentHash());
        manifest.put("firstSeed", Long.toString(first)); manifest.put("pairsPerMap", count);
        manifest.put("unit", "independent paired MR12/MR3 match; A20/A80 versus B50");
        var scenarios = new LinkedHashMap<String, FullMatchSetup>();
        for (String map : List.of("control_01", "data/maps/Map1.json"))
            for (Side side : Side.values()) for (int composure : List.of(20,80)) {
                var scenario = new Scenario(Inputs.roster("",true), Inputs.roster("",false), Inputs.map(map),
                        weapons, "ak_47", side).varying(Skill.COMPOSURE,composure);
                var round = scenario.toRoundSetup();
                var a = new TeamRoster(new TeamId("alpha"), IntStream.rangeClosed(1,5).mapToObj(PlayerId::new).toList());
                var b = new TeamRoster(new TeamId("bravo"), IntStream.rangeClosed(6,10).mapToObj(PlayerId::new).toList());
                var setup = new FullMatchSetup(a,b,List.of(round),new MatchFormat(1,12,3,120,200_000));
                String key = Path.of(map).getFileName().toString().replace(".json", "")+"-"+side+"-"+composure;
                scenarios.put(key,setup); manifest.put(key,FullMatchManifest.write(setup));
            }
        Files.writeString(out.resolve("manifest.json"),JsonWriter.write(manifest),StandardOpenOption.CREATE_NEW);
        for (String map : List.of("control_01","Map1")) {
            var rows = IntStream.range(0,count).parallel().mapToObj(i -> {
                long seed = first+i; Side side = seed%2 == 0 ? Side.T : Side.CT;
                StringBuilder pair = new StringBuilder();
                for (int composure : List.of(20,80))
                    pair.append(sample(scenarios.get(map+"-"+side+"-"+composure),rules,buys,seed,composure));
                return pair.toString();
            }).toList();
            Files.writeString(out.resolve(map+".csv"),
                    "seed,map,a_start,composure,winner,aborted,a_score,b_score,rounds,ticks,ot_rounds,map_point_rounds,mean_a_pressure,max_a_pressure,event_hash\n"
                    +String.join("",rows),StandardOpenOption.CREATE_NEW);
            System.out.println(map+": "+count+" pairs complete");
        }
    }

    /** Drives a single owning engine; observations neither mutate state nor consume RNG. */
    private static String sample(FullMatchSetup setup, EconomyRules rules, BuyPolicy buys, long seed, int composure) {
        Engine engine = Engine.regulationRounds(setup,0,rules,seed);
        TeamId a=setup.teamA().id(), b=setup.teamB().id();
        engine.advanceToNextDecisionPoint(); engine.submit(new Acknowledge());
        int rounds=0, ot=0, point=0; long observations=0; double pressure=0, max=0;
        while (!engine.isFinished()) {
            engine.advanceToNextDecisionPoint();
            engine.submitBuyDecisions(engine.roundContext(),buys,
                    Map.of(a,new AcceptBuyRecommendation(),b,new AcceptBuyRecommendation()));
            engine.advanceToNextDecisionPoint();
            engine.submit(engine.roundContext(),a,new Acknowledge());
            engine.submit(engine.roundContext(),b,new Acknowledge());
            var round = engine.round(); var context=round.pressureContext();
            rounds++; if(context.overtime()) ot++;
            if(context.mapPoint(Side.T)||context.mapPoint(Side.CT)) point++;
            while (!engine.isFinished() && !round.isOver()) {
                for(var player:round.players()) if(player.alive() && setup.teamA().players().contains(player.id())) {
                    double value=TacticalAi.decisionPressureOf(player,round);
                    pressure+=value; max=Math.max(max,value); observations++;
                }
                engine.advanceOneTick();
            }
        }
        return String.format(Locale.ROOT,"%d,%s,%s,%d,%s,%s,%d,%d,%d,%d,%d,%d,%.9f,%.9f,%s%n",
                seed,setup.mapPool().get(0).map().mapId().value(),setup.mapPool().get(0).players().get(0).side(),
                composure,engine.mapWinner().map(TeamId::value).orElse(""),engine.isAborted(),
                engine.mapScore().wins(a),engine.mapScore().wins(b),rounds,engine.state().tickIndex(),ot,point,
                observations==0?0:pressure/observations,max,engine.state().eventStream().contentHash());
    }
}
