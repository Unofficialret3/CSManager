package io.github.unofficialret3.cssim.viewer;

import io.github.unofficialret3.cssim.batch.Inputs;
import io.github.unofficialret3.cssim.batch.Roster;
import io.github.unofficialret3.cssim.batch.Scenario;
import io.github.unofficialret3.cssim.engine.core.Attributes;
import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.Disposition;
import io.github.unofficialret3.cssim.engine.core.Side;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reproduces the trajectory-dependent viewer fixture without changing its assertion. */
public final class Trace2ViewerProbe {
    /** Static evidence entry point only. */
    private Trace2ViewerProbe() { }
    /**
     * Prints neutral event and consumer opportunity counts for the exact seed-113 fixture.
     * @param args unused
     * @throws Exception if bundled content or the fixture cannot run
     */
    public static void main(String[] args) throws Exception {
        var igl = new Roster.Member("igl", new Attributes(50,50,50,50,50,50,50,50,50),
                Disposition.NEUTRAL, "", "", new IglProfile(List.of(), 0.0, 0.6));
        var members = new ArrayList<Roster.Member>(); members.add(igl);
        for (int i=2; i<=5; i++) members.add(new Roster.Member("p"+i, Attributes.AVERAGE));
        var b = new Roster("Team A", members, "igl");
        var scenario = new Scenario(Inputs.roster("", true), b, Inputs.map("arena_01"),
                Inputs.weapons(""), "ak_47", Side.T);
        var live = new LiveRound(scenario, 113); live.finish();
        long plants = live.events().events().stream().filter(BombPlanted.class::isInstance).count();
        int opportunities = live.nextSessionTendency().orElseThrow().opportunities();
        if (plants != opportunities) throw new IllegalStateException("Viewer opportunity differs from neutral plant");
        System.out.println(JsonWriter.write(Map.of("seed",113,"plants",plants,"opportunities",opportunities,
                "eventHash",live.events().contentHash())));
    }
}
