package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.*;
import io.github.unofficialret3.cssim.engine.tactics.*;
import io.github.unofficialret3.cssim.engine.map.ZoneId;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;

/** Independent sequence replicates for permitted observation-to-selection feedback. */
public final class IglLearningAcceptance {
    private IglLearningAcceptance() { }

    /** Runs stationary and changing opponent patterns, keeping per-sequence seed blocks disjoint.
     * @param args fresh output CSV, sequence count per arm, first seed
     * @throws IOException if inputs or output cannot be accessed
     * @throws IllegalArgumentException for invalid sample counts or existing output
     */
    public static void main(String[] args) throws IOException {
        if(args.length!=3) throw new IllegalArgumentException("Usage: IglLearningAcceptance OUT N SEED");
        Path out=Path.of(args[0]);int n=Integer.parseInt(args[1]);long seed=Long.parseLong(args[2]);
        if(n<2 || Files.exists(out)) throw new IllegalArgumentException("Need N >= 2 and fresh output");
        try(var writer=Files.newBufferedWriter(out)) {
            writer.write("sequence,pattern,adaptability,round,seed,observed,selected_ct,estimate,opportunities\n");
            for(String pattern:List.of("stationary","switch")) {
                // Only independent sequence replicates run concurrently; a sequence's
                // rounds and all per-match RNG consumption remain strictly serial.
                var samples=java.util.stream.IntStream.range(0,n).parallel()
                        .mapToObj(sequence -> sample(pattern,sequence,seed)).toList();
                for(String sample:samples) writer.write(sample);
                writer.flush();
                System.out.println(pattern+" "+n+" paired sequences completed");
            }
        }
    }

    /** Both adaptation arms share seeds; the next round sees only its own preceding observations. */
    private static String sample(String pattern,int sequence,long seed) {
        long firstSeed=seed+(pattern.equals("switch")?100_000:0)+sequence*100L;
        var text=new StringBuilder();
        for(double adaptability:List.of(0.0,0.8)) {
            var initial=scenario(adaptability,false);
            var first=SequenceRunner.run(initial,SiteCommitmentTendency.initial(Side.T,initial.map().mapId()),6,firstSeed);
            var second=SequenceRunner.run(scenario(adaptability,pattern.equals("switch")),first.finalTendency(),6,firstSeed+6);
            var rounds=new ArrayList<>(first.rounds());rounds.addAll(second.rounds());
            for(int i=0;i<rounds.size();i++) {
                var r=rounds.get(i);
                text.append(Csv.row(List.of(sequence,pattern,adaptability,i,r.seed(),r.observedSite().map(ZoneId::value).orElse(""),
                        r.selectedCtPlan().orElse(""),r.tendencyAfter().aSiteEstimate(),r.tendencyAfter().opportunities())));
            }
        }
        return text.toString();
    }

    /** Opponent instructions change only at the six-round boundary; evidence remains actual plants. */
    private static Scenario scenario(double adaptability,boolean bSite) {
        var map=Inputs.map("data/maps/Map1.json");
        var graphs=TacticsJson.load(Path.of("data/tactics/phase-plans"),map,Inputs.roles()).stream()
                .filter(p -> List.of("hit-a","stack-a","stack-b").contains(p.id())).map(p -> {
                    if(p.side()!=Side.T || !bSite)return p;
                    var d=RoundTactics.initial(p);
                    return RoundTactics.single(new GameplanDefinition("hit-b",d.revision(),d.mapId(),d.side(),"Hit B",d.tags(),
                            d.slots().stream().map(s -> new GameplanSlot(s.role(),new ZoneId("B_SITE"),Optional.empty())).toList()));
                }).toList();
        var rosters=new ArrayList<Roster>();
        for(boolean teamA:List.of(true,false)) {
            var source=Inputs.roster("",teamA);
            var members=source.players().stream().map(p -> new Roster.Member(p.name(),new Attributes(80,80,80,80,80,80,80,80,90),
                    Disposition.NEUTRAL,"","",new IglProfile(List.of(),0,teamA?0:adaptability))).toList();
            rosters.add(new Roster(source.name(),members,members.getFirst().name()));
        }
        return new Scenario(rosters.get(0),rosters.get(1),map,Inputs.weapons(""),"ak_47",Side.T,Inputs.aiWeights(""),List.of(),graphs);
    }
}
